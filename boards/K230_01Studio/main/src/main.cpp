#include <stdio.h>
#include <stdarg.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include <pthread.h>
#include <signal.h>
#include <ucontext.h>
#include "flintos.h"
#include "k230_log.h"

/*
 * Thread-safe static initialization guards.  The guard byte is published
 * with release/acquire ordering; one recursive mutex serializes initializers
 * so a static initializer may itself trigger another one on the same thread.
 */
extern "C" {
static pthread_mutex_t cxa_guard_mutex;
static pthread_once_t cxa_guard_once = PTHREAD_ONCE_INIT;

static void cxa_guard_init(void) {
    pthread_mutexattr_t attr;
    pthread_mutexattr_init(&attr);
    pthread_mutexattr_settype(&attr, PTHREAD_MUTEX_RECURSIVE);
    pthread_mutex_init(&cxa_guard_mutex, &attr);
    pthread_mutexattr_destroy(&attr);
}

int __cxa_guard_acquire(long long *guard) {
    if (__atomic_load_n((char *)guard, __ATOMIC_ACQUIRE)) return 0;
    pthread_once(&cxa_guard_once, cxa_guard_init);
    pthread_mutex_lock(&cxa_guard_mutex);
    if (__atomic_load_n((char *)guard, __ATOMIC_ACQUIRE)) {
        pthread_mutex_unlock(&cxa_guard_mutex);
        return 0;
    }
    return 1;
}

void __cxa_guard_release(long long *guard) {
    __atomic_store_n((char *)guard, 1, __ATOMIC_RELEASE);
    pthread_mutex_unlock(&cxa_guard_mutex);
}

void __cxa_guard_abort(long long *guard) {
    (void)guard;
    pthread_mutex_unlock(&cxa_guard_mutex);
}

void __cxa_pure_virtual(void) {
    const char *m = "[FATAL] __cxa_pure_virtual called!\r\n";
    k230_log_usb(m, (int)strlen(m));
    while (1) sleep(1);
}
}

/* Set by the K230 debug transport (k230_debugger.cpp) while a FlintJVM debug
 * client is attached; raw status logging is suppressed so it cannot corrupt
 * the binary debug protocol on the same CDC port. */
extern volatile unsigned char g_dbg_client_active;

static int g_usb_fd = -1;
/* Ring of the most recent log output, replayed every 2 s so a host that
 * opens the CDC port after boot still sees the boot log. */
static char g_log_ring[4096];
static uint32_t g_log_head = 0;  /* next write position */
static uint32_t g_log_used = 0;  /* valid bytes, <= sizeof(g_log_ring) */
static pthread_mutex_t g_log_mutex = PTHREAD_MUTEX_INITIALIZER;

/* Best effort: a full or absent port just drops the output. */
static void usbWrite(const void *buf, size_t len) {
    if (write(g_usb_fd, buf, len) < 0) {}
}

static void openUsbCdc(void) {
    if (g_usb_fd >= 0) return;
    /* Same order as the debug transport (k230_debugger.cpp). */
    static const char *const candidates[] = {
        "/dev/ttyGS0",
        "/dev/ttyUSB0",
        "/dev/ttyUSB1",
        "/dev/cdc_acm",
    };
    for (const char *path : candidates) {
        /* Non-blocking: a host that is not reading must never stall the
         * thread that logs (display, VM). Excess output is dropped. */
        int fd = open(path, O_RDWR | O_NONBLOCK);
        if (fd >= 0) {
            g_usb_fd = fd;
            break;
        }
    }
}

void k230_log_usb(const char *msg, int len) {
    if (!msg || len <= 0) return;
    pthread_mutex_lock(&g_log_mutex);
    const uint32_t cap = sizeof(g_log_ring);
    const char *p = msg;
    uint32_t n = (uint32_t)len;
    if (n > cap) {
        p += n - cap;
        n = cap;
    }
    uint32_t first = (n < cap - g_log_head) ? n : cap - g_log_head;
    memcpy(g_log_ring + g_log_head, p, first);
    memcpy(g_log_ring, p + first, n - first);
    g_log_head = (g_log_head + n) % cap;
    g_log_used = (g_log_used + n > cap) ? cap : g_log_used + n;
    pthread_mutex_unlock(&g_log_mutex);

    if (g_dbg_client_active)
        return; /* debug client owns the CDC port: keep logs in the ring only */
    if (g_usb_fd >= 0)
        usbWrite(msg, (size_t)len);
}

void k230_logf(const char *fmt, ...) {
    char buf[256];
    va_list ap;
    va_start(ap, fmt);
    int n = vsnprintf(buf, sizeof(buf), fmt, ap);
    va_end(ap);
    if (n <= 0) return;
    if (n >= (int)sizeof(buf)) n = (int)sizeof(buf) - 1;
    fwrite(buf, 1, (size_t)n, stdout);
    k230_log_usb(buf, n);
}

static void *loggerThread(void *arg) {
    (void)arg;
    uint32_t tick = 0;
    while (1) {
        openUsbCdc();
        if (g_usb_fd >= 0 && !g_dbg_client_active) {
            char hdr[64];
            pthread_mutex_lock(&g_log_mutex);
            int n = snprintf(hdr, sizeof(hdr), "\r\n--- [FlintOS Status tick=%u, log_len=%u] ---\r\n",
                             (unsigned)tick++, (unsigned)g_log_used);
            usbWrite(hdr, (size_t)n);
            uint32_t start = (g_log_head + sizeof(g_log_ring) - g_log_used) % sizeof(g_log_ring);
            uint32_t first = (g_log_used < sizeof(g_log_ring) - start) ? g_log_used : sizeof(g_log_ring) - start;
            usbWrite(g_log_ring + start, first);
            usbWrite(g_log_ring, g_log_used - first);
            pthread_mutex_unlock(&g_log_mutex);
        }
        sleep(2);
    }
    return NULL;
}

static void k230_crash_handler(int sig, siginfo_t *si, void *uctx) {
    char buf[256];
    uintptr_t pc = 0, ra = 0, sp = 0;
#ifdef __riscv
    ucontext_t *uc = (ucontext_t *)uctx;
    if (uc) {
        pc = (uintptr_t)uc->uc_mcontext.gregs[0];
        ra = (uintptr_t)uc->uc_mcontext.gregs[1];
        sp = (uintptr_t)uc->uc_mcontext.gregs[2];
    }
#else
    (void)uctx;
#endif
    int n = snprintf(buf, sizeof(buf), "\r\n[CRASH] sig=%d addr=%p pc=%p ra=%p sp=%p\r\n",
                     sig, si ? si->si_addr : NULL, (void *)pc, (void *)ra, (void *)sp);
    if (g_usb_fd >= 0 && !g_dbg_client_active)
        usbWrite(buf, (size_t)n);
    _exit(128 + sig);
}

int main(int argc, char *argv[]) {
    (void)argc;
    (void)argv;
    struct sigaction sa;
    memset(&sa, 0, sizeof(sa));
    sa.sa_sigaction = k230_crash_handler;
    sa.sa_flags = SA_SIGINFO | SA_RESETHAND;
    sigaction(SIGSEGV, &sa, NULL);
    sigaction(SIGBUS, &sa, NULL);
    sigaction(SIGILL, &sa, NULL);
    sigaction(SIGABRT, &sa, NULL);
    sigaction(SIGFPE, &sa, NULL);

    openUsbCdc();

    pthread_t th;
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);
    pthread_create(&th, &attr, loggerThread, NULL);
    pthread_attr_destroy(&attr);

    k230_logf("[FlintOS] Calling FlintOS::main()...\r\n");
    FlintOS::main();
    k230_logf("[FlintOS] FlintOS::main() returned OK!\r\n");

    while (1)
        sleep(5);
    return 0;
}
