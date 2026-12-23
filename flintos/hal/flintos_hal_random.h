#ifndef __FLINTOS_HAL_RANDOM_H
#define __FLINTOS_HAL_RANDOM_H

#include <stdint.h>

namespace HAL {

    class Random {
    public:

        virtual bool fill(uint8_t *buf, uint32_t len) const = 0;
    };
}

#endif
