
#ifndef __FLINT_NATIVE_DISPLAY_GRAPHICS_FACTORY_H
#define __FLINT_NATIVE_DISPLAY_GRAPHICS_FACTORY_H

#include "flint_native.h"

jobject NativeDisplayGraphicsFactory_CreateImage1(FNIEnv *env, jobject obj, jint w, jint h);
jobject NativeDisplayGraphicsFactory_CreateImage2(FNIEnv *env, jobject obj, jintArray rgb, jint w, jint h, jbool processAlpha);
jobject NativeDisplayGraphicsFactory_CreateImage3(FNIEnv *env, jobject obj, jobject src, jint x, jint y, jint w, jint h, jint transform);

inline constexpr NativeMethod displayGraphicsFactoryMethods[] = {
    NATIVE_METHOD("createImage", "(II)Lflint/drawing/Image;",                         NativeDisplayGraphicsFactory_CreateImage1),
    NATIVE_METHOD("createImage", "([IIIZ)Lflint/drawing/Image;",                      NativeDisplayGraphicsFactory_CreateImage2),
    NATIVE_METHOD("createImage", "(Lflint/drawing/Image;IIIII)Lflint/drawing/Image;", NativeDisplayGraphicsFactory_CreateImage3),
};

#endif /* __FLINT_NATIVE_DISPLAY_GRAPHICS_FACTORY_H */
