
#ifndef __FLINTOS_NATIVE_MIDP_GRAPHICS_H
#define __FLINTOS_NATIVE_MIDP_GRAPHICS_H

#include "flint_native.h"

jbyteArray NativeMidpGraphics_GetImageData(FNIEnv *env, jobject img);
jvoid NativeMidpGraphics_FillRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h);
jvoid NativeMidpGraphics_DrawRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h);
jvoid NativeMidpGraphics_DrawLine(FNIEnv *env, jobject obj, jint x1, jint y1, jint x2, jint y2);
jvoid NativeMidpGraphics_FillRoundRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint aw, jint ah);
jvoid NativeMidpGraphics_DrawRoundRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint aw, jint ah);
jvoid NativeMidpGraphics_FillArc(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint sa, jint aa);
jvoid NativeMidpGraphics_DrawArc(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint sa, jint aa);
jvoid NativeMidpGraphics_FillTriangle(FNIEnv *env, jobject obj, jint x1, jint y1, jint x2, jint y2, jint x3, jint y3);
jvoid NativeMidpGraphics_DrawImage(FNIEnv *env, jobject obj, jobject img, jint x, jint y, jint anchor);
jvoid NativeMidpGraphics_DrawRegion(FNIEnv *env, jobject obj, jobject src, jint sx, jint sy, jint sw, jint sh, jint transform, jint dx, jint dy, jint anchor);
jvoid NativeMidpGraphics_DrawRGB(FNIEnv *env, jobject obj, jintArray rgb, jint offset, jint scanlength, jint x, jint y, jint w, jint h, jbool processAlpha);

inline constexpr NativeMethod midpGraphicsMethods[] = {
    NATIVE_METHOD("getImageData",  "(Lflint/drawing/Image;)[B",                   NativeMidpGraphics_GetImageData),
    NATIVE_METHOD("fillRect",      "(IIII)V",                                     NativeMidpGraphics_FillRect),
    NATIVE_METHOD("drawRect",      "(IIII)V",                                     NativeMidpGraphics_DrawRect),
    NATIVE_METHOD("drawLine",      "(IIII)V",                                     NativeMidpGraphics_DrawLine),
    NATIVE_METHOD("fillRoundRect", "(IIIIII)V",                                   NativeMidpGraphics_FillRoundRect),
    NATIVE_METHOD("drawRoundRect", "(IIIIII)V",                                   NativeMidpGraphics_DrawRoundRect),
    NATIVE_METHOD("fillArc",       "(IIIIII)V",                                   NativeMidpGraphics_FillArc),
    NATIVE_METHOD("drawArc",       "(IIIIII)V",                                   NativeMidpGraphics_DrawArc),
    NATIVE_METHOD("fillTriangle",  "(IIIIII)V",                                   NativeMidpGraphics_FillTriangle),
    NATIVE_METHOD("drawImage",     "(Ljavax/microedition/lcdui/Image;III)V",      NativeMidpGraphics_DrawImage),
    NATIVE_METHOD("drawRegion",    "(Ljavax/microedition/lcdui/Image;IIIIIIII)V", NativeMidpGraphics_DrawRegion),
    NATIVE_METHOD("drawRGB",       "([IIIIIIIZ)V",                                NativeMidpGraphics_DrawRGB),
};

#endif /* __FLINTOS_NATIVE_MIDP_GRAPHICS_H */
