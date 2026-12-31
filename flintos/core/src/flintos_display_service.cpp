
#include <stddef.h>
#include <string.h>
#include <algorithm>
#include <stdatomic.h>
#include "flintos.h"
#include "flintos_logo.h"
#include "flint_system_api.h"
#include "flint_file_reader.h"
#include "flintos_hal_devices.h"
#include "flintos_default_conf.h"
#include "flintos_display_service.h"

static atomic<bool> displayLocked = ATOMIC_FLAG_INIT;
static uint8_t brightness = 0;

typedef struct {
    int32_t dirtyX;
    int32_t dirtyY;
    int32_t dirtyW;
    int32_t dirtyH;
    uint8_t *buff;
} FrameBuffer;

static uint8_t frameBufferId = 0;
static FrameBuffer frameBuffer[2] = {};

static void displayLock(void) {
    while (displayLocked.exchange(true, memory_order_acquire))
        FlintAPI::Thread::yield();
}

static void displayUnlock(void) {
    displayLocked.store(false, memory_order_release);
}

static void showLogo(void) {
    uint16_t x = (DISPLAY_WIDTH - flintosLogo.width) / 2;
    uint16_t y = (DISPLAY_HEIGHT - flintosLogo.height) / 2;
    HAL::Devices::display()->write(x, y, flintosLogo.width, flintosLogo.height, (uint8_t *)flintosLogo.data, flintosLogo.width);
}

static void displayFlush(void) {
    if (frameBuffer[0].buff == NULL) return;

    displayLock();
    FrameBuffer *fb = &frameBuffer[!frameBufferId];
    int32_t h = fb->dirtyH;
    if (h > 0) {
        int32_t x = fb->dirtyX;
        int32_t y = fb->dirtyY;
        int32_t w = fb->dirtyW;
        fb->dirtyH = 0;
        displayUnlock();
        HAL::Devices::display()->write(x, y, w, h, &fb->buff[(y * DISPLAY_WIDTH + x) * DISPLAY_BYTES_PER_PIXEL], DISPLAY_WIDTH);
        return;
    }
    displayUnlock();
}

void DisplaySrv::mainTask(void) {
    static const FEvent monitorEvent = {.type = MONITOR_EVENT, .data = {0}};
    static const uint32_t screenPeriodic = (1000 + DISPLAY_FREQ / 2) / DISPLAY_FREQ;
    if (HAL::Devices::display() != NULL) {
        static constexpr uint32_t buffLen = DISPLAY_WIDTH * DISPLAY_HEIGHT * DISPLAY_BYTES_PER_PIXEL;
        uint8_t *fb1 = (uint8_t *)FlintAPI::System::malloc(buffLen);
        uint8_t *fb2 = (uint8_t *)FlintAPI::System::malloc(buffLen);
        if (fb1 != NULL && fb2 != NULL) {
            memset(fb1, 0, buffLen);
            memset(fb2, 0, buffLen);
            frameBuffer[0].buff = fb1;
            frameBuffer[1].buff = fb2;
        }
        else {
            if (fb1 != NULL) FlintAPI::System::free(fb1);
            if (fb2 != NULL) FlintAPI::System::free(fb2);
        }
    }
    showLogo();
    while (true) {
        uint32_t tick = (uint32_t)FlintAPI::System::getTimeMillis();
        FlintOS::postEvent(&monitorEvent);
        displayFlush();
        int32_t remaining = screenPeriodic - (uint32_t)((uint32_t)FlintAPI::System::getTimeMillis() - tick);
        if (remaining > 0)
            FlintAPI::Thread::sleep(remaining);
    }
}

uint8_t DisplaySrv::getBrightness(void) {
    return brightness;
}

void DisplaySrv::setBrightness(uint8_t value) {
    const HAL::Display *disp = HAL::Devices::display();
    brightness = value;
    if (disp != NULL)
        disp->brightness(value);
}

bool DisplaySrv::present(FProcess *process, int32_t x, int32_t y, int32_t w, int32_t h) {
    if (!FlintOS::isForeground(process, false)) return false;
    if (w <= 0 || h <= 0) return true;

    int32_t x1 = std::max<int32_t>(0, x);
    int32_t y1 = std::max<int32_t>(0, y);
    int32_t x2 = (int32_t)std::min<int64_t>((int64_t)x + w, DISPLAY_WIDTH);
    int32_t y2 = (int32_t)std::min<int64_t>((int64_t)y + h, DISPLAY_HEIGHT);
    if (x1 >= x2 || y1 >= y2) return true;

    displayLock();
    if (!FlintOS::isForeground(process, true)) {
        displayUnlock();
        return false;
    }
    FrameBuffer *fb = &frameBuffer[frameBufferId];
    if (fb->dirtyH > 0) {
        int32_t mx1 = std::min<int32_t>((int32_t)fb->dirtyX, x1);
        int32_t my1 = std::min<int32_t>((int32_t)fb->dirtyY, y1);
        int32_t mx2 = std::max<int32_t>((int32_t)fb->dirtyX + fb->dirtyW, x2);
        int32_t my2 = std::max<int32_t>((int32_t)fb->dirtyY + fb->dirtyH, y2);
        fb->dirtyX = mx1;
        fb->dirtyY = my1;
        fb->dirtyW = mx2 - mx1;
        fb->dirtyH = my2 - my1;
    }
    else {
        fb->dirtyX = x1;
        fb->dirtyY = y1;
        fb->dirtyW = x2 - x1;
        fb->dirtyH = y2 - y1;
    }
    FrameBuffer *other = &frameBuffer[!frameBufferId];
    if (
        other->dirtyH > 0 &&
        x1 <= other->dirtyX &&
        y1 <= other->dirtyY &&
        x2 >= other->dirtyX + other->dirtyW &&
        y2 >= other->dirtyY + other->dirtyH
    ) {
        other->dirtyH = 0;
    }
    frameBufferId ^= 1;
    displayUnlock();
    return true;
}

void DisplaySrv::resetDirty(void) {
    displayLock();
    frameBuffer[0].dirtyH = 0;
    frameBuffer[1].dirtyH = 0;
    displayUnlock();
}

uint8_t *DisplaySrv::getFrameBuffer(void) {
    return frameBuffer[frameBufferId].buff;
}
