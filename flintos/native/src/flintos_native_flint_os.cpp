
#include "flint_std.h"
#include "flintos.h"
#include "flintos_native_flint_os.h"

jbool NativeFlintOS_IsKeyLocked(FNIEnv *env, jint keyCode) {
    return FlintOS::isKeyLocked(keyCode);
}

jbool NativeFlintOS_HasHardwareKeyboard(FNIEnv *env) {
    return false;
}

jint NativeFlintOS_GetArchDataModel(FNIEnv *env) {
    (void)env;
    return sizeof(uintptr_t) * 8;
}
