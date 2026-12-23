#ifndef __FLINTOS_HAL_RANDOM_ESP_H
#define __FLINTOS_HAL_RANDOM_ESP_H

#include "flintos_hal_random.h"

class EspRandom : public HAL::Random {
public:
    bool fill(uint8_t *buf, uint32_t len) const;
};

#endif
