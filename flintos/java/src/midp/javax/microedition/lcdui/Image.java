package javax.microedition.lcdui;

import java.io.IOException;
import flint.internal.drawing.DisplayGraphics;

public class Image {
    final flint.drawing.Image img;
    private final boolean mutable;

    private Image(flint.drawing.Image img, boolean mutable) {
        this.img = img;
        this.mutable = mutable;
    }

    public static Image createImage(int w, int h) {
        return new Image(DisplayGraphics.getGraphicsFactory().createImage(w, h), true);
    }

    public static Image createImage(Image src) {
        if (src == null)
            throw new NullPointerException("Image src cannot be null");
        return new Image(
            DisplayGraphics.getGraphicsFactory().createImage(
                src.img, 0, 0, src.img.getWidth(), src.img.getHeight(), flint.drawing.Image.TRANS_NONE
            ),
            false
        );
    }

    public static Image createImage(Image src, int x, int y, int w, int h, int transform) {
        if (src == null)
            throw new NullPointerException("Image src cannot be null");
        return new Image(DisplayGraphics.getGraphicsFactory().createImage(src.img, x, y, w, h, transform), false);
    }

    public static Image createRGBImage(int[] rgb, int w, int h, boolean processAlpha) {
        return new Image(DisplayGraphics.getGraphicsFactory().createImage(rgb, w, h, processAlpha), false);
    }

    public static Image createImage(byte[] imageData, int off, int len) {
        return new Image(DisplayGraphics.getGraphicsFactory().createImage(imageData, off, len), false);
    }

    public static Image createImage(java.io.InputStream stream) throws IOException {
        byte[] bytes = stream.readAllBytes();
        return createImage(bytes, 0, bytes.length);
    }

    public static Image createImage(String name) throws IOException {
        try(java.io.InputStream is = flint.midp.midlet.MIDletSuite.getResourceAsStream(name)) {
            if (is == null)
                throw new IOException("resource not found: " + name);
            return createImage(is);
        }
    }

    public Graphics getGraphics() {
        if (!mutable)
            throw new IllegalStateException("immutable image");
        return new Graphics(img);
    }

    public int getWidth() {
        return img.getWidth();
    }

    public int getHeight() {
        return img.getHeight();
    }

    public boolean isMutable() {
        return mutable;
    }

    public void getRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height) {
        img.getRgb(rgbData, offset, scanlength, x, y, width, height);
    }
}
