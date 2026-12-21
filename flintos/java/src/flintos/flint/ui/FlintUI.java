package flint.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.FileInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import flint.media.Display;
import flint.drawing.Font;
import flint.drawing.Image;
import flint.drawing.Graphics;
import flint.system.FlintOS;
import flint.system.EventTypes;
import flint.system.NativeEvent;
import flint.system.NativeEventReceiver;

public abstract class FlintUI extends View {
    private static final String RES_PREFIX = "flint-app://";
    private static final int LONG_PRESS_TIMEOUT = 500;
    private static final int KEYBOARD_ANIMATION_DURATION = 150;
    private static volatile ZipFile zip;

    private static Thread mThread = Thread.currentThread();
    private static FlintUI currentUI;

    private static boolean doubleBuffer = true;
    private static Display disp, disp1, disp2;

    private static boolean invLayout;
    private static int invX, invY, invW, invH;

    private static KeyEvent keyEvent = new KeyEvent();
    private static MotionEvent motionEvent = new MotionEvent();

    private static int frameCallbackCount = 0;
    private static FrameCallback[] frameCbs;
    private static FrameCallback[] frameCbs1;
    private static FrameCallback[] frameCbs2;
    private static TaskQueue taskQueue = new TaskQueue();

    private static int pressStartTime;

    private FlintUI previous;

    private int contentY;
    private View content;

    private View actView;
    View focusView;

    private OnCloseListener onCloseListener;

    private int keyboardY;
    private int keyboardShowStartTime;
    private VirtualKeyboard keyboard;

    protected FlintUI() {
        this(Display.getPrimaryWidth(), Display.getPrimaryHeight());
    }

    protected FlintUI(int w, int h) {
        width = w;
        height = h;
        background = Theme.getProperty("backgroundColor");
        topView = this;
    }

    private static void checkThread() {
        if (mThread != Thread.currentThread())
            throw new CalledFromWrongThreadException("Only the original thread that created a view hierarchy can touch its views");
    }

    @Override
    protected final void invalidate(int x, int y, int w, int h, boolean layout) {
        checkThread();
        if (this != currentUI)
            return;

        int x2 = x + w;
        int y2 = y + h;
        if (x2 > width) x2 = width;
        if (y2 > height) y2 = height;
        if (x < 0) x = 0;
        if (y < 0) y = 0;

        if (x < x2 && y < y2) {
            if (invW <= 0 || invH <= 0) {
                invX = x;
                invY = y;
                invW = x2 - x;
                invH = y2 - y;
            }
            else {
                int right = invX + invW;
                int bottom = invY + invH;
                if (x < invX) invX = x;
                if (y < invY) invY = y;
                invW = (x2 > right ? x2 : right) - invX;
                invH = (y2 > bottom ? y2 : bottom) - invY;
            }
        }
        if (layout)
            invLayout = true;
    }

    @Override
    public final void invalidateLayout() {
        checkThread();
        if (this != currentUI)
            return;

        invX = 0;
        invY = 0;
        invW = width;
        invH = height;
        invLayout = true;
    }

    protected void onStart() {

    }

    protected void onResume() {

    }

    protected void onPause() {

    }

    @Override
    protected void onDraw(Graphics g) {
        if (content != null && content.isVisible(g))
            content.onDraw(g);
    }

    @Override
    protected View hitTest(int x, int y) {
        if (containsPoint(x, y) && visible) {
            if (content != null) {
                View v = content.hitTest(x, y);
                if (v != null)
                    return v;
            }
            else
                return this;
        }
        return null;
    }

    protected void processEvent(NativeEvent event) {
        int eventType = event.getType();
        switch (eventType) {
            case EventTypes.KEY_EVENT: {
                keyEvent.action = event.getData(0);
                keyEvent.keyCode = event.getData(1);
                keyEvent.isConsumed = false;
                View v = focusView;
                if (v != null && v.topView != this) {
                    setFocusView(null);
                    v = null;
                }
                if (v != null) {
                    do {
                        v.onKeyEvent(keyEvent);
                        if (keyEvent.isConsumed)
                            break;
                        v = v.parent;
                    } while (v != null);
                }
                else
                    onKeyEvent(keyEvent);
                return;
            }
            case EventTypes.TOUCH_EVENT: {
                int action = event.getData(0);
                int x = event.getData(1);
                int y = event.getData(2);
                if (action == MotionEvent.ACTION_DOWN) {
                    VirtualKeyboard kb = keyboard;
                    View v = (kb != null && kb.containsPoint(x, y)) ? kb : hitTest(x, y);
                    actView = v;
                    pressStartTime = (int)System.currentTimeMillis();
                }
                else if (action == MotionEvent.ACTION_UP) {
                    View v = actView;
                    if (v != null) {
                        if (v != keyboard && v.isPressing && v.containsPoint(x, y))
                            setFocusView(v.isFocusable() ? v : null);
                    }
                    else
                        setFocusView(null);
                }
                if (actView != null) {
                    motionEvent.action = action;
                    motionEvent.x = x;
                    motionEvent.y = y;
                    motionEvent.isConsumed = false;
                    motionEvent.clickConsumed = false;
                    View v = actView;
                    do {
                        v.dispatchTouchEvent(motionEvent);
                        if (motionEvent.isConsumed)
                            break;
                        v = v.parent;
                    } while (v != null);
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                    actView = null;
                return;
            }
            case EventTypes.MONITOR_EVENT: {
                draw();
                return;
            }
            case EventTypes.FOREGROUND_EVENT: {
                invX = 0;
                invY = 0;
                invW = width;
                invH = height;
                onResume();
                draw();
                return;
            }
            case EventTypes.BACKGROUND_EVENT: {
                if (actView != null) {
                    motionEvent.action = MotionEvent.ACTION_CANCEL;
                    motionEvent.isConsumed = false;
                    motionEvent.clickConsumed = false;
                    View v = actView;
                    do {
                        v.dispatchTouchEvent(motionEvent);
                        if (motionEvent.isConsumed)
                            break;
                        v = v.parent;
                    } while (v != null);
                    actView = null;
                }
                onPause();
                return;
            }
        }
    }

    @Override
    public void setSize(int width, int height) {
        throw new UnsupportedOperationException();
    }

    @Override
    protected void updateLocation(int x, int y) {
        View v = content;
        if (v != null) {
            int xoff = x + switch (v.hAlignment.value) {
                case 0 -> v.marginLeft;
                case 1 -> (actualWidth - v.actualWidth) / 2 + v.marginLeft - v.marginRight;
                default -> actualWidth - v.marginRight - v.actualWidth;
            };

            int yoff = y + switch (v.vAlignment.value) {
                case 0 -> v.marginTop;
                case 1 -> (actualHeight - v.actualHeight) / 2 + v.marginTop - v.marginBottom;
                default -> actualHeight - v.marginBottom - v.actualHeight;
            };

            content.updateLocation(xoff, yoff);
        }
    }

    @Override
    protected void updateActualWidth(int availableW) {
        actualWidth = availableW;
        View v = content;
        if (v != null)
            v.updateActualWidth(availableW - v.marginLeft - v.marginRight);
    }

    @Override
    protected void updateActualHeight(int availableH) {
        actualHeight = availableH;
        View v = content;
        if (v != null)
            v.updateActualHeight(availableH - v.marginTop - v.marginBottom);
    }

    public View getContent() {
        return content;
    }

    public void setContent(View v) {
        if (v != null) {
            if (v.parent != null)
                throw new IllegalStateException("The specified child already has a parent");
            v.parent = this;
            v.setCurrentUI(this);
        }
        if (content != null) {
            content.parent = null;
            content.setCurrentUI(null);
        }
        content = v;
        if (focusView != null && focusView.topView != this)
            setFocusView(null);
        invalidateLayout();
    }

    public View getFocusView() {
        return focusView;
    }

    final void setFocusView(View v) {
        View old = focusView;
        if (old == v) return;
        focusView = v;
        if (old != null)
            old.onFocusChanged(false);
        if (v != null)
            v.onFocusChanged(true);
    }

    public void show() {
        checkThread();
        if (disp1 == null)
            throw new IllegalStateException("The message loop has not been initialized. FlintUI.run must be called before FlintUI.show");
        if (this == currentUI || this.previous != null)
            return;
        this.previous = currentUI;
        FlintUI prev = currentUI;
        if (prev != null && prev.actView != null) {
            prev.actView.isPressing = false;
            prev.actView = null;
        }
        currentUI = this;
        invalidateLayout();
        this.onStart();
    }

    public void close() {
        checkThread();
        if (this != currentUI)
            return;
        OnCloseListener listener = onCloseListener;
        if (listener != null)
            listener.onClose(this);
        FlintUI prev = this.previous;
        currentUI = prev;
        this.previous = null;
        if (prev != null) {
            prev.invalidateLayout();
            prev.onResume();
        }
    }

    private void draw() {
        int cbCount = frameCallbackCount;
        if (cbCount > 0) {
            frameCallbackCount = 0;
            FrameCallback[] cb = frameCbs;
            frameCbs = (cb != frameCbs1) ? frameCbs1 : frameCbs2;
            int frameTimeMillis = (int)System.currentTimeMillis();
            for (int i = 0; i < cbCount; i++) {
                cb[i].doFrame(frameTimeMillis);
                cb[i] = null;
            }
        }
        if (currentUI != this)
            return;

        if (invLayout) {
            invLayout = false;
            updateActualWidth(width);
            updateActualHeight(height);
            updateLocation(0, contentY);
            VirtualKeyboard kb = keyboard;
            if (kb != null) {
                kb.updateActualWidth(width);
                kb.updateActualHeight(height);
                kb.updateLocation(0, keyboardY);
            }
        }
        int w = invW;
        int h = invH;
        if (w > 0 && h > 0) {
            VirtualKeyboard kb = keyboard;
            int x = invX;
            int y = invY;
            invW = 0;
            invH = 0;

            disp = (doubleBuffer && disp == disp1) ? disp2 : disp1;
            Graphics g = disp.createGraphics();
            g.setClip(x, y, w, h);
            g.clear(background, x, y, w, h);

            if (kb != null) {
                int now = (int)System.currentTimeMillis();
                int time = now - keyboardShowStartTime;
                if (time < KEYBOARD_ANIMATION_DURATION) {
                    keyboardY = height - kb.actualHeight * time / KEYBOARD_ANIMATION_DURATION;
                    View fv = this.focusView;
                    if (fv != null) {
                        int fvBottom = (fv.y - contentY) + fv.actualHeight + fv.marginBottom;
                        if (fv.marginBottom > 0) fvBottom += fv.marginBottom;
                        contentY = (fvBottom > keyboardY) ? (keyboardY - fvBottom) : 0;
                    }
                    else
                        contentY = 0;
                    invalidateLayout();
                }
                else {
                    keyboardY = height - kb.actualHeight;
                    keyboardShowStartTime = now - KEYBOARD_ANIMATION_DURATION;
                    if (keyboardY != kb.y) {
                        View fv = this.focusView;
                        if (fv != null) {
                            int fvBottom = (fv.y - contentY) + fv.actualHeight;
                            if (fv.marginBottom > 0) fvBottom += fv.marginBottom;
                            contentY = (fvBottom > keyboardY) ? (keyboardY - fvBottom) : 0;
                        }
                        else
                            contentY = 0;
                        invalidateLayout();
                    }
                }
                onDraw(g);
                kb.onDraw(g);
            }
            else
                onDraw(g);
            disp.present(x, y, w, h);
        }
    }

    public void showKeyboard() {
        if (keyboard == null && !FlintOS.hasHardwareKeyboard()) {
            keyboardY = height - 1;
            keyboardShowStartTime = (int)System.currentTimeMillis();
            keyboard = new VirtualKeyboard();
            keyboard.setCurrentUI(this);
            invalidateLayout();
        }
    }

    public void hideKeyboard() {
        if (keyboard != null) {
            keyboard.setCurrentUI(null);
            keyboard = null;
            contentY = 0;
            invalidateLayout();
        }
    }

    public final void runOnUiThread(Runnable task) {
        if (mThread == Thread.currentThread())
            task.run();
        else {
            taskQueue.post(task);
            NativeEventReceiver.notifyEvent();
        }
    }

    public void setOnCloseListener(OnCloseListener listener) {
        onCloseListener = listener;
    }

    public static int postFrameCallback(FrameCallback frameCallback) {
        checkThread();
        FrameCallback[] cb = frameCbs;
        int cbCount = frameCallbackCount;
        if (cb == null || cbCount == cb.length) {
            cb = new FrameCallback[cbCount + 8];
            if (cbCount > 0)
                System.arraycopy(frameCbs, 0, cb, 0, cbCount);
            if (frameCbs == frameCbs1)
                frameCbs1 = cb;
            else
                frameCbs2 = cb;
            frameCbs = cb;
        }
        cb[cbCount] = frameCallback;
        frameCallbackCount = cbCount + 1;
        return (int)System.currentTimeMillis();
    }

    public static void run(FlintUI ui) {
        if (ui == null)
            throw new NullPointerException("UI cannot be null");
        if (disp1 != null)
            throw new IllegalStateException("Starting a second message loop is an invalid operation. Use FlintUI.show instead.");
        NativeEvent event = new NativeEvent();
        initGraphics();
        ui.show();
        while (true) {
            try {
                ui = currentUI;
                if (ui == null)
                    return;
                if (NativeEventReceiver.waitEvent(event)) {
                    ui.processEvent(event);
                    ui = currentUI;
                    if (ui == null)
                        return;
                }
                View v = ui.actView;
                if (v != null && v.isPressing) {
                    if (((int)System.currentTimeMillis() - pressStartTime) >= LONG_PRESS_TIMEOUT)
                        v.onLongClickEvent();
                }
                taskQueue.runAll();
            }
            catch (InterruptedException e) {

            }
        }
    }

    private static void initGraphics() {
        int w = Display.getPrimaryWidth();
        int h = Display.getPrimaryHeight();
        disp1 = new Display(w, h);
        if (doubleBuffer)
            disp2 = new Display(w, h);
    }

    public static void doubleBuffer(boolean enabled) {
        if (disp1 != null)
            throw new IllegalStateException("Changes can only be made before it is shown");
        doubleBuffer = enabled;
    }

    public static Image loadImage(String name) {
        return loadImage(name, false);
    }

    private static InputStream getResource(String name) throws IOException {
        if (zip == null) {
            synchronized (RES_PREFIX) {
                if (zip == null)
                    zip = new ZipFile(System.getProperty("flint.application"));
            }
        }
        ZipEntry entry = zip.getEntry(name);
        if (entry == null)
            return null;
        return zip.getInputStream(entry);
    }

    public static Image loadImage(String name, boolean mutable) {
        try {
            if (name.startsWith(RES_PREFIX)) {
                try (InputStream in = getResource(name.substring(RES_PREFIX.length()))) {
                    if (in == null)
                        return null;
                    Image img = Image.create(in, mutable);
                    return img;
                }
            }
            return Image.create(name);
        }
        catch (IOException ex) {
            return null;
        }
    }

    public static Font loadFont(String name) {
        try {
            if (name.startsWith(RES_PREFIX)) {
                try (InputStream in = getResource(name.substring(RES_PREFIX.length()))) {
                    if (in == null)
                        throw new UncheckedIOException(new IOException("Font not found"));
                    Font font = new Font(in);
                    return font;
                }
            }
            return new Font(name);
        }
        catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static class TaskQueue {
        Object queueLock;

        Task head;
        Task last;

        public TaskQueue() {
            queueLock = new Object();
        }

        public void post(Runnable task) {
            Task t = new Task(task);
            synchronized(queueLock) {
                if (last != null)
                    last.next = t;
                else
                    head = t;
                last = t;
            }
        }

        public void runAll() {
            Task task;
            if (head == null)
                return;
            synchronized(queueLock) {
                task = head;
                head = null;
                last = null;
            }

            while (task != null) {
                task.run();
                task = task.next;
            }
        }

        private class Task {
            Runnable task;
            Task next;

            public Task(Runnable task) {
                if (task == null)
                    throw new NullPointerException();
                this.task = task;
            }

            public void run() {
                task.run();
            }
        }
    }
}
