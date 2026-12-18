package flint.ui;

import flint.drawing.Size;
import flint.drawing.Image;
import flint.drawing.Graphics;
import flint.media.Display;

public abstract class View {
    public static final int MATCH_PARENT = -1;
    public static final int WRAP_CONTENT = -2;

    /*
     * Maximum finger travel (px) that still counts as a tap: 1/20 of the
     * short screen side, at least 10 px.  That is 10 px (~1.8 mm) on a
     * 240x320 2.8" panel and 24 px (~2.3 mm) on the 800x480 K230 panel.
     */
    static final int TOUCH_SLOP = Math.max(10, Math.min(Display.getPrimaryWidth(), Display.getPrimaryHeight()) / 20);

    FlintUI topView;
    View parent;

    protected boolean visible = true;

    protected int width;
    protected int height;

    protected int x;
    protected int y;

    protected int actualWidth;
    protected int actualHeight;

    protected int marginLeft;
    protected int marginTop;
    protected int marginRight;
    protected int marginBottom;

    protected int background;

    protected HorizontalAlignment hAlignment = HorizontalAlignment.LEFT;
    protected VerticalAlignment vAlignment = VerticalAlignment.TOP;

    private OnTouchListener onTouchListener;
    private OnClickListener onClickListener;
    private OnLongClickListener onLongClickListener;

    protected boolean isPressing;
    protected int startX, startY;

    private boolean touchActive;
    private int lastX, lastY;

    public View() {

    }

    public void invalidateVisual() {
        invalidate(x, y, actualWidth, actualHeight, false);
    }

    public void invalidateLayout() {
        View p = topView;
        if (p != null)
            p.invalidateLayout();
    }

    protected void invalidate(int x, int y, int w, int h, boolean layoutImpact) {
        View p = topView;
        if (p != null)
            p.invalidate(x, y, w, h, layoutImpact);
    }

    protected abstract void onDraw(Graphics g);

    protected boolean containsPoint(int x, int y) {
        return this.x <= x && x < (this.x + actualWidth) && this.y <= y && y < (this.y + actualHeight);
    }

    protected boolean containsPoint(int x, int y, int slop) {
        return (this.x - slop) <= x && x < (this.x + actualWidth + slop) &&
               (this.y - slop) <= y && y < (this.y + actualHeight + slop);
    }

    /*
     * True once the pointer has moved more than TOUCH_SLOP from the DOWN point
     * on any enabled axis (bit 1 = horizontal, bit 2 = vertical).
     */
    protected final boolean hasExceededTouchSlop(int x, int y, int axes) {
        if ((axes & 1) != 0 && Math.abs(x - startX) > TOUCH_SLOP)
            return true;
        if ((axes & 2) != 0 && Math.abs(y - startY) > TOUCH_SLOP)
            return true;
        return false;
    }

    /*
     * A click is only valid when the gesture never became a drag and the
     * release point is still within touch slop of the view. The DOWN target is
     * captured by FlintUI, so this can only ever click the original view.
     */
    protected final boolean isTapUp(MotionEvent event) {
        return isPressing && containsPoint(event.x, event.y, TOUCH_SLOP);
    }

    /*
     * Cancel an in-flight gesture: reset the press state and tell onTouchEvent
     * (and any listener) that it lost the gesture, so no click fires later.
     */
    protected void cancelTouchGesture() {
        if (!touchActive)
            return;
        int x = lastX;
        int y = lastY;
        dispatchTouchEvent(new MotionEvent(MotionEvent.ACTION_CANCEL, x, y));
        /*
         * Some precompiled app views (Files ItemView/ImageButton, Launcher
         * AppItem) reset their pressed visual only in onTouchEvent(UP) and
         * ignore ACTION_CANCEL. Deliver a synthetic UP to onTouchEvent only:
         * it cannot click because isPressing was cleared by the CANCEL above,
         * and it bypasses OnTouchListener and the base click dispatch.
         */
        onTouchEvent(new MotionEvent(MotionEvent.ACTION_UP, x, y));
    }

    /*
     * A view is attached when its parent chain reaches the owning FlintUI.
     * Detached subtrees must not receive later MOVE/UP events.
     */
    final boolean isAttached() {
        View v = this;
        while (v.parent != null)
            v = v.parent;
        return v instanceof FlintUI;
    }

    protected boolean hasLongClickListener() {
        return onLongClickListener != null;
    }

    protected View hitTest(int x, int y) {
        return (containsPoint(x, y) && visible) ? this : null;
    }

    protected boolean manipulationMode() {
        return false;
    }

    protected boolean isFocusable() {
        return false;
    }

    protected void onKeyEvent(KeyEvent event) {

    }

    protected void onTouchEvent(MotionEvent event) {

    }

    protected void onFocusChanged(boolean focused) {

    }

    public final boolean isFocused() {
        FlintUI ui = topView;
        return (ui != null && ui.focusView == this);
    }

    public final boolean requestFocus() {
        if (!isFocusable()) return false;
        FlintUI ui = topView;
        if (ui == null) return false;
        ui.setFocusView(this);
        return true;
    }

    public final void clearFocus() {
        if (!isFocused())
            return;
        FlintUI ui = topView;
        if (ui != null)
            ui.setFocusView(null);
    }

    protected void onLongClickEvent() {
        isPressing = false;
        OnLongClickListener listener = onLongClickListener;
        if (listener != null)
            listener.onLongClick(this);
    }

    protected final void dispatchTouchEvent(MotionEvent event) {
        OnTouchListener touchListener = onTouchListener;
        if (touchListener != null && touchListener.onTouch(this, event)) {
            if (event.action == MotionEvent.ACTION_DOWN) {
                touchActive = true;
                lastX = event.x;
                lastY = event.y;
            }
            else if (event.action == MotionEvent.ACTION_MOVE) {
                lastX = event.x;
                lastY = event.y;
            }
            else if (event.action == MotionEvent.ACTION_UP || event.action == MotionEvent.ACTION_CANCEL)
                touchActive = false;
            return;
        }

        switch (event.action) {
            case MotionEvent.ACTION_DOWN: {
                touchActive = true;
                isPressing = true;
                startX = lastX = event.x;
                startY = lastY = event.y;
                onTouchEvent(event);
                return;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!touchActive)
                    return;
                lastX = event.x;
                lastY = event.y;
                if (isPressing && hasExceededTouchSlop(event.x, event.y, 3)) {
                    isPressing = false;
                    if (!manipulationMode()) {
                        cancelTouchGesture();
                        return;
                    }
                }
                onTouchEvent(event);
                return;
            }
            case MotionEvent.ACTION_UP: {
                if (!touchActive)
                    return;
                boolean tap = isTapUp(event);
                lastX = event.x;
                lastY = event.y;
                onTouchEvent(event);
                isPressing = false;
                touchActive = false;
                OnClickListener clickListener = onClickListener;
                if (tap && clickListener != null)
                    clickListener.onClick(this);
                return;
            }
            case MotionEvent.ACTION_CANCEL: {
                isPressing = false;
                touchActive = false;
                onTouchEvent(event);
                return;
            }
        }
    }

    public int getWidth() {
        return width;
    }

    public void setWidth(int width) {
        if (this.width != width) {
            this.width = width;
            invalidateLayout();
        }
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        if (this.height != height) {
            this.height = height;
            invalidateLayout();
        }
    }

    public Size getSize() {
        return new Size(width, height);
    }

    public void setSize(int width, int height) {
        if (this.width != width || this.height != height)
            invalidateLayout();
        this.width = width;
        this.height = height;
    }

    protected void updateLocation(int x, int y) {
        this.x = x;
        this.y = y;
    }

    public int getActualWidth() {
        return actualWidth;
    }

    public int getActualHeight() {
        return actualHeight;
    }

    public Size getActualSize() {
        return new Size(actualWidth, actualHeight);
    }

    protected void updateActualWidth(int availableW) {
        actualWidth = switch (width) {
            case View.MATCH_PARENT -> availableW >= 0 ? availableW : 0;
            case View.WRAP_CONTENT -> 0;
            default -> width;
        };
    }

    protected void updateActualHeight(int availableH) {
        actualHeight = switch (height) {
            case View.MATCH_PARENT -> availableH >= 0 ? availableH : 0;
            case View.WRAP_CONTENT -> 0;
            default -> height;
        };
    }

    public FlintUI getCurrentUI() {
        return topView;
    }

    void setCurrentUI(FlintUI ui) {
        topView = ui;
    }

    public View getParent() {
        return parent;
    }

    protected boolean isVisible(Graphics g) {
        if (visible == false) return false;
        return g.isVisible(x, y, actualWidth, actualHeight);
    }

    public boolean getVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        if (this.visible != visible) {
            this.visible = visible;
            invalidateVisual();
        }
    }

    public Margin getMargin() {
        return new Margin(marginLeft, marginTop, marginRight, marginBottom);
    }

    public void setMargin(int margin) {
        setMargin(margin, margin, margin, margin);
    }

    public void setMargin(Margin margin) {
        setMargin(margin.left, margin.top, margin.right, margin.bottom);
    }

    public void setMargin(int left, int top, int right, int bottom) {
        marginLeft = left;
        marginTop = top;
        marginRight = right;
        marginBottom = bottom;
        invalidateLayout();
    }

    public int getBackground() {
        return background;
    }

    public void setBackground(int bg) {
        if (background != bg) {
            background = bg;
            invalidateVisual();
        }
    }

    public HorizontalAlignment getHorizontalAlignment() {
        return hAlignment;
    }

    public void setHorizontalAlignment(HorizontalAlignment alignment) {
        if (alignment == null)
            throw new NullPointerException("alignment cannot be null");
        hAlignment = alignment;
        invalidateLayout();
    }

    public VerticalAlignment getVerticalAlignment() {
        return vAlignment;
    }

    public void setVerticalAlignment(VerticalAlignment alignment) {
        if (alignment == null)
            throw new NullPointerException("alignment cannot be null");
        vAlignment = alignment;
        invalidateLayout();
    }

    public void setOnClickListener(OnClickListener listener) {
        onClickListener = listener;
    }

    public void setOnTouchListener(OnTouchListener listener) {
        onTouchListener = listener;
    }

    public void setOnLongClickListener(OnLongClickListener listener) {
        onLongClickListener = listener;
    }
}
