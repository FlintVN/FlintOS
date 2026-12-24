package flint.ui;

import flint.drawing.Size;
import flint.drawing.Image;
import flint.drawing.Graphics;

public abstract class View {
    public static final int MATCH_PARENT = -1;
    public static final int WRAP_CONTENT = -2;

    private static final int SCROLL_LIMIT = 10;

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

    protected View hitTest(int x, int y) {
        return (containsPoint(x, y) && visible) ? this : null;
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
        if (touchListener != null) {
            touchListener.onTouch(this, event);
            if (event.isConsumed)
                return;
        }
        if (event.action == MotionEvent.ACTION_DOWN) {
            isPressing = true;
            startX = event.x;
            startY = event.y;
        }
        onTouchEvent(event);
        switch (event.action) {
            case MotionEvent.ACTION_UP: {
                if (!event.clickConsumed) {
                    OnClickListener clickListener = onClickListener;
                    if (clickListener != null && isPressing && containsPoint(event.x, event.y)) {
                        event.clickConsumed = true;
                        clickListener.onClick(this);
                    }
                }
                isPressing = false;
                return;
            }
            case MotionEvent.ACTION_MOVE: {
                if (isPressing) {
                    int diffX = event.x > startX ? event.x - startX : startX - event.x;
                    int diffY = event.y > startY ? event.y - startY : startY - event.y;
                    if (diffX > SCROLL_LIMIT || diffY > SCROLL_LIMIT || !containsPoint(event.x, event.y)) {
                        isPressing = false;
                        if (!event.isConsumed) {
                            int prevAction = event.action;
                            event.action = MotionEvent.ACTION_CANCEL;
                            onTouchEvent(event);
                            event.action = prevAction;
                        }
                    }
                }
                return;
            }
            case MotionEvent.ACTION_CANCEL: {
                isPressing = false;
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

    public int getMarginLeft() {
        return marginLeft;
    }

    public int getMarginTop() {
        return marginTop;
    }

    public int getMarginRight() {
        return marginRight;
    }

    public int getMarginBottom() {
        return marginBottom;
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

    public void setMarginLeft(int left) {
        marginLeft = left;
    }

    public void setMarginTop(int top) {
        marginTop = top;
    }

    public void setMarginRight(int right) {
        marginRight = right;
    }

    public void setMarginBottom(int bottom) {
        marginBottom = bottom;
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
