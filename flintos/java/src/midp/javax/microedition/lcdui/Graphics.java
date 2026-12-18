package javax.microedition.lcdui;

import flint.drawing.Color;
import flint.drawing.ClipMode;

public class Graphics {
    public static final int HCENTER = 1;
    public static final int VCENTER = 2;
    public static final int LEFT = 4;
    public static final int RIGHT = 8;
    public static final int TOP = 16;
    public static final int BOTTOM = 32;
    public static final int BASELINE = 64;

    public static final int SOLID = 0;
    public static final int DOTTED = 1;

    private final flint.drawing.Graphics fg;

    private int color = 0xFF000000;
    private Font font = Font.getDefaultFont();
    private int stroke = SOLID;

    Graphics(flint.drawing.Graphics fg) {
        this.fg = fg;
    }

    void reset() {
        fg.setTransform(0, 0);
        fg.resetClip();
        setColor(0);
        font = Font.getDefaultFont();
    }

    public void setColor(int rgb) {
        color = 0xFF000000 | rgb;
    }

    public void setColor(int r, int g, int b) {
        if (((r | g | b) & ~0xFF) != 0)
            throw new IllegalArgumentException();
        color = Color.fromRgb(r, g, b);
    }

    public int getColor() {
        return color & 0xFFFFFF;
    }

    public int getRedComponent() {
        return (color >>> 16) & 0xFF;
    }

    public int getGreenComponent() {
        return (color >>> 8) & 0xFF;
    }

    public int getBlueComponent() {
        return color & 0xFF;
    }

    public int getGrayScale() {
        return (getRedComponent() + getGreenComponent() + getBlueComponent()) / 3;
    }

    public void setGrayScale(int v) {
        setColor(v, v, v);
    }

    public void setStrokeStyle(int s) {
        stroke = s;
    }

    public int getStrokeStyle() {
        return stroke;
    }

    public void setFont(Font f) {
        if (f != null)
            font = f;
    }

    public Font getFont() {
        return font;
    }

    public void translate(int x, int y) {
        fg.translate(x, y);
    }

    public int getTranslateX() {
        return fg.getX();
    }

    public int getTranslateY() {
        return fg.getY();
    }

    public void setClip(int x, int y, int w, int h) {
        fg.setClip(x + fg.getX(), y + fg.getY(), w, h);
    }

    public void clipRect(int x, int y, int w, int h) {
        fg.setClip(x, y, w, h, ClipMode.INTERSECT);
    }

    public int getClipX() {
        return fg.getClipX() - fg.getX();
    }

    public int getClipY() {
        return fg.getClipY() - fg.getY();
    }

    public int getClipWidth() {
        return fg.getClipWidth();
    }

    public int getClipHeight() {
        return fg.getClipHeight();
    }

    public void fillRect(int x, int y, int w, int h) {
        fg.fillRect(color, x, y, w, h);
    }

    public void drawRect(int x, int y, int w, int h) {
        fg.drawRect(color, x, y, w, h);
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        fg.drawLine(color, x1, y1, x2, y2);
    }

    public void fillRoundRect(int x, int y, int w, int h, int aw, int ah) {
        aw >>= 1;
        fg.fillRoundRect(color, x, y, w, h, aw, aw, aw, aw);
    }

    public void drawRoundRect(int x, int y, int w, int h, int aw, int ah) {
        aw >>= 1;
        fg.drawRoundRect(color, x, y, w, h, aw, aw, aw, aw);
    }

    public void fillArc(int x, int y, int w, int h, int sa, int aa) {
        fg.fillEllipse(color, x, y, w, h);
    }

    public void drawArc(int x, int y, int w, int h, int sa, int aa) {
        fg.drawEllipse(color, x, y, w, h);
    }


    public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
        // TODO
        fg.drawLine(color, x1, y1, x2, y2);
        fg.drawLine(color, x2, y2, x3, y3);
        fg.drawLine(color, x3, y3, x1, y1);
    }

    public void drawString(String s, int x, int y, int anchor) {
        /* glyphs deferred (Font has metrics only) */
    }

    public void drawSubstring(String s, int off, int len, int x, int y, int anchor) {

    }

    public void drawChar(char c, int x, int y, int anchor) {

    }

    public void drawChars(char[] data, int off, int len, int x, int y, int anchor) {

    }

    public void drawImage(Image img, int x, int y, int anchor) {
        if (img == null)
            return;
        if ((anchor & (RIGHT | HCENTER)) != 0)
            x = anchorX(x, img.getWidth(), anchor);
        if ((anchor & (BOTTOM | VCENTER)) != 0)
            y = anchorY(y, img.getHeight(), anchor);
        fg.drawImage(img.img, x, y);
    }

    public void drawRegion(Image src, int sx, int sy, int sw, int sh, int transform, int dx, int dy, int anchor) {
        if (src == null)
            throw new NullPointerException();
        if ((anchor & (RIGHT | HCENTER | BOTTOM | VCENTER)) != 0) {
            boolean swap = (transform & 4) != 0;
            if ((anchor & (RIGHT | HCENTER)) != 0)
                dx = anchorX(dx, swap ? sh : sw, anchor);
            if ((anchor & (BOTTOM | VCENTER)) != 0)
                dy = anchorY(dy, swap ? sw : sh, anchor);
        }
        fg.drawRegion(src.img, sx, sy, sw, sh, transform, dx, dy);
    }

    public void drawRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height, boolean processAlpha) {
        fg.drawRgb(rgbData, offset, scanlength, x, y, width, height, processAlpha);
    }

    private int anchorX(int x, int w, int anchor) {
        if ((anchor & RIGHT) != 0)
            return x - w;
        if ((anchor & HCENTER) != 0)
            return x - w / 2;
        return x;
    }

    private int anchorY(int y, int h, int anchor) {
        if ((anchor & BOTTOM) != 0)
            return y - h;
        if ((anchor & VCENTER) != 0)
            return y - h / 2;
        return y;
    }
}
