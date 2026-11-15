
#ifndef __AUDIO_SERVICE_H
#define __AUDIO_SERVICE_H

#include <stdint.h>

class AudioSrv {
public:
    static void mainTask(void);
    static uint32_t open(void);
    static uint32_t write(int32_t *pos, int16_t *frame, uint32_t length, uint8_t volume = 100);
    static uint8_t getVolume(void);
    static void setVolume(uint8_t value);
};

#endif /* __AUDIO_SERVICE_H */
