

#ifndef __FLINTOS_NATIVE_FLINT_OS_H
#define __FLINTOS_NATIVE_FLINT_OS_H

#include "flint_native.h"

jbool NativeFlintOS_IsKeyLocked(FNIEnv *env, jint keyCode);
jbool NativeFlintOS_HasHardwareKeyboard(FNIEnv *env);
jint NativeFlintOS_GetArchDataModel(FNIEnv *env);

inline constexpr NativeMethod flintOsMethods[] = {
    NATIVE_METHOD("isKeyLocked",         "(I)Z", NativeFlintOS_IsKeyLocked),
    NATIVE_METHOD("hasHardwareKeyboard", "()Z",  NativeFlintOS_HasHardwareKeyboard),
    NATIVE_METHOD("getArchDataModel",    "()I",  NativeFlintOS_GetArchDataModel),
};

#endif /* __FLINTOS_NATIVE_FLINT_OS_H */
