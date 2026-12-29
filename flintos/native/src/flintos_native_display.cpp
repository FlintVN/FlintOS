
#include "flintos.h"
#include "flint_array_object.h"
#include "flintos_default_conf.h"
#include "flintos_native_display.h"
#include "flintos_display_service.h"

class JDisplay : public JObject {
public:
    jint getWidth() { return getFieldByIndex(0)->getInt32(); }
    jint getHeight() { return getFieldByIndex(1)->getInt32(); }
    jbyteArray getBuffer() { return (jbyteArray)getFieldByIndex(2)->getObj(); }
};

jint NativeDisplay_GetWidth(FNIEnv *env) {
    (void)env;
    return DISPLAY_WIDTH;
}

jint NativeDisplay_GetHeight(FNIEnv *env) {
    (void)env;
    return DISPLAY_HEIGHT;
}

jbool NativeDisplay_IsForeground(FNIEnv *env) {
    return FlintOS::isForeground((FProcess *)((FExec *)env)->getFlint());
}

jint NativeDisplay_getBrightness(FNIEnv *env) {
    return DisplaySrv::getBrightness();
}

jvoid NativeDisplay_SetBrightness(FNIEnv *env, jint value) {
    if (FlintOS::isForeground((FProcess *)((FExec *)env)->getFlint())) {
        if (value < 0) value = 0;
        else if (value > 100) value = 100;
        DisplaySrv::setBrightness(value);
    }
}

jvoid NativeDisplay_Present1(FNIEnv *env) {
    if (FlintOS::isForeground((FProcess *)((FExec *)env)->getFlint(), false))
        DisplaySrv::present(0, 0, DISPLAY_WIDTH, DISPLAY_HEIGHT);
    else
        FlintAPI::Thread::yield();
}

jvoid NativeDisplay_Present2(FNIEnv *env, jint x, jint y, jint w, jint h) {
    if (FlintOS::isForeground((FProcess *)((FExec *)env)->getFlint(), false))
        DisplaySrv::present(x, y, w, h);
    else
        FlintAPI::Thread::yield();
}
