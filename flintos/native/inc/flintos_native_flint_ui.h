

#ifndef __FLINTOS_NATIVE_FLINT_UI_H
#define __FLINTOS_NATIVE_FLINT_UI_H

#include "flint_native.h"

jint NativeFlintUI_GetArchDataModel(FNIEnv *env);

inline constexpr NativeMethod nativeFlintUiMethods[] = {
    NATIVE_METHOD("getArchDataModel", "()I", NativeFlintUI_GetArchDataModel),
};

#endif /* __FLINTOS_NATIVE_FLINT_UI_H */
