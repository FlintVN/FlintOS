package flint.media;

import flint.drawing.Graphics;

public class Display {
    private int width;
    private int height;
    private byte[] buffer;
    private Graphics g;

    static {
        Graphics.configure(getBytesPerPixel());
    }

    public Display(int width, int height) {
        if (width < 0 || height < 0)
            throw new IllegalArgumentException("width and height must be non-negative: width=" + width + ", height=" + height);
        this.width = width;
        this.height = height;
        this.buffer = new byte[width * height * getBytesPerPixel()];
    }

    public static native int getPrimaryWidth();

    public static native int getPrimaryHeight();

    public static native int getBytesPerPixel();

    public static native boolean isForeground();

    public static native int getBrightness();

    public static native void setBrightness(int value);

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public byte[] getBuffer() {
        return buffer;
    }

    public native void present();

    public native void present(int x, int y, int w, int h);

    public Graphics createGraphics() {
        if (g == null)
            g = Graphics.create(width, height, buffer);
        return g;
    }
}
