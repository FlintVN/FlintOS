
#include "flint_java_object.h"
#include "flint_array_object.h"
#include "flint_rgb565_gfx.h"
#include "flintos_native_midp_graphics.h"

#define HCENTER         1
#define VCENTER         2
#define RIGHT           8
#define BOTTOM          32

typedef class : public JObject {
public:
    uint8_t *getData() { return (uint8_t *)getDataArray()->getData(); }
    jbyteArray getDataArray() { return (jbyteArray)getFieldByIndex(0)->getObj(); }
    int32_t getWidth() { return getFieldByIndex(1)->getInt32(); }
    int32_t getHeight() { return getFieldByIndex(2)->getInt32(); }
    int32_t getTx() { return getFieldByIndex(3)->getInt32(); }
    int32_t getTy() { return getFieldByIndex(4)->getInt32(); }
    int32_t getClipX() { return getFieldByIndex(5)->getInt32(); }
    int32_t getClipY() { return getFieldByIndex(6)->getInt32(); }
    int32_t getClipW() { return getFieldByIndex(7)->getInt32(); }
    int32_t getClipH() { return getFieldByIndex(8)->getInt32(); }
    uint32_t getColor() { return (uint32_t)getFieldByIndex(9)->getInt32(); }
} *JMidpGfx;

typedef class : public JObject {
public:
    jbool hasAlpha() { return getFieldByIndex(0)->getInt32(); }
    int32_t getWidth() { return getFieldByIndex(1)->getInt32(); }
    int32_t getHeight() { return getFieldByIndex(2)->getInt32(); }
    jbyteArray getDataArray() { return (jbyteArray)getFieldByIndex(3)->getObj(); }
} *JFlintImage;

static inline JFlintImage getFlintImage(jobject img) {
    return (JFlintImage)img->getFieldByIndex(0)->getObj();
}

static inline __attribute__((always_inline)) uint32_t colorRgb565(uint32_t rgb888) {
    return __builtin_bswap16(((rgb888 >> 8) & 0xF800) | ((rgb888 >> 5) & 0x07E0) | ((rgb888 >> 3) & 0x1F)) | (rgb888 & 0xFF000000);
}

class MidpGfx : public Rgb565Gfx {
public:
    const int32_t tx;
    const int32_t ty;

    MidpGfx(JMidpGfx g) : Rgb565Gfx(
        g->getWidth(),
        g->getHeight(),
        g->getClipX(),
        g->getClipY(),
        g->getClipX() + g->getClipW() - 1,
        g->getClipY() + g->getClipH() - 1,
        g->getData()
    ), tx(g->getTx()), ty(g->getTy()) {

    }

    bool isClipEmpty() const {
        return clipX2 < clipX1 || clipY2 < clipY1;
    }
};

static inline uint32_t getColor(jobject obj) {
    return colorRgb565(0xFF000000 | ((JMidpGfx)obj)->getColor());
}

static inline jint anchorX(jint x, jint w, jint anchor) {
    if (anchor & RIGHT) return x - w;
    if (anchor & HCENTER) return x - w / 2;
    return x;
}

static inline jint anchorY(jint y, jint h, jint anchor) {
    if (anchor & BOTTOM) return y - h;
    if (anchor & VCENTER) return y - h / 2;
    return y;
}

static void throwNullPointer(FNIEnv *env, const char *msg) {
    env->throwNew(env->findClass("java/lang/NullPointerException"), msg);
}

static void throwIllegalArgument(FNIEnv *env, const char *msg) {
    env->throwNew(env->findClass("java/lang/IllegalArgumentException"), msg);
}

jbyteArray NativeMidpGraphics_GetImageData(FNIEnv *env, jobject img) {
    if (img == NULL) {
        throwNullPointer(env, "img cannot be null");
        return NULL;
    }
    return ((JFlintImage)img)->getDataArray();
}

jvoid NativeMidpGraphics_FillRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h) {
    (void)env;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    g.fillRect(getColor(obj), x + g.tx, y + g.ty, w, h);
}

jvoid NativeMidpGraphics_DrawRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h) {
    (void)env;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    g.drawRect(getColor(obj), x + g.tx, y + g.ty, w, h);
}

jvoid NativeMidpGraphics_DrawLine(FNIEnv *env, jobject obj, jint x1, jint y1, jint x2, jint y2) {
    (void)env;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    g.drawLine(getColor(obj), x1 + g.tx, y1 + g.ty, x2 + g.tx, y2 + g.ty);
}

jvoid NativeMidpGraphics_FillRoundRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint aw, jint ah) {
    (void)env;
    (void)ah;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    jint r = aw >> 1;
    if (r <= 0)
        g.fillRect(getColor(obj), x + g.tx, y + g.ty, w, h);
    else
        g.fillRoundRect(getColor(obj), x + g.tx, y + g.ty, w, h, r, r, r, r);
}

jvoid NativeMidpGraphics_DrawRoundRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint aw, jint ah) {
    (void)env;
    (void)ah;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    jint r = aw >> 1;
    if (r <= 0)
        g.drawRect(getColor(obj), x + g.tx, y + g.ty, w, h);
    else
        g.drawRoundRect(getColor(obj), x + g.tx, y + g.ty, w, h, r, r, r, r);
}

jvoid NativeMidpGraphics_FillArc(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint sa, jint aa) {
    (void)env;
    (void)sa;
    (void)aa;
    /* TODO: Honor the arc angles; currently draws the full ellipse */
    if (w <= 0 || h <= 0) return;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    g.fillEllipse(getColor(obj), x + g.tx, y + g.ty, w, h);
}

jvoid NativeMidpGraphics_DrawArc(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint sa, jint aa) {
    (void)env;
    (void)sa;
    (void)aa;
    /* TODO: Honor the arc angles; currently draws the full ellipse */
    if (w <= 0 || h <= 0) return;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    g.drawEllipse(getColor(obj), x + g.tx, y + g.ty, w, h);
}

jvoid NativeMidpGraphics_FillTriangle(FNIEnv *env, jobject obj, jint x1, jint y1, jint x2, jint y2, jint x3, jint y3) {
    (void)env;
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    uint32_t color = getColor(obj);
    x1 += g.tx; y1 += g.ty;
    x2 += g.tx; y2 += g.ty;
    x3 += g.tx; y3 += g.ty;

    jint t;
    if (y1 > y2) { t = x1; x1 = x2; x2 = t; t = y1; y1 = y2; y2 = t; }
    if (y2 > y3) { t = x2; x2 = x3; x3 = t; t = y2; y2 = y3; y3 = t; }
    if (y1 > y2) { t = x1; x1 = x2; x2 = t; t = y1; y1 = y2; y2 = t; }

    if (y1 == y3) {
        jint xa = GFX_MIN(GFX_MIN(x1, x2), x3);
        jint xb = GFX_MAX(GFX_MAX(x1, x2), x3);
        g.fillRect(color, xa, y1, xb - xa + 1, 1);
        return;
    }

    jint yStart = GFX_MAX(y1, g.clipY1);
    jint yEnd = GFX_MIN(y3, g.clipY2);
    for (jint y = yStart; y <= yEnd; y++) {
        jint xa = (jint)(x1 + (int64_t)(x3 - x1) * (y - y1) / (y3 - y1));
        jint xb;
        if (y < y2)
            xb = (jint)(x1 + (int64_t)(x2 - x1) * (y - y1) / (y2 - y1));
        else if (y3 == y2)
            xb = x2;
        else
            xb = (jint)(x2 + (int64_t)(x3 - x2) * (y - y2) / (y3 - y2));
        if (xa > xb) { t = xa; xa = xb; xb = t; }
        g.fillRect(color, xa, y, xb - xa + 1, 1);
    }
}

jvoid NativeMidpGraphics_DrawImage(FNIEnv *env, jobject obj, jobject img, jint x, jint y, jint anchor) {
    if (img == NULL) {
        throwNullPointer(env, "img cannot be null");
        return;
    }
    JFlintImage fimg = getFlintImage(img);
    jint imgw = fimg->getWidth();
    jint imgh = fimg->getHeight();
    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    x = anchorX(x, imgw, anchor) + g.tx;
    y = anchorY(y, imgh, anchor) + g.ty;
    Image cimg(fimg->hasAlpha(), imgw, imgh, fimg->getDataArray()->getData());
    g.drawImage(&cimg, x, y);
}

jvoid NativeMidpGraphics_DrawRegion(FNIEnv *env, jobject obj, jobject src, jint sx, jint sy, jint sw, jint sh, jint transform, jint dx, jint dy, jint anchor) {
    if (src == NULL) {
        throwNullPointer(env, "src cannot be null");
        return;
    }
    if (transform < 0 || transform > 7) {
        throwIllegalArgument(env, "Invalid transform");
        return;
    }
    JFlintImage fimg = getFlintImage(src);
    jbyteArray srcData = fimg->getDataArray();
    if (srcData == ((JMidpGfx)obj)->getDataArray()) {
        throwIllegalArgument(env, "src is the same image as the destination of this Graphics object");
        return;
    }
    jint imgw = fimg->getWidth();
    jint imgh = fimg->getHeight();
    if (sw < 0 || sh < 0 || sx < 0 || sy < 0 || sx > imgw - sw || sy > imgh - sh) {
        throwIllegalArgument(env, "The source region exceeds the bounds of the source image");
        return;
    }
    if (sw == 0 || sh == 0) return;

    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    bool swap = (transform & 4) != 0;
    dx = anchorX(dx, swap ? sh : sw, anchor) + g.tx;
    dy = anchorY(dy, swap ? sw : sh, anchor) + g.ty;
    Image cimg(fimg->hasAlpha(), imgw, imgh, srcData->getData());
    g.drawRegion(&cimg, sx, sy, sw, sh, (uint8_t)transform, dx, dy);
}

jvoid NativeMidpGraphics_DrawRGB(FNIEnv *env, jobject obj, jintArray rgb, jint offset, jint scanlength, jint x, jint y, jint w, jint h, jbool processAlpha) {
    if (rgb == NULL) {
        throwNullPointer(env, "rgbData cannot be null");
        return;
    }
    if (w <= 0 || h <= 0) return;

    int64_t lastRow = (int64_t)(h - 1) * scanlength;
    int64_t minIdx = (int64_t)offset + (lastRow < 0 ? lastRow : 0);
    int64_t maxIdx = (int64_t)offset + (lastRow > 0 ? lastRow : 0) + w - 1;
    if (minIdx < 0 || maxIdx >= (int64_t)rgb->getLength()) {
        env->throwNew(env->findClass("java/lang/ArrayIndexOutOfBoundsException"), "The requested access exceeds the bounds of rgbData");
        return;
    }

    MidpGfx g((JMidpGfx)obj);
    if (g.isClipEmpty()) return;
    uint32_t *pixels = &((uint32_t *)rgb->getData())[offset];
    g.drawRgb(pixels, scanlength, x + g.tx, y + g.ty, w, h, processAlpha);
}
