package javax.microedition.lcdui;

import javax.microedition.midlet.MIDlet;
import flint.midp.events.EventQueue;
import flint.midp.lcdui.RepaintEventProducer;
import flint.midp.lcdui.DisplayEventListener;

public class Display {
    private static final int KEY_PRESSED = 1;
    private static final int KEY_RELEASED = 2;
    private static final int TOUCH_DOWN = 0;
    private static final int TOUCH_UP = 1;
    private static final int TOUCH_MOVE = 2;

    static final Object LCDUILock = new Object();
    private static RepaintEventProducer repaintEventProducer;
    private static DisplayEventListener displayEventListener;
    private static Display instance;
    private static int WIDTH;
    private static int HEIGHT;
    private static flint.media.Display disp, disp1, disp2;
    private static Graphics g, g1, g2;
    private Displayable current;

    static {
        WIDTH = flint.media.Display.getPrimaryWidth();
        HEIGHT = flint.media.Display.getPrimaryHeight();
        instance = new Display();
        disp1 = new flint.media.Display(WIDTH, HEIGHT);
        disp2 = new flint.media.Display(WIDTH, HEIGHT);
        g1 = new Graphics(disp1.createGraphics());
        g2 = new Graphics(disp2.createGraphics());
        disp = disp1;
        g = g1;
        repaintEventProducer = new RepaintEventProducer(EventQueue.getEventQueue());
        displayEventListener = new DisplayEventListener(EventQueue.getEventQueue(), instance);
    }

    private Display() {

    }

    public static Display getDisplay(MIDlet m) {
        return instance;
    }

    public void setCurrent(Displayable d) {
        current = d;
        if (d instanceof Canvas canvas) {
            canvas.showNotify();
            repaintEventProducer.scheduleRepaint(instance, 0, 0, WIDTH, HEIGHT, canvas);
        }
    }

    public void setCurrent(Alert alert, Displayable next) {
        /* No alert UI yet — go straight to the next displayable. */
        setCurrent(next);
    }

    public Displayable getCurrent() {
        return current;
    }

    public boolean isColor() {
        return true;
    }

    public int numColors() {
        return flint.media.Display.getBytesPerPixel() >= 3 ? 16777216 : 65536;
    }

    public int numAlphaLevels() {
        return flint.media.Display.getBytesPerPixel() >= 3 ? 256 : 1;
    }

    public void callSerially(Runnable r) {
        if (r != null)
            r.run();
    }

    public boolean flashBacklight(int ms) {
        return false;
    }

    public boolean vibrate(int ms) {
        return false;
    }

    public static Graphics gameGraphics() {
        return g;
    }

    public static void flush() {
        disp.present();
        swapDisplay();
    }

    public static void flush(int x, int y, int width, int height) {
        disp.present(x, y, width, height);
        swapDisplay();
    }

    int getDisplayWidth() {
        return WIDTH;
    }

    int getDisplayHeight() {
        return HEIGHT;
    }

    static int getPrimaryDisplayWidth() {
        return WIDTH;
    }

    static int getPrimaryDisplayHeight() {
        return HEIGHT;
    }

    static Displayable currentShown() {
        return instance.current;
    }

    static void scheduleRepaint(int x1, int y1, int x2, int y2, Canvas target) {
        repaintEventProducer.scheduleRepaint(instance, x1, y1, x2, y2, target);
    }

    static void serviceRepaints() {
        repaintEventProducer.serviceRepaints();
    }

    public void handleRepaintEvent(int x1, int y1, int x2, int y2, Canvas target) {
        if (target == null)
            return;
        Graphics g = disp == disp1 ? g1 : g2;
        g.reset();
        target.paint(g);
        disp.present(x1, y1, x2 - x1, y2 - y1);
        swapDisplay();
    }

    private static void swapDisplay() {
        if (disp != disp1) {
            disp = disp1;
            g = g1;
        }
        else {
            disp = disp2;
            g = g2;
        }
    }

    public void handleKeyEvent(int keyType, int keyCode) {
        Displayable d = currentShown();
        if (d instanceof Canvas canvas) {
            if (keyType == KEY_PRESSED)
                canvas.keyPressed(keyCode);
            else
                canvas.keyReleased(keyCode);
        }
    }

    public void handlePointerEvent(int pointerType, int x, int y) {
        Displayable d = currentShown();
        if (d instanceof Canvas canvas) {
            if (pointerType == TOUCH_DOWN)
                canvas.pointerPressed(x, y);
            else if (pointerType == TOUCH_UP)
                canvas.pointerReleased(x, y);
            else
                canvas.pointerDragged(x, y);
        }
    }

    public void handleDisplayForegroundNotifyEvent() {
        Displayable d = currentShown();
        if (d instanceof Canvas canvas) {
            canvas.showNotify();
            repaintEventProducer.scheduleRepaint(this, 0, 0, WIDTH, HEIGHT, canvas);
        }
    }

    public void handleDisplayBackgroundNotifyEvent() {
        Displayable d = currentShown();
        if (d instanceof Canvas canvas)
            canvas.hideNotify();
    }
}
