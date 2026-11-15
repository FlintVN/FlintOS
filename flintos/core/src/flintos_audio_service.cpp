
#include <string.h>
#include "flint_mutex.h"
#include "flint_system_api.h"
#include "flintos_hal_devices.h"
#include "flintos_default_conf.h"
#include "flintos_audio_service.h"

#define AUDIO_FRAME_BUF_LENGTH      (AUDIO_FRAME_BUF_SIZE / sizeof(int16_t))

static atomic<bool> audioLocked = ATOMIC_FLAG_INIT;
static uint8_t volume = 0;
static int16_t audioBuff[AUDIO_FRAME_NUM * AUDIO_FRAME_BUF_LENGTH];
static volatile uint32_t currentPos = 0;

static void audioLock(void) {
    while (audioLocked.exchange(true, memory_order_acquire))
        FlintAPI::Thread::yield();
}

static void audioUnlock(void) {
    audioLocked.exchange(false, memory_order_release);
}

void AudioSrv::mainTask(void) {
    const HAL::Audio *audio = HAL::Devices::audio();
    while (1) {
        uint8_t *frame = (uint8_t *)&audioBuff[currentPos];
        uint32_t bw = 0;
        while (bw < AUDIO_FRAME_BUF_SIZE) {
            uint32_t tmp = audio->write(&frame[bw], AUDIO_FRAME_BUF_SIZE - bw);
            if (tmp == 0)
                FlintAPI::Thread::yield();
            else
                bw += tmp;
        }
        memset(frame, 0, AUDIO_FRAME_BUF_SIZE);
        currentPos = (currentPos + AUDIO_FRAME_BUF_LENGTH) % LENGTH(audioBuff);
    }
}

uint32_t AudioSrv::open(void) {
    return (currentPos + AUDIO_FRAME_BUF_LENGTH * 2) % LENGTH(audioBuff);
}

uint32_t AudioSrv::write(int32_t *pos, int16_t *frame, uint32_t length, uint8_t volume) {
    if (HAL::Devices::audio() == NULL) return length;
    int32_t localPos = *pos;
    if (localPos == currentPos) return 0;
    uint32_t count = (volume == 0) ? length : 0;
    audioLock();
    if (volume == 100) {
        for (; (count < length) && (localPos != currentPos); count++) {
            int32_t tmp = audioBuff[localPos] + *frame++;
            if (tmp > 32767) tmp = 32767;
            else if (tmp < -32768) tmp = -32768;
            audioBuff[localPos] = tmp;
            localPos = (localPos + 1) % LENGTH(audioBuff);
        }
    }
    else {
        for (; (count < length) && (localPos != currentPos); count++) {
            int32_t tmp = (*frame++) * volume / 100;
            tmp = audioBuff[localPos] + tmp;
            if (tmp > 32767) tmp = 32767;
            else if (tmp < -32768) tmp = -32768;
            audioBuff[localPos] = tmp;
            localPos = (localPos + 1) % LENGTH(audioBuff);
        }
    }
    audioUnlock();
    *pos = localPos;
    return count;
}

uint8_t AudioSrv::getVolume(void) {
    return volume;
}

void AudioSrv::setVolume(uint8_t value) {
    const HAL::Audio *audio = HAL::Devices::audio();
    volume = value;
    if (audio != NULL)
        audio->setVolume(value);
}
