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

    private final byte[] data;
    private final int width;
    private final int height;
    private int tx;
    private int ty;
    private int clipX;
    private int clipY;
    private int clipW;
    private int clipH;
    private int color;

    private Font font = Font.getDefaultFont();
    private int stroke = SOLID;

    Graphics(int width, int height, byte[] data) {
        this.data = data;
        this.width = width;
        this.height = height;
        this.clipW = width;
        this.clipH = height;
    }

    static Graphics create(flint.drawing.Image img) {
        return new Graphics(img.getWidth(), img.getHeight(), getImageData(img));
    }

    private static native byte[] getImageData(flint.drawing.Image img);

    void reset() {
        tx = 0;
        ty = 0;
        clipX = 0;
        clipY = 0;
        clipW = width;
        clipH = height;
        color = 0;
        font = Font.getDefaultFont();
        stroke = SOLID;
    }

    public void setColor(int rgb) {
        color = rgb & 0xFFFFFF;
    }

    public void setColor(int r, int g, int b) {
        if (((r | g | b) & ~0xFF) != 0)
            throw new IllegalArgumentException();
        color = (r << 16) | (g << 8) | b;
    }

    public int getColor() {
        return color;
    }

    public int getRedComponent() {
        return (color >> 16) & 0xFF;
    }

    public int getGreenComponent() {
        return (color >> 8) & 0xFF;
    }

    public int getBlueComponent() {
        return color & 0xFF;
    }

    public int getGrayScale() {
        return (((color >> 16) & 0xFF) + ((color >> 8) & 0xFF) + (color & 0xFF)) / 3;
    }

    public void setGrayScale(int v) {
        setColor(v, v, v);
    }

    public void setStrokeStyle(int s) {
        if (s != SOLID && s != DOTTED)
            throw new IllegalArgumentException();
        stroke = s;
    }

    public int getStrokeStyle() {
        return stroke;
    }

    public void setFont(Font f) {
        font = (f != null) ? f : Font.getDefaultFont();
    }

    public Font getFont() {
        return font;
    }

    public void translate(int x, int y) {
        tx += x;
        ty += y;
    }

    public int getTranslateX() {
        return tx;
    }

    public int getTranslateY() {
        return ty;
    }

    public void setClip(int x, int y, int w, int h) {
        x += tx;
        y += ty;
        int x2 = Math.min(x + w, width);
        int y2 = Math.min(y + h, height);
        clipX = Math.max(x, 0);
        clipY = Math.max(y, 0);
        clipW = Math.max(x2 - clipX, 0);
        clipH = Math.max(y2 - clipY, 0);
    }

    public void clipRect(int x, int y, int w, int h) {
        x += tx;
        y += ty;
        int x2 = Math.min(x + w, clipX + clipW);
        int y2 = Math.min(y + h, clipY + clipH);
        clipX = Math.max(x, clipX);
        clipY = Math.max(y, clipY);
        clipW = Math.max(x2 - clipX, 0);
        clipH = Math.max(y2 - clipY, 0);
    }

    public int getClipX() {
        return clipX - tx;
    }

    public int getClipY() {
        return clipY - ty;
    }

    public int getClipWidth() {
        return clipW;
    }

    public int getClipHeight() {
        return clipH;
    }

    public native void fillRect(int x, int y, int w, int h);

    public native void drawRect(int x, int y, int w, int h);

    public native void drawLine(int x1, int y1, int x2, int y2);

    public native void fillRoundRect(int x, int y, int w, int h, int aw, int ah);

    public native void drawRoundRect(int x, int y, int w, int h, int aw, int ah);

    public native void fillArc(int x, int y, int w, int h, int sa, int aa);

    public native void drawArc(int x, int y, int w, int h, int sa, int aa);

    public native void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3);

    public void drawString(String s, int x, int y, int anchor) {
        /* glyphs deferred (Font has metrics only) */
    }

    public void drawSubstring(String s, int off, int len, int x, int y, int anchor) {

    }

    public void drawChar(char c, int x, int y, int anchor) {

    }

    public void drawChars(char[] data, int off, int len, int x, int y, int anchor) {

    }

    public native void drawImage(Image img, int x, int y, int anchor);

    public native void drawRegion(Image src, int sx, int sy, int sw, int sh, int transform, int dx, int dy, int anchor);

    public native void drawRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height, boolean processAlpha);
}
