
#include <pthread.h>
#include <unistd.h>
#include <time.h>
#include <errno.h>
#include <string.h>
#include <stdlib.h>
#include "flint_system_api.h"

using namespace FlintAPI::Thread;

/*
 * Thread context: wraps a pthread with notification support.
 * FlintOS uses a notification model (similar to FreeRTOS xTaskNotify)
 * which is emulated with a condition variable per thread.
 *
 * Every thread that calls into the API gets a context, including threads not
 * created through Thread::create() (the main thread): the VM uses the handle
 * returned by getCurrentThread() as a lock owner, so it must never be NULL.
 *
 * Threads are detached, so their stacks are reclaimed when they exit.  The
 * small context is intentionally kept: the VM can still notify() a finished
 * thread through a stored handle (Thread.interrupt(), terminate requests), and
 * a stale handle must stay a harmless no-op rather than a use-after-free.
 */
typedef struct {
    pthread_mutex_t mutex;
    pthread_cond_t cond;
    ThreadNotify notifyValue;
    bool notified;
} ThreadContext;

typedef struct {
    void (*task)(void *);
    void *param;
    ThreadContext *ctx;
} ThreadStartInfo;

static pthread_key_t currentCtxKey;
static pthread_once_t currentCtxOnce = PTHREAD_ONCE_INIT;

static void freeCtx(ThreadContext *ctx) {
    pthread_cond_destroy(&ctx->cond);
    pthread_mutex_destroy(&ctx->mutex);
    ::free(ctx);
}

static void initCurrentCtxKey(void) {
    pthread_key_create(&currentCtxKey, NULL);
}

static ThreadContext *newCtx(void) {
    ThreadContext *ctx = (ThreadContext *)::malloc(sizeof(ThreadContext));
    if (ctx == NULL) return NULL;
    memset(ctx, 0, sizeof(ThreadContext));
    pthread_mutex_init(&ctx->mutex, NULL);
    pthread_condattr_t attr;
    pthread_condattr_init(&attr);
    pthread_condattr_setclock(&attr, CLOCK_MONOTONIC);
    pthread_cond_init(&ctx->cond, &attr);
    pthread_condattr_destroy(&attr);
    return ctx;
}

static ThreadContext *getCurrentCtx(void) {
    pthread_once(&currentCtxOnce, initCurrentCtxKey);
    ThreadContext *ctx = (ThreadContext *)pthread_getspecific(currentCtxKey);
    if (ctx == NULL) {
        ctx = newCtx();
        if (ctx != NULL) pthread_setspecific(currentCtxKey, ctx);
    }
    return ctx;
}

static void *threadEntry(void *arg) {
    ThreadStartInfo *info = (ThreadStartInfo *)arg;
    pthread_once(&currentCtxOnce, initCurrentCtxKey);
    pthread_setspecific(currentCtxKey, info->ctx);
    void (*task)(void *) = info->task;
    void *param = info->param;
    ::free(info);
    task(param);
    return NULL;
}

ThreadHandle FlintAPI::Thread::create(void (*task)(void *), void *param, uint32_t stackSize, ThreadPriority priority) {
    (void)priority; /* RT-Smart user threads all run at one priority here */
    ThreadContext *ctx = newCtx();
    if (ctx == NULL) return NULL;

    ThreadStartInfo *info = (ThreadStartInfo *)::malloc(sizeof(ThreadStartInfo));
    if (info == NULL) {
        freeCtx(ctx);
        return NULL;
    }
    info->task = task;
    info->param = param;
    info->ctx = ctx;

    /* stackSize is the native stack the caller asked for; musl needs more
     * than the FreeRTOS ports for libc and the VM's native frames. */
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setstacksize(&attr, (stackSize < 128 * 1024) ? (128 * 1024) : stackSize);
    pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);

    pthread_t thread;
    int ret = pthread_create(&thread, &attr, threadEntry, info);
    pthread_attr_destroy(&attr);

    if (ret != 0) {
        ::free(info);
        freeCtx(ctx);
        return NULL;
    }
    return (ThreadHandle)ctx;
}

ThreadHandle FlintAPI::Thread::getCurrentThread(void) {
    return (ThreadHandle)getCurrentCtx();
}

void FlintAPI::Thread::terminate(ThreadHandle handle) {
    /* The VM only terminates the calling thread (handle NULL), the same
     * contract as vTaskDelete(NULL). */
    if (handle == NULL || handle == getCurrentThread())
        pthread_exit(NULL);
}

void FlintAPI::Thread::sleep(uint32_t ms) {
    struct timespec ts;
    ts.tv_sec = ms / 1000;
    ts.tv_nsec = (long)(ms % 1000) * 1000000L;
    while (nanosleep(&ts, &ts) != 0 && errno == EINTR) {}
}

void FlintAPI::Thread::yield(void) {
    /* The VM uses yield() as the retry step of spin-wait loops (debugger
     * waitStop, monitor re-acquire, synchronized entry, FMutex contention) and
     * was written against the FreeRTOS shim, where yield() is vTaskDelay(1).
     * sched_yield() returns immediately when no other same-priority thread is
     * ready: on RT-Smart (all threads share one priority, priorities are
     * ignored in create()) every such loop became a busy-spin that starved
     * the debugger transport and display between scheduler timeslices.
     * Sleep one tick (RT_TICK_PER_SECOND=1000, same as ESP32's vTaskDelay(1))
     * so wait loops actually give the CPU back. */
    usleep(1000);
}

ThreadNotify FlintAPI::Thread::wait(uint32_t ms) {
    ThreadContext *ctx = getCurrentCtx();
    if (!ctx) return THREAD_NOTIFY_TIMEOUT;

    pthread_mutex_lock(&ctx->mutex);

    if (ms > 0) {
        struct timespec ts;
        clock_gettime(CLOCK_MONOTONIC, &ts);
        ts.tv_sec += ms / 1000;
        ts.tv_nsec += (long)(ms % 1000) * 1000000L;
        if (ts.tv_nsec >= 1000000000L) {
            ts.tv_sec++;
            ts.tv_nsec -= 1000000000L;
        }
        while (!ctx->notified) {
            if (pthread_cond_timedwait(&ctx->cond, &ctx->mutex, &ts) == ETIMEDOUT)
                break;
        }
    }
    else {
        while (!ctx->notified)
            pthread_cond_wait(&ctx->cond, &ctx->mutex);
    }

    ThreadNotify val = ctx->notified ? ctx->notifyValue : THREAD_NOTIFY_TIMEOUT;
    ctx->notified = false;
    pthread_mutex_unlock(&ctx->mutex);
    return val;
}

void FlintAPI::Thread::notify(ThreadHandle handle, ThreadNotify notifyValue) {
    ThreadContext *ctx = (ThreadContext *)handle;
    if (!ctx) return;

    pthread_mutex_lock(&ctx->mutex);
    ctx->notifyValue = notifyValue;
    ctx->notified = true;
    pthread_cond_signal(&ctx->cond);
    pthread_mutex_unlock(&ctx->mutex);
}
