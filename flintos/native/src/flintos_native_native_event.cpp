
#include <string.h>
#include "flintos.h"
#include "flintos_event_queue.h"
#include "flintos_hal_key_board.h"
#include "flintos_native_native_event.h"

jbool NativeNativeEvent_PostKeyEvent(FNIEnv *env, jint action, jint keyCode, jbool capsLock) {
    if (action != HAL::ACTION_DOWN && action != HAL::ACTION_UP)
        return false;
    if (keyCode == HAL::KEYCODE_HOME)
        return false;
    FEvent keyEvent = {.type = KEY_EVENT, .data = {(uint32_t)action, (uint32_t)keyCode, (uint32_t)capsLock}};
    return FlintOS::postEvent(&keyEvent);
}
