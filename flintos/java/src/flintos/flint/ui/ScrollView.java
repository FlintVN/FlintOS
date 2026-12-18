package flint.ui;

import flint.drawing.ClipMode;
import flint.drawing.Graphics;

public class ScrollView extends PanelView {
    private static final int FP_PRECISION = 4;

    private static final int ANIMATION_DURATION = 200;
    private static final int SCROLL_THROW = 7;
    private static final int SCROLL_OVER_THROW = 15;
    private static final int SCROLL_ELASTIC_STOP = 2 << FP_PRECISION;
    private static final int ELASTIC_FACTOR = 20;

    private View content;
    private int mode = 2;

    private View actView;

    private boolean isPressed;
    private boolean scrolling;
    private boolean dragging;
    private int offsetX, offsetY;

    private int touchX, touchY;
    private int vX, vY;

    public ScrollView() {
        width = View.MATCH_PARENT;
        height = View.MATCH_PARENT;
    }

    @Override
    protected void onDraw(Graphics g) {
        super.onDraw(g);

        if (!isPressed && scrolling) {
            boolean requestUpdate = false;
            if (vX != 0) {
                momentumEffectX();
                requestUpdate |= true;
            }
            else
                requestUpdate |= elasticEffectX();

            if (vY != 0) {
                momentumEffectY();
                requestUpdate |= true;
            }
            else
                requestUpdate |= elasticEffectY();

            if (requestUpdate)
                invalidate(x, y, actualWidth, actualHeight, true);
            else
                scrolling = false;
        }

        View v = content;
        if (v != null && v.isVisible(g)) {
            int gClipX = g.getClipX();
            int gClipY = g.getClipY();
            int gClipW = g.getClipWidth();
            int gClipH = g.getClipHeight();

            int thk = getBorderThickness();
            int thk2 = thk << 1;

            g.setClip(this.x + thk, this.y + thk, actualWidth - thk2, actualHeight - thk2, ClipMode.INTERSECT);

            v.onDraw(g);

            g.setClip(gClipX, gClipY, gClipW, gClipH, ClipMode.REPLACE);
        }
    }

    private void momentumEffectX() {
        int over = isOverX();
        if (over != 0) {
            int tmp = vX * SCROLL_OVER_THROW / 100;
            if (tmp == 0) tmp = (vX > 0) ? 1 : -1;
            vX -= tmp;
            tmp = applyElasticDamping(over, vX);
            offsetX += tmp;
            if (Math.abs(tmp) <= SCROLL_ELASTIC_STOP)
                vX = 0;
        }
        else {
            int tmp = vX * SCROLL_THROW / 100;
            if (tmp == 0) tmp = (vX > 0) ? 1 : -1;
            vX -= tmp;
            offsetX += vX;
        }
    }

    private void momentumEffectY() {
        int over = isOverY();
        if (over != 0) {
            int tmp = vY * SCROLL_OVER_THROW / 100;
            if (tmp == 0) tmp = (vY > 0) ? 1 : -1;
            vY -= tmp;
            tmp = applyElasticDamping(over, vY);
            offsetY += tmp;
            if (Math.abs(tmp) <= SCROLL_ELASTIC_STOP)
                vY = 0;
        }
        else {
            int tmp = vY * SCROLL_THROW / 100;
            if (tmp == 0) tmp = (vY > 0) ? 1 : -1;
            vY -= tmp;
            offsetY += vY;
        }
    }

    private boolean elasticEffectX() {
        int over = isOverX();
        if (over != 0) {
            if (over > 0) {
                int diff = 5 + over * ELASTIC_FACTOR / 100;
                offsetX = (offsetX > diff) ? (offsetX - diff) : 0;
            }
            else {
                int diff = 5 - over * ELASTIC_FACTOR / 100;
                int min = getMinOffsetX();
                offsetX = (offsetX < (min - diff)) ? (offsetX + diff) : min;
            }
            return true;
        }
        return false;
    }

    private boolean elasticEffectY() {
        int over = isOverY();
        if (over != 0) {
            if (over > 0) {
                int diff = 5 + over * ELASTIC_FACTOR / 100;
                offsetY = (offsetY > diff) ? (offsetY - diff) : 0;
            }
            else {
                int diff = 5 - over * ELASTIC_FACTOR / 100;
                int min = getMinOffsetY();
                offsetY = (offsetY < (min - diff)) ? (offsetY + diff) : min;
            }
            return true;
        }
        return false;
    }

    private int applyElasticDamping(int overValue, int v) {
        return (100 * v) / (100 + ((7 * Math.abs(overValue)) >>> FP_PRECISION));
    }

    private int getMinOffsetX() {
        if (content != null) {
            int contentW = content.actualWidth + content.marginLeft + content.marginRight;
            if (contentW > actualWidth)
                return (actualWidth - contentW) << FP_PRECISION;
        }
        return 0;
    }

    private int getMinOffsetY() {
        if (content != null) {
            int contentH = content.actualHeight + content.marginTop + content.marginBottom;
            if (contentH > actualHeight)
                return (actualHeight - contentH) << FP_PRECISION;
        }
        return 0;
    }

    private int isOverX() {
        if (offsetX > 0)
            return offsetX;
        else {
            int min = getMinOffsetX();
            if (offsetX < min)
                return offsetX - min;
        }
        return 0;
    }

    private int isOverY() {
        if (offsetY > 0)
            return offsetY;
        else {
            int min = getMinOffsetY();
            if (offsetY < min)
                return offsetY - min;
        }
        return 0;
    }

    @Override
    protected View hitTest(int x, int y) {
        if (containsPoint(x, y) && visible) {
            if (scrolling)
                return this;
            if (content != null) {
                View v = content.hitTest(x, y);
                if (v != null && v.manipulationMode())
                    return v;
            }
            return this;
        }
        return null;
    }

    @Override
    protected boolean manipulationMode() {
        return true;
    }

    @Override
    protected boolean hasLongClickListener() {
        return super.hasLongClickListener() || (actView != null && actView.hasLongClickListener());
    }

    @Override
    protected void onLongClickEvent() {
        if (actView != null && actView.isPressing) {
            isPressing = false;
            actView.onLongClickEvent();
        }
        else
            super.onLongClickEvent();
    }

    @Override
    protected void onTouchEvent(MotionEvent event) {
        switch (event.action) {
            case MotionEvent.ACTION_DOWN: {
                if (scrolling)
                    actView = null;
                else if (content != null) {
                    actView = content.hitTest(event.x, event.y);
                    if (actView != null)
                        actView.dispatchTouchEvent(event);
                }
                touchX = event.x;
                touchY = event.y;
                vX = vY = 0;
                isPressed = true;
                dragging = false;
                return;
            }
            case MotionEvent.ACTION_UP: {
                if (actView != null && !actView.isAttached()) {
                    actView.cancelTouchGesture();
                    actView = null;
                }
                if (!dragging && actView != null)
                    actView.dispatchTouchEvent(event);
                actView = null;
                isPressed = false;
                dragging = false;
                if (scrolling)
                    invalidate(x, y, actualWidth, actualHeight, true);
                return;
            }
            case MotionEvent.ACTION_MOVE: {
                if (actView != null && !actView.isAttached()) {
                    actView.cancelTouchGesture();
                    actView = null;
                }
                if (!dragging) {
                    if (!hasExceededTouchSlop(event.x, event.y, mode)) {
                        /* Still a tap: let the child see the movement, but do
                         * not scroll yet. */
                        if (actView != null)
                            actView.dispatchTouchEvent(event);
                        touchX = event.x;
                        touchY = event.y;
                        return;
                    }
                    /* The container owns the gesture now. Cancel the child
                     * once so it cannot click on release. */
                    dragging = true;
                    if (actView != null) {
                        actView.cancelTouchGesture();
                        actView = null;
                    }
                }
                if ((mode & 1) != 0) {
                    int diff = (event.x - touchX) << FP_PRECISION;
                    int over = isOverX();
                    if ((over > 0 && diff > 0) || (over < 0 && diff < 0))
                        offsetX += applyElasticDamping(over, diff);
                    else
                        offsetX += diff;
                    touchX = event.x;
                    vX = scrolling ? ((vX + diff) / 2) : diff;
                }
                if ((mode & 2) != 0) {
                    int diff = (event.y - touchY) << FP_PRECISION;
                    int over = isOverY();
                    if ((over > 0 && diff > 0) || (over < 0 && diff < 0))
                        offsetY += applyElasticDamping(over, diff);
                    else
                        offsetY += diff;
                    touchY = event.y;
                    vY = scrolling ? ((vY + diff) / 2) : diff;
                }

                scrolling = true;
                invalidate(x, y, actualWidth, actualHeight, true);
                return;
            }
            case MotionEvent.ACTION_CANCEL: {
                if (actView != null) {
                    actView.cancelTouchGesture();
                    actView = null;
                }
                isPressed = false;
                dragging = false;
                vX = vY = 0;
                if (scrolling)
                    invalidate(x, y, actualWidth, actualHeight, true);
                return;
            }
        }
    }

    @Override
    protected void updateLocation(int x, int y) {
        this.x = x;
        this.y = y;

        View v = content;
        if (v != null)
            v.updateLocation(x + v.marginLeft + (offsetX >> FP_PRECISION), y + v.marginTop + (offsetY >> FP_PRECISION));
    }

    @Override
    protected void updateActualWidth(int availableW) {
        View v = content;
        if (width == View.WRAP_CONTENT || (width == View.MATCH_PARENT && availableW < 0)) {
            int contentW = getBorderThickness() << 1;

            if (v != null) {
                v.updateActualWidth(availableW - v.marginLeft - v.marginRight);
                contentW += v.actualWidth + v.marginLeft + v.marginRight;
            }

            actualWidth = width >= 0 ? width : ((width == View.WRAP_CONTENT || availableW < 0) ? contentW : availableW);
        }
        else {
            if (v != null)
                v.updateActualWidth(availableW - v.marginLeft - v.marginRight);
            actualWidth = width >= 0 ? width : availableW;
        }
        if (isOverX() != 0)
            scrolling = true;
    }

    @Override
    protected void updateActualHeight(int availableH) {
        View v = content;
        if (height == View.WRAP_CONTENT || (height == View.MATCH_PARENT && availableH < 0)) {
            int contentH = getBorderThickness() << 1;

            if (v != null) {
                v.updateActualHeight(availableH - v.marginTop - v.marginBottom);
                contentH += v.actualHeight + v.marginTop + v.marginBottom;
            }

            actualHeight = height >= 0 ? height : ((height == View.WRAP_CONTENT || availableH < 0) ? contentH : availableH);
        }
        else {
            if (v != null)
                v.updateActualHeight(availableH - v.marginTop - v.marginBottom);
            actualHeight = height >= 0 ? height : availableH;
        }
        if (isOverY() != 0)
            scrolling = true;
    }

    @Override
    void setCurrentUI(FlintUI ui) {
        topView = ui;
        if (content != null)
            content.setCurrentUI(ui);
    }

    public View getContent() {
        return content;
    }

    public void setContent(View v) {
        if (actView != null) {
            actView.cancelTouchGesture();
            actView = null;
        }
        if (v != null) {
            if (v.parent != null)
                throw new IllegalStateException("The specified child already has a parent");
            v.parent = this;
            v.setCurrentUI(this.topView);
        }
        if (content != null) {
            content.parent = null;
            content.setCurrentUI(null);
        }
        content = v;
        invalidateLayout();
    }

    public boolean getHorizontalScrollMode() {
        return (mode & 1) != 0 ? true : false;
    }

    public void setHorizontalScrollMode(boolean enabled) {
        if (enabled)
            mode |= 1;
        else {
            mode &= ~1;
            offsetX = 0;
            vX = 0;
            invalidate(x, y, actualWidth, actualHeight, true);
        }
    }

    public boolean getVerticalScrollMode() {
        return (mode & 2) != 0 ? true : false;
    }

    public void setVerticalScrollMode(boolean enabled) {
        if (enabled)
            mode |= 2;
        else {
            mode &= ~2;
            offsetY = 0;
            vY = 0;
            invalidate(x, y, actualWidth, actualHeight, true);
        }
    }

    public int getScrollX() {
        return offsetX >> FP_PRECISION;
    }

    public int getScrollY() {
        return offsetY >> FP_PRECISION;
    }

    public void scrollTo(int x, int y) {
        boolean requestUpdate = false;

        if ((mode & 1) != 0) {
            if (x > 0)
                x = 0;
            else {
                int xmin = getMinOffsetX();
                x <<= FP_PRECISION;
                if (x < xmin)
                    x = xmin;
            }
            if (offsetX != x) {
                offsetX = x;
                requestUpdate = true;
            }
        }

        if ((mode & 2) != 0) {
            if (y > 0)
                y = 0;
            else {
                int ymin = getMinOffsetY();
                y <<= FP_PRECISION;
                if (y < ymin)
                    y = ymin;
            }
            if (offsetY != y) {
                offsetY = y;
                requestUpdate = true;
            }
        }
        if (requestUpdate)
            invalidate(this.x, this.y, actualWidth, actualHeight, true);
    }

    public void scrollBy(int x, int y) {
        x = offsetX + (x << FP_PRECISION);
        y = offsetY + (y << FP_PRECISION);
        scrollTo(x >> FP_PRECISION, y >> FP_PRECISION);
    }
}
