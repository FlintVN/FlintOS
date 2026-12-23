
#include "esp_random.h"
#include "flintos_hal_random_esp.h"

bool EspRandom::fill(uint8_t *buf, uint32_t len) const {
    esp_fill_random(buf, len);
    return true;
}
