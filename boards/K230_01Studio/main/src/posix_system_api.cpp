
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <unistd.h>
#include <fcntl.h>
#include <stdint.h>
#include <pthread.h>
#include <sys/sysinfo.h>
#include "flint_system_api.h"
#include "flintos_conf.h"
#include "k230_log.h"

void *FlintAPI::System::malloc(uint32_t size) {
    return ::malloc(size);
}

void *FlintAPI::System::realloc(void *p, uint32_t size) {
    return ::realloc(p, size);
}

void FlintAPI::System::free(void *p) {
    ::free(p);
}

static uint32_t clampBytes(unsigned long value, unsigned int unit) {
    uint64_t bytes = (uint64_t)value * (unit ? unit : 1);
    return bytes > UINT32_MAX ? UINT32_MAX : (uint32_t)bytes;
}

uint32_t FlintAPI::System::freeMemory(void) {
    struct sysinfo si;
    return (sysinfo(&si) == 0) ? clampBytes(si.freeram, si.mem_unit) : 0;
}

uint32_t FlintAPI::System::totalMemory(void) {
    struct sysinfo si;
    return (sysinfo(&si) == 0) ? clampBytes(si.totalram, si.mem_unit) : 0;
}

#if K230_LOG_TO_SD
static FILE *logFile = NULL;
static pthread_once_t logFileOnce = PTHREAD_ONCE_INIT;

static void openLogFile(void) {
    logFile = fopen("/sdcard/flintos.log", "a");
}
#endif

void FlintAPI::System::consoleWrite(uint8_t *utf8, uint32_t length) {
    if (utf8 == NULL || length == 0) return;

    fwrite(utf8, 1, length, stdout);
    fflush(stdout);

    /* Mirror to USB CDC-ACM */
    k230_log_usb((const char *)utf8, (int)length);

#if K230_LOG_TO_SD
    pthread_once(&logFileOnce, openLogFile);
    if (logFile != NULL) {
        fwrite(utf8, 1, length, logFile);
        fflush(logFile);
    }
#endif
}

int64_t FlintAPI::System::getTimeNanos(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000000000LL + ts.tv_nsec;
}

int64_t FlintAPI::System::getTimeMillis(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000LL + ts.tv_nsec / 1000000LL;
}
