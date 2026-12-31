package javax.microedition.lcdui;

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

    private int x;
    private int y;
    private final int width;
    private final int height;
    private int clipX;
    private int clipY;
    private int clipWidth;
    private int clipHeight;
    private final flint.drawing.Image target;

    private int color = 0xFF000000;
    private Font font = Font.getDefaultFont();
    private int stroke = SOLID;

    Graphics(int width, int height) {
        this.width = width;
        this.height = height;
        this.clipWidth = width;
        this.clipHeight = height;
        this.target = null;
    }

    Graphics(flint.drawing.Image target) {
        if (!target.isMutable())
            throw new IllegalStateException("immutable image");
        this.width = target.getWidth();
        this.height = target.getHeight();
        this.clipWidth = this.width;
        this.clipHeight = this.height;
        this.target = target;
    }

    void reset() {
        x = 0;
        y = 0;
        clipX = 0;
        clipY = 0;
        clipWidth = width;
        clipHeight = height;
        color = 0xFF000000;
        font = Font.getDefaultFont();
        stroke = SOLID;
    }

    public void setColor(int rgb) {
        color = 0xFF000000 | rgb;
    }

    public void setColor(int r, int g, int b) {
        if (((r | g | b) & ~0xFF) != 0)
            throw new IllegalArgumentException();
        color = 0xFF000000 | (r << 16) | (g << 8) | b;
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
        this.x += x;
        this.y += y;
    }

    public int getTranslateX() {
        return x;
    }

    public int getTranslateY() {
        return y;
    }

    public native void setClip(int x, int y, int w, int h);

    public native void clipRect(int x, int y, int w, int h);

    public int getClipX() {
        return clipX - x;
    }

    public int getClipY() {
        return clipY - y;
    }

    public int getClipWidth() {
        return clipWidth;
    }

    public int getClipHeight() {
        return clipHeight;
    }

    public native void fillRect(int x, int y, int w, int h);

    public native void drawRect(int x, int y, int w, int h);

    public native void drawLine(int x1, int y1, int x2, int y2);

    public native void fillRoundRect(int x, int y, int w, int h, int aw, int ah);

    public native void drawRoundRect(int x, int y, int w, int h, int aw, int ah);

    public native void fillArc(int x, int y, int w, int h, int sa, int aa);

    public native void drawArc(int x, int y, int w, int h, int sa, int aa);

    public native void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3);

    public native void drawString(String s, int x, int y, int anchor);

    public native void drawSubstring(String s, int off, int len, int x, int y, int anchor);

    public native void drawChar(char c, int x, int y, int anchor);

    public native void drawChars(char[] data, int off, int len, int x, int y, int anchor);

    public native void drawImage(Image img, int x, int y, int anchor);

    public native void drawRegion(Image src, int sx, int sy, int sw, int sh, int transform, int dx, int dy, int anchor);

    public native void drawRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height, boolean processAlpha);
}
