
#ifndef __FLINT_NATIVE_DISPLAY_GRAPHICS_H
#define __FLINT_NATIVE_DISPLAY_GRAPHICS_H

#include "flint_native.h"

jvoid NativeDisplayGraphics_Clear1(FNIEnv *env, jobject obj);
jvoid NativeDisplayGraphics_Clear2(FNIEnv *env, jobject obj, jint c);
jvoid NativeDisplayGraphics_Clear3(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h);
jvoid NativeDisplayGraphics_Clear4(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h);
jvoid NativeDisplayGraphics_DrawLine(FNIEnv *env, jobject obj, jint c, jint x1, jint y1, jint x2, jint y2);
jvoid NativeDisplayGraphics_DrawRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h);
jvoid NativeDisplayGraphics_FillRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h);
jvoid NativeDisplayGraphics_DrawRoundRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jint r1, jint r2, jint r3, jint r4);
jvoid NativeDisplayGraphics_FillRoundRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jint r1, jint r2, jint r3, jint r4);
jvoid NativeDisplayGraphics_DrawEllipse(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h);
jvoid NativeDisplayGraphics_FillEllipse(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h);
jvoid NativeDisplayGraphics_DrawArc(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jfloat startAngle, jfloat sweepAngle);
jvoid NativeDisplayGraphics_FillArc(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jfloat startAngle, jfloat sweepAngle);
jvoid NativeDisplayGraphics_DrawPolygon(FNIEnv *env, jobject obj, jint c, jobject points);
jvoid NativeDisplayGraphics_FillPolygon(FNIEnv *env, jobject obj, jint c, jobject points);
jvoid NativeDisplayGraphics_DrawChar(FNIEnv *env, jobject obj, jchar ch, jobject font, jint c, jint x, jint y);
jvoid NativeDisplayGraphics_DrawString(FNIEnv *env, jobject obj, jstring str, jobject font, jint c, jint x, jint y);
jvoid NativeDisplayGraphics_DrawImage1(FNIEnv *env, jobject obj, jobject img, jint x, jint y);
jvoid NativeDisplayGraphics_DrawImage2(FNIEnv *env, jobject obj, jobject img, jint x, jint y, jint w, jint h);
jvoid NativeDisplayGraphics_DrawRgb(FNIEnv *env, jobject obj, jintArray rgb, jint offset, jint scanlength, jint x, jint y, jint width, jint height, jbool processAlpha);
jvoid NativeDisplayGraphics_DrawRegion(FNIEnv *env, jobject obj, jobject src, jint sx, jint sy, jint sw, jint sh, jint transform, jint dx, jint dy);

inline constexpr NativeMethod displayGraphicsMethods[] = {
    NATIVE_METHOD("clear",         "()V",                                           NativeDisplayGraphics_Clear1),
    NATIVE_METHOD("clear",         "(I)V",                                          NativeDisplayGraphics_Clear2),
    NATIVE_METHOD("clear",         "(IIII)V",                                       NativeDisplayGraphics_Clear3),
    NATIVE_METHOD("clear",         "(IIIII)V",                                      NativeDisplayGraphics_Clear4),
    NATIVE_METHOD("drawLine",      "(IIIII)V",                                      NativeDisplayGraphics_DrawLine),
    NATIVE_METHOD("drawRect",      "(IIIII)V",                                      NativeDisplayGraphics_DrawRect),
    NATIVE_METHOD("fillRect",      "(IIIII)V",                                      NativeDisplayGraphics_FillRect),
    NATIVE_METHOD("drawRoundRect", "(IIIIIIIII)V",                                  NativeDisplayGraphics_DrawRoundRect),
    NATIVE_METHOD("fillRoundRect", "(IIIIIIIII)V",                                  NativeDisplayGraphics_FillRoundRect),
    NATIVE_METHOD("drawEllipse",   "(IIIII)V",                                      NativeDisplayGraphics_DrawEllipse),
    NATIVE_METHOD("fillEllipse",   "(IIIII)V",                                      NativeDisplayGraphics_FillEllipse),
    NATIVE_METHOD("drawArc",       "(IIIIIFF)V",                                    NativeDisplayGraphics_DrawArc),
    NATIVE_METHOD("fillArc",       "(IIIIIFF)V",                                    NativeDisplayGraphics_FillArc),
    NATIVE_METHOD("drawPolygon",   "(I[Lflint/drawing/Point;)V",                    NativeDisplayGraphics_DrawPolygon),
    NATIVE_METHOD("fillPolygon",   "(I[Lflint/drawing/Point;)V",                    NativeDisplayGraphics_FillPolygon),
    NATIVE_METHOD("drawChar",      "(CLflint/drawing/Font;III)V",                   NativeDisplayGraphics_DrawChar),
    NATIVE_METHOD("drawString",    "(Ljava/lang/String;Lflint/drawing/Font;III)V",  NativeDisplayGraphics_DrawString),
    NATIVE_METHOD("drawImage",     "(Lflint/drawing/Image;II)V",                    NativeDisplayGraphics_DrawImage1),
    NATIVE_METHOD("drawImage",     "(Lflint/drawing/Image;IIII)V",                  NativeDisplayGraphics_DrawImage2),
    NATIVE_METHOD("drawRgb",       "([IIIIIIIZ)V",                                  NativeDisplayGraphics_DrawRgb),
    NATIVE_METHOD("drawRegion",    "(Lflint/drawing/Image;IIIIIII)V",               NativeDisplayGraphics_DrawRegion),
};

#endif /* __FLINT_NATIVE_DISPLAY_GRAPHICS_H */
