
#ifndef __FLINTOS_NATIVE_NATIVE_EVENT_H
#define __FLINTOS_NATIVE_NATIVE_EVENT_H

#include "flint_native.h"

jbool NativeNativeEvent_PostKeyEvent(FNIEnv *env, jint action, jint keyCode, jbool capsLock);

inline constexpr NativeMethod nativeEventMethods[] = {
    NATIVE_METHOD("postKeyEvent", "(IIZ)Z", NativeNativeEvent_PostKeyEvent),
};

#endif /* __FLINTOS_NATIVE_NATIVE_EVENT_H */
