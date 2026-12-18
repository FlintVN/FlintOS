
#include "flintos_hal_devices.h"
#include "flintos_hal_wifi_k230.h"
#include "flintos_hal_audio_k230.h"
#include "flintos_hal_touch_k230.h"
#include "flintos_hal_key_board_k230.h"
#include "flintos_hal_display_k230.h"

using namespace HAL;

const WiFi *Devices::wifi(void) {
    static const K230WiFi wifi;
    return &wifi;
}

const Audio *Devices::audio(void) {
    static const K230Audio audio;
    return &audio;
}

const Touch *Devices::touch(void) {
    static const K230Touch touch;
    return &touch;
}

const KeyBoard *Devices::keyBoard(void) {
    static const K230KeyBoard keyBoard;
    return &keyBoard;
}

const Display *Devices::display(void) {
    static const K230Display display;
    return &display;
}
