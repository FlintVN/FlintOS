
#ifndef __FLINTOS_NATIVE_NATIVE_EVENT_H
#define __FLINTOS_NATIVE_NATIVE_EVENT_H

#include "flint_native.h"

jbool NativeNativeEvent_PostKeyEvent(FNIEnv *env, jint action, jint keyCode);

inline constexpr NativeMethod nativeEventMethods[] = {
    NATIVE_METHOD("postKeyEvent", "(II)Z", NativeNativeEvent_PostKeyEvent),
};

#endif /* __FLINTOS_NATIVE_NATIVE_EVENT_H */
