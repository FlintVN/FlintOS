
#include "flintos.h"
#include "flint_java_string.h"
#include "flint_array_object.h"
#include "flint_rgb565_gfx.h"
#include "flintos_display_service.h"
#include "flintos_native_midp_graphics.h"

#define HCENTER     1
#define VCENTER     2
#define LEFT        4
#define RIGHT       8
#define TOP         16
#define BOTTOM      32
#define BASELINE    64

typedef class : public JObject {
public:
    int32_t getX() { return getFieldByIndex(0)->getInt32(); }
    int32_t getY() { return getFieldByIndex(1)->getInt32(); }
    int32_t getW() { return getFieldByIndex(2)->getInt32(); }
    int32_t getH() { return getFieldByIndex(3)->getInt32(); }
    int32_t getClipX() { return getFieldByIndex(4)->getInt32(); }
    int32_t getClipY() { return getFieldByIndex(5)->getInt32(); }
    int32_t getClipW() { return getFieldByIndex(6)->getInt32(); }
    int32_t getClipH() { return getFieldByIndex(7)->getInt32(); }
    int32_t getClipX2() { return getClipX() + getClipW() - 1; }
    int32_t getClipY2() { return getClipY() + getClipH() - 1; }
    jobject getTarget() { return getFieldByIndex(8)->getObj(); }
    uint8_t *getData() {
        jobject target = getTarget();
        if (target == NULL) return NULL;
        jbyteArray byteArray = (jbyteArray)target->getFieldByIndex(3)->getObj();
        return byteArray == NULL ? NULL : (uint8_t *)byteArray->getData();
    }
    int32_t getColor() { return getFieldByIndex(9)->getInt32(); }

    void setClipX(int32_t val) { getFieldByIndex(4)->setInt32(val); }
    void setClipY(int32_t val) { getFieldByIndex(5)->setInt32(val); }
    void setClipW(int32_t val) { getFieldByIndex(6)->setInt32(val); }
    void setClipH(int32_t val) { getFieldByIndex(7)->setInt32(val); }
} *JMidpGfx;

class MidpGfxInitHelper : public Rgb565Gfx {
public:
    MidpGfxInitHelper(JMidpGfx jgfx, uint8_t *buff) : Rgb565Gfx(
        jgfx->getW(),
        jgfx->getH(),
        jgfx->getClipX(),
        jgfx->getClipY(),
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
    uint8_t *buff = ((JMidpGfx)obj)->getData();
    if (buff != NULL)
        return buff;
    else if (FlintOS::isForeground((FProcess *)((FExec *)env)->getFlint(), false))
        return DisplaySrv::getFrameBuffer();
    return NULL;
}

static inline __attribute__((always_inline)) int32_t anchorX(int32_t x, int32_t w, int32_t anchor) {
    if (anchor & RIGHT)
        return x - w;
    if (anchor & HCENTER)
        return x - w / 2;
    return x;
}

static inline __attribute__((always_inline)) int32_t anchorY(int32_t y, int32_t h, int32_t anchor) {
    if (anchor & BOTTOM)
        return y - h;
    if (anchor & VCENTER)
        return y - h / 2;
    return y;
}

jvoid NativeMidpGraphics_SetClip(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h) {
    (void)env;
    JMidpGfx g = (JMidpGfx)obj;
    if (w < 0 || h < 0) {
        w = 0;
        h = 0;
    }
    int64_t rx = (int64_t)x + g->getX();
    int64_t ry = (int64_t)y + g->getY();
    int64_t gw = g->getW();
    int64_t gh = g->getH();
    int32_t x1 = (int32_t)GFX_MIN(GFX_MAX(rx, (int64_t)0), gw);
    int32_t y1 = (int32_t)GFX_MIN(GFX_MAX(ry, (int64_t)0), gh);
    int32_t x2 = (int32_t)GFX_MIN(rx + w, gw);
    int32_t y2 = (int32_t)GFX_MIN(ry + h, gh);
    g->setClipX(x1);
    g->setClipY(y1);
    g->setClipW(x2 > x1 ? x2 - x1 : 0);
    g->setClipH(y2 > y1 ? y2 - y1 : 0);
}

jvoid NativeMidpGraphics_ClipRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h) {
    (void)env;
    JMidpGfx g = (JMidpGfx)obj;
    if (w < 0 || h < 0) {
        w = 0;
        h = 0;
    }
    int64_t rx = (int64_t)x + g->getX();
    int64_t ry = (int64_t)y + g->getY();
    int64_t cx1 = g->getClipX();
    int64_t cy1 = g->getClipY();
    int64_t cx2 = cx1 + g->getClipW();
    int64_t cy2 = cy1 + g->getClipH();
    int32_t x1 = (int32_t)GFX_MIN(GFX_MAX(rx, cx1), cx2);
    int32_t y1 = (int32_t)GFX_MIN(GFX_MAX(ry, cy1), cy2);
    int32_t x2 = (int32_t)GFX_MIN(rx + w, cx2);
    int32_t y2 = (int32_t)GFX_MIN(ry + h, cy2);
    g->setClipX(x1);
    g->setClipY(y1);
    g->setClipW(x2 > x1 ? x2 - x1 : 0);
    g->setClipH(y2 > y1 ? y2 - y1 : 0);
}

jvoid NativeMidpGraphics_FillRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h) {
    if (w <= 0 || h <= 0) return;
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    g.fillRect(color, x + jg->getX(), y + jg->getY(), w, h);
}

jvoid NativeMidpGraphics_DrawRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h) {
    if (w < 0 || h < 0) return;
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    g.drawRect(color, x + jg->getX(), y + jg->getY(), w, h);
}

jvoid NativeMidpGraphics_DrawLine(FNIEnv *env, jobject obj, jint x1, jint y1, jint x2, jint y2) {
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    jint ox = jg->getX();
    jint oy = jg->getY();
    g.drawLine(color, x1 + ox, y1 + oy, x2 + ox, y2 + oy);
}

jvoid NativeMidpGraphics_FillRoundRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint aw, jint ah) {
    (void)ah;
    if (w <= 0 || h <= 0) return;
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    jint ox = jg->getX();
    jint oy = jg->getY();
    jint r = aw >> 1;
    if (r <= 0)
        g.fillRect(color, x + ox, y + oy, w, h);
    else
        g.fillRoundRect(color, x + ox, y + oy, w, h, r, r, r, r);
}

jvoid NativeMidpGraphics_DrawRoundRect(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint aw, jint ah) {
    (void)ah;
    if (w < 0 || h < 0) return;
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    jint ox = jg->getX();
    jint oy = jg->getY();
    jint r = aw >> 1;
    if (r <= 0)
        g.drawRect(color, x + ox, y + oy, w, h);
    else
        g.drawRoundRect(color, x + ox, y + oy, w, h, r, r, r, r);
}

jvoid NativeMidpGraphics_FillArc(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint sa, jint aa) {
    (void)sa;
    (void)aa;
    if (w <= 0 || h <= 0) return;
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    g.fillEllipse(color, x + jg->getX(), y + jg->getY(), w, h);
}

jvoid NativeMidpGraphics_DrawArc(FNIEnv *env, jobject obj, jint x, jint y, jint w, jint h, jint sa, jint aa) {
    (void)sa;
    (void)aa;
    if (w < 0 || h < 0) return;
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    g.drawEllipse(color, x + jg->getX(), y + jg->getY(), w, h);
}

jvoid NativeMidpGraphics_FillTriangle(FNIEnv *env, jobject obj, jint x1, jint y1, jint x2, jint y2, jint x3, jint y3) {
    // TODO
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jint color = colorRgb565(jg->getColor());
    jint ox = jg->getX();
    jint oy = jg->getY();
    g.drawLine(color, x1 + ox, y1 + oy, x2 + ox, y2 + oy);
    g.drawLine(color, x2 + ox, y2 + oy, x3 + ox, y3 + oy);
    g.drawLine(color, x3 + ox, y3 + oy, x1 + ox, y1 + oy);
}

jvoid NativeMidpGraphics_DrawString(FNIEnv *env, jobject obj, jstring s, jint x, jint y, jint anchor) {
    // TODO
    (void)env;
    (void)obj;
    (void)s;
    (void)x;
    (void)y;
    (void)anchor;
}

jvoid NativeMidpGraphics_DrawSubstring(FNIEnv *env, jobject obj, jstring s, jint off, jint len, jint x, jint y, jint anchor) {
    // TODO
    (void)env;
    (void)obj;
    (void)s;
    (void)off;
    (void)len;
    (void)x;
    (void)y;
    (void)anchor;
}

jvoid NativeMidpGraphics_DrawChar(FNIEnv *env, jobject obj, jchar c, jint x, jint y, jint anchor) {
    // TODO
    (void)env;
    (void)obj;
    (void)c;
    (void)x;
    (void)y;
    (void)anchor;
}

jvoid NativeMidpGraphics_DrawChars(FNIEnv *env, jobject obj, jcharArray data, jint off, jint len, jint x, jint y, jint anchor) {
    // TODO
    (void)env;
    (void)obj;
    (void)data;
    (void)off;
    (void)len;
    (void)x;
    (void)y;
    (void)anchor;
}

jvoid NativeMidpGraphics_DrawImage(FNIEnv *env, jobject obj, jobject img, jint x, jint y, jint anchor) {
    if (img == NULL) return;
    jobject fimg = img->getFieldByIndex(0)->getObj();
    if (fimg == NULL) return;
    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    jbool hasAlpha = fimg->getFieldByIndex(0)->getInt32();
    jint imgw = fimg->getFieldByIndex(1)->getInt32();
    jint imgh = fimg->getFieldByIndex(2)->getInt32();
    int8_t *data = ((jbyteArray)fimg->getFieldByIndex(3)->getObj())->getData();
    if (anchor & (RIGHT | HCENTER))
        x = anchorX(x, imgw, anchor);
    if (anchor & (BOTTOM | VCENTER))
        y = anchorY(y, imgh, anchor);
    Image cimg(hasAlpha, imgw, imgh, data);
    g.drawImage(&cimg, x + jg->getX(), y + jg->getY());
}

jvoid NativeMidpGraphics_DrawRegion(FNIEnv *env, jobject obj, jobject src, jint sx, jint sy, jint sw, jint sh, jint transform, jint dx, jint dy, jint anchor) {
    if (src == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "src cannot be null");
        return;
    }
    if (transform < 0 || transform > 7) {
        env->throwNew(env->findClass("java/lang/IllegalArgumentException"), "Invalid transform");
        return;
    }
    jobject fimg = src->getFieldByIndex(0)->getObj();
    if (fimg == NULL) {
        env->throwNew(env->findClass("java/lang/NullPointerException"), "src cannot be null");
        return;
    }
    JMidpGfx jg = (JMidpGfx)obj;
    if (fimg == jg->getTarget()) {
        env->throwNew(env->findClass("java/lang/IllegalArgumentException"), "src is the same image as the destination of this Graphics object");
        return;
    }
    jbyteArray srcData = (jbyteArray)fimg->getFieldByIndex(3)->getObj();
    jbool hasAlpha = fimg->getFieldByIndex(0)->getInt32();
    jint imgw = fimg->getFieldByIndex(1)->getInt32();
    jint imgh = fimg->getFieldByIndex(2)->getInt32();
    if (sw < 0 || sh < 0 || sx < 0 || sy < 0 || sx > imgw - sw || sy > imgh - sh) {
        env->throwNew(env->findClass("java/lang/IllegalArgumentException"), "The source region exceeds the bounds of the source image");
        return;
    }
    if (sw == 0 || sh == 0) return;

    uint8_t *buff = getGraphicsBuffer(env, obj);
    if (buff == NULL) return;
    MidpGfxInitHelper g(jg, buff);
    if (anchor & (RIGHT | HCENTER | BOTTOM | VCENTER)) {
        bool swap = (transform & 4) != 0;
        if (anchor & (RIGHT | HCENTER))
            dx = anchorX(dx, swap ? sh : sw, anchor);
        if (anchor & (BOTTOM | VCENTER))
            dy = anchorY(dy, swap ? sw : sh, anchor);
    }
    Image cimg(hasAlpha, imgw, imgh, srcData->getData());
    g.drawRegion(&cimg, sx, sy, sw, sh, (uint8_t)transform, dx + jg->getX(), dy + jg->getY());
}

jvoid NativeMidpGraphics_DrawRGB(FNIEnv *env, jobject obj, jintArray rgb, jint offset, jint scanlength, jint x, jint y, jint width, jint height, jbool processAlpha) {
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
    JMidpGfx jg = (JMidpGfx)obj;
    MidpGfxInitHelper g(jg, buff);
    uint32_t *pixels = &((uint32_t *)rgb->getData())[offset];
    g.drawRgb(pixels, scanlength, x + jg->getX(), y + jg->getY(), width, height, processAlpha);
}
