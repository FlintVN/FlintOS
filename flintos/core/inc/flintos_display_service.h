
#ifndef __DISPLAY_SERVICE_H
#define __DISPLAY_SERVICE_H

#include <stdint.h>

class DisplaySrv {
public:
    typedef struct {
        struct {
            int32_t x;
            int32_t y;
            int32_t width;
            int32_t height;
        } invalid;

        int32_t width;
        int32_t height;
        uint8_t *buffer;
        /* Optional complete frame for direct scanout; physAddr == 0 means
         * the HAL must consume the Java buffer through write(). */
        uint64_t physAddr;
        uint8_t *virtAddr;
        uint32_t stride;
        uint8_t bpp;
    } Surface;

    static void mainTask(void);
    static uint8_t getBrightness(void);
    static void setBrightness(uint8_t value);
    static void present(Surface *surf);
};

#endif /* __DISPLAY_SERVICE_H */
