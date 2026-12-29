
#ifndef __FLINTOS_NATIVE_DISPLAY_H
#define __FLINTOS_NATIVE_DISPLAY_H

#include "flint_native.h"

jint NativeDisplay_GetWidth(FNIEnv *env);
jint NativeDisplay_GetHeight(FNIEnv *env);
jbool NativeDisplay_IsForeground(FNIEnv *env);
jint NativeDisplay_getBrightness(FNIEnv *env);
jvoid NativeDisplay_SetBrightness(FNIEnv *env, jint value);
jvoid NativeDisplay_Present1(FNIEnv *env);
jvoid NativeDisplay_Present2(FNIEnv *env, jint x, jint y, jint w, jint h);

inline constexpr NativeMethod displayMethods[] = {
    NATIVE_METHOD("getWidth",         "()I",     NativeDisplay_GetWidth),
    NATIVE_METHOD("getHeight",        "()I",     NativeDisplay_GetHeight),
    NATIVE_METHOD("isForeground",     "()Z",     NativeDisplay_IsForeground),
    NATIVE_METHOD("getBrightness",    "()I",     NativeDisplay_getBrightness),
    NATIVE_METHOD("setBrightness",    "(I)V",    NativeDisplay_SetBrightness),
    NATIVE_METHOD("present",          "()V",     NativeDisplay_Present1),
    NATIVE_METHOD("present",          "(IIII)V", NativeDisplay_Present2),
};

#endif /* __FLINTOS_NATIVE_DISPLAY_H */
