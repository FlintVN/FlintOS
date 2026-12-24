
#include <stdio.h>
#include "sdkconfig.h"
#include "esp_timer.h"
#include "flint_utf8.h"
#include "esp_random.h"
#include "esp_heap_caps.h"
#include "../heap_private.h"
#include "flint_system_api.h"

uint32_t FlintAPI::System::rand(void) {
    return esp_random();
}

void *FlintAPI::System::malloc(uint32_t size) {
    return ::malloc(size);
}

void *FlintAPI::System::realloc(void *p, uint32_t size) {
    return ::realloc(p, size);
}

void FlintAPI::System::free(void *p) {
    ::free(p);
}

uint32_t FlintAPI::System::freeMemory(void) {
    return heap_caps_get_free_size(MALLOC_CAP_SPIRAM);
}

uint32_t FlintAPI::System::totalMemory(void) {
    multi_heap_info_t info;
    heap_caps_get_info(&info, MALLOC_CAP_SPIRAM);
    return info.total_free_bytes + info.total_allocated_bytes;
}

void FlintAPI::System::consoleWrite(uint8_t *utf8, uint32_t length) {
    fprintf(stdout, "%.*s", (int)length, (char *)utf8);
}

int64_t FlintAPI::System::getTimeNanos(void) {
    return esp_timer_get_time() * 1000;
}

int64_t FlintAPI::System::getTimeMillis(void) {
    return esp_timer_get_time() / 1000;
}
