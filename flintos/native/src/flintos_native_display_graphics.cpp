
#include "flintos.h"
#include "flint_java_string.h"
#include "flint_array_object.h"
#include "flint_rgb565_gfx.h"
#include "flintos_display_service.h"
#include "flintos_native_display_graphics.h"

typedef class : public JObject {
public:
    int32_t getX() { return getFieldByIndex(0)->getInt32(); }
    int32_t getY() { return getFieldByIndex(1)->getInt32(); }
    int32_t getW() { return getFieldByIndex(2)->getInt32(); }
    int32_t getH() { return getFieldByIndex(3)->getInt32(); }
    int32_t getClipX1() { return getFieldByIndex(4)->getInt32(); }
    int32_t getClipY1() { return getFieldByIndex(5)->getInt32(); }
    int32_t getClipX2() { return getClipX1() + getFieldByIndex(6)->getInt32() - 1; }
    int32_t getClipY2() { return getClipY1() + getFieldByIndex(7)->getInt32() - 1; }
    uint8_t *getData() {
        jbyteArray byteArray = (jbyteArray)getFieldByIndex(8)->getObj();
        return byteArray == NULL ? NULL : (uint8_t *)byteArray->getData();
    }
} *JDisplayGfx;

class DisplayGfxInitHelper : public Rgb565Gfx {
public:
    DisplayGfxInitHelper(JDisplayGfx jgfx, uint8_t *buff) : Rgb565Gfx(
        jgfx->getW(),
        jgfx->getH(),
        jgfx->getClipX1(),
        jgfx->getClipY1(),
        jgfx->getClipX2(),
        jgfx->getClipY2(),
        buff
    ) {

    }
};

static inline __attribute__((always_inline)) uint32_t colorRgb565(uint32_t rgb888) {
    return __builtin_bswap16(((rgb888 >> 8) & 0xF800) | ((rgb888 >> 5) & 0x07E0) | ((rgb888 >> 3) & 0x1F)) | (rgb888 & 0xFF000000);
}

static inline __attribute__((always_inline)) uint8_t *getGraphicsBuffer(FNIEnv *env, jobject obj) {
    uint8_t *buff = ((JDisplayGfx)obj)->getData();
    if (buff != NULL)
        return buff;
    else if (FlintOS::isForeground((FProcess *)((FExec *)env)->getFlint(), false))
        return DisplaySrv::getFrameBuffer();
    return NULL;
}

jvoid NativeDisplayGraphics_Clear1(FNIEnv *env, jobject obj) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    g.clear(0);
}

jvoid NativeDisplayGraphics_Clear2(FNIEnv *env, jobject obj, jint c) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    g.clear(color);
}

jvoid NativeDisplayGraphics_Clear3(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    if ((x | y) == 0 && w == g.width && h == g.height)
        g.clear(0);
    else
        g.clear(0, x, y, w, h);
}

jvoid NativeDisplayGraphics_Clear4(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    if ((x | y) == 0 && w == g.width && h == g.height)
        g.clear(color);
    else
        g.clear(color, x, y, w, h);
}

jvoid NativeDisplayGraphics_DrawLine(FNIEnv *env, jobject obj, jint c, jint x1, jint y1, jint x2, jint y2) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    g.drawLine(color, x1 + ox, y1 + oy, x2 + ox, y2 + oy);
}

jvoid NativeDisplayGraphics_DrawRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    g.drawRect(color, x + ox, y + oy, w, h);
}

jvoid NativeDisplayGraphics_FillRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    g.fillRect(color, x + ox, y + oy, w, h);
}

jvoid NativeDisplayGraphics_DrawRoundRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jint r1, jint r2, jint r3, jint r4) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    if (r1 < 0) r1 = 0;
    if (r2 < 0) r2 = 0;
    if (r3 < 0) r3 = 0;
    if (r4 < 0) r4 = 0;
    if (!r1 && !r2 && !r3 && !r4)
        g.drawRect(color, x + ox, y + oy, w, h);
    else
        g.drawRoundRect(color, x + ox, y + oy, w, h, r1, r2, r3, r4);
}

jvoid NativeDisplayGraphics_FillRoundRect(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jint r1, jint r2, jint r3, jint r4) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    if (r1 < 0) r1 = 0;
    if (r2 < 0) r2 = 0;
    if (r3 < 0) r3 = 0;
    if (r4 < 0) r4 = 0;
    if (!r1 && !r2 && !r3 && !r4)
        g.fillRect(color, x + ox, y + oy, w, h);
    else
        g.fillRoundRect(color, x + ox, y + oy, w, h, r1, r2, r3, r4);
}

jvoid NativeDisplayGraphics_DrawEllipse(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    g.drawEllipse(color, x + ox, y + oy, w, h);
}

jvoid NativeDisplayGraphics_FillEllipse(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    g.fillEllipse(color, x + ox, y + oy, w, h);
}

jvoid NativeDisplayGraphics_DrawArc(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jfloat startAngle, jfloat sweepAngle) {
    // TODO
}

jvoid NativeDisplayGraphics_FillArc(FNIEnv *env, jobject obj, jint c, jint x, jint y, jint w, jint h, jfloat startAngle, jfloat sweepAngle) {
    // TODO
}

jvoid NativeDisplayGraphics_DrawPolygon(FNIEnv *env, jobject obj, jint c, jobject points) {
    // TODO
}

jvoid NativeDisplayGraphics_FillPolygon(FNIEnv *env, jobject obj, jint c, jobject points) {
    // TODO
}

jvoid NativeDisplayGraphics_DrawChar(FNIEnv *env, jobject obj, jchar ch, jobject font, jint c, jint x, jint y) {
    if (font == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "font cannot be null");
        return;
    }
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    Font *f = (Font *)((jbyteArray)font->getFieldByIndex(0)->getObj())->getData();
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    g.drawChar((uint32_t)ch, f, color, x + ox, y + oy);
}

jvoid NativeDisplayGraphics_DrawString(FNIEnv *env, jobject obj, jstring str, jobject font, jint c, jint x, jint y) {
    if (str == NULL) return;
    if (font == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "font cannot be null");
        return;
    }
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    Font *f = (Font *)((jbyteArray)font->getFieldByIndex(0)->getObj())->getData();
    jint color = colorRgb565(c);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    if (str->getCoder() == 0)
        g.drawLatin1((uint8_t *)str->getAscii(), str->getLength(), f, color, x + ox, y + oy);
    else
        g.drawUTF16((uint8_t *)str->getAscii(), str->getLength(), f, color, x + ox, y + oy);
}

jvoid NativeDisplayGraphics_DrawImage1(FNIEnv *env, jobject obj, jobject img, jint x, jint y) {
    if (img == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "img cannot be null");
        return;
    }
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jbool hasAlpha = img->getFieldByIndex(0)->getInt32();
    jint imgw = img->getFieldByIndex(1)->getInt32();
    jint imgh = img->getFieldByIndex(2)->getInt32();
    int8_t *data = ((jbyteArray)img->getFieldByIndex(3)->getObj())->getData();
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    Image cimg(hasAlpha, imgw, imgh, data);
    g.drawImage(&cimg, x + ox, y + oy);
}

jvoid NativeDisplayGraphics_DrawImage2(FNIEnv *env, jobject obj, jobject img, jint x, jint y, jint w, jint h) {
    if (img == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "img cannot be null");
        return;
    }
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jbool hasAlpha = img->getFieldByIndex(0)->getInt32();
    jint imgw = img->getFieldByIndex(1)->getInt32();
    jint imgh = img->getFieldByIndex(2)->getInt32();
    int8_t *data = ((jbyteArray)img->getFieldByIndex(3)->getObj())->getData();
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    Image cimg(hasAlpha, imgw, imgh, data);
    g.drawImage(&cimg, x + ox, y + oy, w, h);
}

jvoid NativeDisplayGraphics_DrawRgb(FNIEnv *env, jobject obj, jintArray rgb, jint offset, jint scanlength, jint x, jint y, jint width, jint height, jbool processAlpha) {
    if (rgb == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "rgb array cannot be null");
        return;
    }
    if (width <= 0 || height <= 0) return;

    int64_t lastRow = (int64_t)(height - 1) * scanlength;
    int64_t minIdx = (int64_t)offset + (lastRow < 0 ? lastRow : 0);
    int64_t maxIdx = (int64_t)offset + (lastRow > 0 ? lastRow : 0) + width - 1;
    if (minIdx < 0 || maxIdx >= (int64_t)rgb->getLength()) {
        env->throwNew(env->findClass("java/lang/ArrayIndexOutOfBoundsException"), "The requested access exceeds the bounds of rgb array");
        return;
    }

    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    uint32_t *pixels = &((uint32_t *)rgb->getData())[offset];
    g.drawRgb(pixels, scanlength, x + ox, y + oy, width, height, processAlpha);
}

jvoid NativeDisplayGraphics_DrawRegion(FNIEnv *env, jobject obj, jobject src, jint sx, jint sy, jint sw, jint sh, jint transform, jint dx, jint dy) {
    if (src == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "src cannot be null");
        return;
    }
    if (transform < 0 || transform > 7) {
        env->throwNew(env->findClass("java/lang/IllegalArgumentException"), "Invalid transform");
        return;
    }
    jbyteArray srcData = (jbyteArray)src->getFieldByIndex(3)->getObj();
    if (srcData == (jbyteArray)obj->getFieldByIndex(8)->getObj()) {
        env->throwNew(env->findClass("java/lang/IllegalArgumentException"), "src is the same image as the destination of this Graphics object");
        return;
    }
    jbool hasAlpha = src->getFieldByIndex(0)->getInt32();
    jint imgw = src->getFieldByIndex(1)->getInt32();
    jint imgh = src->getFieldByIndex(2)->getInt32();
    if (sw < 0 || sh < 0 || sx < 0 || sy < 0 || sx > imgw - sw || sy > imgh - sh) {
        env->throwNew(env->findClass("java/lang/IllegalArgumentException"), "The source region exceeds the bounds of the source image");
        return;
    }
    if (sw == 0 || sh == 0) return;

    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    DisplayGfxInitHelper g((JDisplayGfx)obj, buff);
    jint ox = ((JDisplayGfx)obj)->getX();
    jint oy = ((JDisplayGfx)obj)->getY();
    Image cimg(hasAlpha, imgw, imgh, srcData->getData());
    g.drawRegion(&cimg, sx, sy, sw, sh, (uint8_t)transform, dx + ox, dy + oy);
}
