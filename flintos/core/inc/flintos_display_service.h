
#ifndef __DISPLAY_SERVICE_H
#define __DISPLAY_SERVICE_H

#include <stdint.h>

class DisplaySrv {
public:
    static void mainTask(void);
    static uint8_t getBrightness(void);
    static void setBrightness(uint8_t value);
    static bool present(class FProcess *process, int32_t x, int32_t y, int32_t w, int32_t h);
    static void resetDirty(void);
    static uint8_t *getFrameBuffer(void);
};

#endif /* __DISPLAY_SERVICE_H */
