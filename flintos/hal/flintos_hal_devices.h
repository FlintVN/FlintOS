
#ifndef __FLINTOS_HAL_DEVICES_H
#define __FLINTOS_HAL_DEVICES_H

#include "flintos_hal_wifi.h"
#include "flintos_hal_audio.h"
#include "flintos_hal_touch.h"
#include "flintos_hal_display.h"
#include "flintos_hal_key_board.h"
#include "flintos_hal_random.h"

namespace HAL {
    class Devices {
    public:
        static const WiFi *wifi(void);
        static const Audio *audio(void);
        static const Touch *touch(void);
        static const KeyBoard *keyBoard(void);
        static const Display *display(void);
        static const Random *random(void);
        static bool isTimeSynchronized(void);
    };
}

#endif /* __FLINTOS_HAL_DEVICES_H */
