
#ifndef __FLINTOS_HAL_DISPLAY_H
#define __FLINTOS_HAL_DISPLAY_H

#include <stdint.h>

namespace HAL {
    class Display {
    public:
        virtual void init(void) const = 0;
        virtual void write(uint16_t x, uint16_t y, uint16_t w, uint16_t h, uint8_t *data, uint16_t stride) const = 0;
        /* Optional direct scanout of a complete frame in physically
         * contiguous memory; (x, y, w, h) is the part that changed and stride
         * is in pixels.  Returns false when the board cannot scan the frame
         * directly; the caller then falls back to write() with the Java
         * buffer. */
        virtual bool writePhysical(uint16_t x, uint16_t y, uint16_t w, uint16_t h,
                                   uint64_t physAddr, uint8_t *virt, uint16_t stride,
                                   uint8_t bpp) const {
            (void)x; (void)y; (void)w; (void)h;
            (void)physAddr; (void)virt; (void)stride; (void)bpp;
            return false;
        }
        virtual void brightness(uint8_t value) const = 0;
        /* Bytes per source pixel. Boards that render in a wider format override
         * this; the default preserves the original RGB565 contract. */
        virtual uint8_t bytesPerPixel(void) const { return 2; }
    };
}

#endif /* __FLINTOS_HAL_DISPLAY_H */
