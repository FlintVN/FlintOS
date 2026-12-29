package flint.media;

import flint.drawing.Graphics;
import flint.internal.drawing.DisplayGraphics;

public class Display {
    private static volatile Graphics g;

    public static native int getWidth();

    public static native int getHeight();

    public static native boolean isForeground();

    public static native int getBrightness();

    public static native void setBrightness(int value);

    public static native void present();

    public static native void present(int x, int y, int w, int h);

    public static Graphics createGraphics() {
        if (g != null)
            return g;
        return createGraphics0();
    }

    private static synchronized Graphics createGraphics0() {
        if (g == null)
            g = DisplayGraphics.getGraphicsFactory().createGraphic(getWidth(), getHeight());
        return g;
    }

    private Display() {

    }
}
