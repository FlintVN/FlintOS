
#include "flint_std.h"
#include "flintos_native_flint_ui.h"

jint NativeFlintUI_GetArchDataModel(FNIEnv *env) {
    (void)env;
    return sizeof(uintptr_t) * 8;
}
