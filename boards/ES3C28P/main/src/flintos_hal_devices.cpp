
#include "flintos_hal_devices.h"
#include "flintos_hal_wifi_esp.h"
#include "flintos_hal_audio_es8311.h"
#include "flintos_hal_touch_ft6336.h"
#include "flintos_hal_key_board_esp.h"
#include "flintos_hal_display_ili9341.h"
#include "flintos_hal_random_esp.h"

using namespace HAL;

const WiFi *Devices::wifi(void) {
    static constexpr EspWiFi wifi;
    return &wifi;
}

const Audio *Devices::audio(void) {
    static constexpr ES8311 audio;
    return &audio;
}

const Touch *Devices::touch(void) {
    static constexpr FT6336 touch;
    return &touch;
}

const KeyBoard *Devices::keyBoard(void) {
    static constexpr EspKeyBoard keyBoard;
    return &keyBoard;
}

const Display *Devices::display(void) {
    static constexpr ILI9341 display;
    return &display;
}

const Random *Devices::random(void) {
    static constexpr EspRandom random;
    return &random;
}
