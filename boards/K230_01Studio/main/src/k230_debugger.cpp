#include <unistd.h>
#include <fcntl.h>
#include <errno.h>
#include <poll.h>
#include <string.h>
#include <stdlib.h>
#include <time.h>
#include <pthread.h>
#include "flint.h"
#include "flintos_debugger.h"
#include "flint_system_api.h"

/* Set while a FlintJVM debug client (VS Code flint-debug extension) is
 * attached. Raw USB logging is suppressed so it cannot corrupt the binary
 * debug protocol travelling on the same CDC port. Cleared again when the
 * debug session terminates or the port drops. */
volatile unsigned char g_dbg_client_active = 0;

static int g_dbg_fd = -1;
static int g_dbg_port_flags = O_RDWR;
static pthread_mutex_t g_dbg_tx_mutex = PTHREAD_MUTEX_INITIALIZER;

FosDbg::FosDbg() : FDbg() {
}

static int openDebugPort(void) {
    /* Host simulation: point the transport at a pty (same pattern as the
     * FLINTOS_ROOT override in posix_system_io_api.cpp). */
    const char *env = getenv("FLINT_DEBUG_PORT");
    if (env != NULL && env[0] != '\0') {
        g_dbg_port_flags = O_RDWR;
        return open(env, g_dbg_port_flags);
    }

    /* Same order as the status logger (main.cpp). */
    const char *candidates[] = {
        "/dev/ttyGS0",
        "/dev/ttyUSB0",
        "/dev/ttyUSB1",
        "/dev/cdc_acm",
        NULL
    };
    /* Non-blocking: RT-Smart's serial layer can miss the RX wakeup when a frame
     * lands between read() calls and then only delivers on a slow (~100 ms)
     * internal poll. A 1 ms userspace poll bounds that worst case. */
    g_dbg_port_flags = O_RDWR | O_NONBLOCK;
    for (int i = 0; candidates[i] != NULL; i++) {
        int fd = open(candidates[i], g_dbg_port_flags);
        if (fd >= 0)
            return fd;
    }
    return -1;
}

static uint64_t monotonicMs(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

bool FosDbg::sendData(uint8_t *data, uint32_t length) {
    if (g_dbg_fd < 0)
        return false;
    pthread_mutex_lock(&g_dbg_tx_mutex);
    /* The port is non-blocking: wait for room instead of dropping the rest
     * of a frame, which would desynchronize the host's frame parser.  Give up
     * after 2 s so a host that stopped reading cannot hang the sender. */
    uint32_t sent = 0;
    const uint64_t deadline = monotonicMs() + 2000;
    while (sent < length && monotonicMs() < deadline) {
        ssize_t n = write(g_dbg_fd, data + sent, length - sent);
        if (n > 0) {
            sent += (uint32_t)n;
            continue;
        }
        if (n < 0 && errno == EINTR)
            continue;
        if (n < 0 && (errno == EAGAIN || errno == EWOULDBLOCK)) {
            /* The port is full.  Sleep as well as poll: a device without a
             * poll operation reports POLLOUT immediately. */
            struct pollfd pfd = { g_dbg_fd, POLLOUT, 0 };
            poll(&pfd, 1, 10);
            usleep(1000);
            continue;
        }
        break;
    }
    pthread_mutex_unlock(&g_dbg_tx_mutex);
    return sent == length;
}

void FosDbg::receiveTask(void) {
    /* Largest host frame is a DBG_CMD_WRITE_FILE block: 512 B payload
     * plus frame overhead, so 2048 B leaves ample headroom. */
    static uint8_t frame[2048];
    uint8_t chunk[512];
    uint32_t frameLen = 0;   /* bytes accumulated for the current frame */
    uint32_t frameTotal = 0; /* expected total frame length, 0 = unknown */
    uint64_t lastByteMs = 0;

    while (1) {
        if (g_dbg_fd < 0) {
            g_dbg_fd = openDebugPort();
            if (g_dbg_fd < 0) {
                FlintAPI::Thread::sleep(500);
                continue;
            }
            frameLen = 0;
            frameTotal = 0;
        }

        ssize_t n = read(g_dbg_fd, chunk, sizeof(chunk));
        if (n < 0 && errno != EAGAIN && errno != EWOULDBLOCK && errno != EINTR) {
            /* Port closed or error: reopen on the next pass and resume logging. */
            close(g_dbg_fd);
            g_dbg_fd = -1;
            g_dbg_client_active = 0;
            FlintAPI::Thread::sleep(100);
            continue;
        }
        if (n <= 0) {
            /* Non-blocking poll came up empty (see openDebugPort).  Poll every
             * 1 ms while a client is attached or a frame is in flight; back off
             * while idle so the transport does not wake 1000 times a second. */
            usleep((g_dbg_client_active || frameLen != 0) ? 1000 : 10000);
            continue;
        }

        /* Drop a partial frame if its peer stalled mid-transfer. */
        uint64_t now = monotonicMs();
        if (frameLen != 0 && (lastByteMs == 0 || (now - lastByteMs) > 500)) {
            frameLen = 0;
            frameTotal = 0;
        }
        lastByteMs = now;

        for (ssize_t i = 0; i < n; i++) {
            if (frameLen == 0) {
                if (chunk[i] != 0x00)
                    continue; /* drop garbage between frames */
                frame[0] = 0x00;
                frameLen = 1;
                g_dbg_client_active = 1; /* a debug client is attached */
            }
            else if (frameLen < sizeof(frame)) {
                frame[frameLen++] = chunk[i];
            }
            else {
                frameLen = 0;
                frameTotal = 0;
                continue; /* overflow: resync */
            }

            if (frameLen == 4) {
                frameTotal = ((uint32_t)(frame[1] >> 6)) |
                             ((uint32_t)frame[2] << 2) |
                             ((uint32_t)frame[3] << 10);
                if (frameTotal < 6 || frameTotal > sizeof(frame)) {
                    frameLen = 0;
                    frameTotal = 0;
                }
            }

            if (frameTotal != 0 && frameLen >= frameTotal) {
                bool keep = receivedDataHandler(frame, frameLen);
                if (!keep)
                    g_dbg_client_active = 0; /* session terminated: resume raw logging */
                frameLen = 0;
                frameTotal = 0;
            }
        }
    }
}

FosDbg::~FosDbg(void) {
}
