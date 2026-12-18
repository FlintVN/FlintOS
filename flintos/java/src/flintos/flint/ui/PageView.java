package flint.ui;

import flint.drawing.ClipMode;
import flint.drawing.Graphics;

public class PageView extends GroupView {
    private static final int ELASTIC_FACTOR = 20;
    private static final int SCROLL_OVER_THROW = 15;
    private static final int SCROLL_ELASTIC_STOP = 2;
    private static final int MIN_SPEED = 35;

    private Orientation orientation;

    private int offset = 0;
    private int pageIndex = -1;

    private View actView;

    private boolean isPressed;
    private boolean scrolling;
    private boolean dragging;
    private int touchStart;
    private int speed;

    private OnChangeListener onPageChangeListener;

    public PageView() {
        width = View.MATCH_PARENT;
        height = View.MATCH_PARENT;
        orientation = Orientation.HORIZONTAL;
    }

    @Override
    protected void onDraw(Graphics g) {
        super.onDraw(g);

        if (childrenCount == 0) return;

        int thk = getBorderThickness();
        int thk2 = thk << 1;
        int w = actualWidth - thk2;
        int h = actualHeight - thk2;
        int size = orientation == Orientation.HORIZONTAL ? w : h;
        if (size <= 0) return;

        int index = Math.max(0, -offset / size);

        if (!isPressed && scrolling) {
            boolean requestUpdate;
            if (speed != 0) {
                momentumEffect();
                requestUpdate = true;
            }
            else
                requestUpdate = elasticEffect();

            if (requestUpdate)
                invalidate(x, y, actualWidth, actualHeight, true);
            else
                scrolling = false;
        }

        int gClipX = g.getClipX();
        int gClipY = g.getClipY();
        int gClipW = g.getClipWidth();
        int gClipH = g.getClipHeight();
        g.setClip(x + thk, y + thk, w, h, ClipMode.INTERSECT);

        int max = Math.min(childrenCount, index + 2);
        for (; index < max; index++) {
            if (children[index].isVisible(g))
                children[index].onDraw(g);
        }

        g.setClip(gClipX, gClipY, gClipW, gClipH, ClipMode.REPLACE);
    }

    private int pageSize() {
        int thk2 = getBorderThickness() << 1;
        return (orientation == Orientation.HORIZONTAL) ? (actualWidth - thk2) : (actualHeight - thk2);
    }

    private void momentumEffect() {
        int over = isOver();
        if (over != 0) {
            int tmp = speed * SCROLL_OVER_THROW / 100;
            if (tmp == 0) tmp = (speed > 0) ? 1 : -1;
            speed -= tmp;
            tmp = applyElasticDamping(over, speed);
            offset += tmp;
            if (Math.abs(tmp) <= SCROLL_ELASTIC_STOP)
                speed = 0;
        }
        else {
            int diff = getTargetOffset() - offset;
            int v = Math.abs(speed);
            if (v < MIN_SPEED) v = MIN_SPEED;
            if (v >= Math.abs(diff)) {
                offset += diff;
                speed = 0;
            }
            else {
                speed = (diff > 0) ? v : -v;
                offset += speed;
            }
        }
    }

    private int getTargetOffset() {
        return (pageIndex > 0) ? (-pageIndex * pageSize()) : 0;
    }

    private boolean elasticEffect() {
        int over = isOver();
        if (over != 0) {
            if (over > 0) {
                int diff = 5 + over * ELASTIC_FACTOR / 100;
                offset = (offset > diff) ? (offset - diff) : 0;
            }
            else {
                int diff = 5 - over * ELASTIC_FACTOR / 100;
                int min = getMinOffset();
                offset = (offset < (min - diff)) ? (offset + diff) : min;
            }
            return true;
        }
        if (offset != getTargetOffset()) {
            momentumEffect();
            return true;
        }
        return false;
    }

    private int applyElasticDamping(int overValue, int v) {
        return (100 * v) / (100 + (7 * Math.abs(overValue)));
    }

    private int getMinOffset() {
        int count = childrenCount;
        if (count > 0)
            return -(count - 1) * pageSize();
        return 0;
    }

    private int isOver() {
        if (offset > 0)
            return offset;
        else {
            int min = getMinOffset();
            if (offset < min)
                return offset - min;
        }
        return 0;
    }

    private boolean changePageIndex(int index) {
        if (childrenCount == 0)
            index = -1;
        else if (index < 0)
            index = 0;
        else if (index > childrenCount - 1)
            index = childrenCount - 1;
        if (pageIndex != index) {
            pageIndex = index;
            return true;
        }
        return false;
    }

    private void notifyPageChanged() {
        OnChangeListener listener = onPageChangeListener;
        if (listener != null)
            listener.onChange(this);
    }

    private void cancelAnimation() {
        offset = getTargetOffset();
        speed = 0;
        scrolling = isOver() != 0;
    }

    @Override
    protected View hitTest(int x, int y) {
        if (containsPoint(x, y) && visible) {
            if (scrolling)
                return this;
            View v = childrenHitTest(x, y);
            return (v != null && v.manipulationMode()) ? v : this;
        }
        return null;
    }

    private View childrenHitTest(int x, int y) {
        int count = childrenCount;
        if (count > 0) {
            for (int i = count - 1; i >= 0; i--) {
                View v = children[i].hitTest(x, y);
                if (v != null)
                    return v;
            }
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
        int pos = (orientation == Orientation.HORIZONTAL) ? event.x : event.y;
        switch (event.action) {
            case MotionEvent.ACTION_DOWN: {
                if (scrolling)
                    actView = null;
                else {
                    actView = childrenHitTest(event.x, event.y);
                    if (actView != null)
                        actView.dispatchTouchEvent(event);
                }
                speed = 0;
                touchStart = pos;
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
                if (scrolling) {
                    int size = pageSize();
                    if (isOver() == 0) {
                        if (speed <= -10 || 10 <= speed) {
                            if (speed > 0) {
                                if (speed < MIN_SPEED)
                                    speed = MIN_SPEED;
                            }
                            else if (speed > -MIN_SPEED)
                                speed = -MIN_SPEED;
                        }
                        else if (size > 0) {
                            int tmp = (offset > 0 ? offset : -offset) % size;
                            speed = (tmp > size / 2) ? -MIN_SPEED : MIN_SPEED;
                        }
                    }
                    boolean changed = false;
                    if (size > 0) {
                        int index = -((speed > 0 ? offset : (offset - size + 1)) / size);
                        changed = changePageIndex(index);
                    }
                    invalidate(x, y, actualWidth, actualHeight, true);
                    if (changed)
                        notifyPageChanged();
                }
                return;
            }
            case MotionEvent.ACTION_MOVE: {
                if (actView != null && !actView.isAttached()) {
                    actView.cancelTouchGesture();
                    actView = null;
                }
                int axes = (orientation == Orientation.HORIZONTAL) ? 1 : 2;
                if (!dragging) {
                    if (!hasExceededTouchSlop(event.x, event.y, axes)) {
                        if (actView != null)
                            actView.dispatchTouchEvent(event);
                        touchStart = pos;
                        return;
                    }
                    dragging = true;
                    if (actView != null) {
                        actView.cancelTouchGesture();
                        actView = null;
                    }
                }
                int diff = pos - touchStart;
                int over = isOver();
                if ((over > 0 && diff > 0) || (over < 0 && diff < 0))
                    offset += applyElasticDamping(over, diff);
                else
                    offset += diff;
                touchStart = pos;
                speed = scrolling ? ((speed + diff) / 2) : diff;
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
                cancelAnimation();
                invalidate(x, y, actualWidth, actualHeight, true);
                return;
            }
        }
    }

    @Override
    protected void updateLocation(int x, int y) {
        this.x = x;
        this.y = y;

        int thk = getBorderThickness();
        int stepX = 0;
        int stepY = 0;
        if (orientation == Orientation.HORIZONTAL) {
            x += offset;
            stepX = pageSize();
        }
        else {
            y += offset;
            stepY = pageSize();
        }

        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            int xoff = x + switch (v.hAlignment.value) {
                case 0 -> thk + v.marginLeft;
                case 1 -> (actualWidth - v.actualWidth) / 2 + v.marginLeft - v.marginRight;
                default -> actualWidth - v.marginRight - v.actualWidth - thk;
            };
            int yoff = y + switch (v.vAlignment.value) {
                case 0 -> thk + v.marginTop;
                case 1 -> (actualHeight - v.actualHeight) / 2 + v.marginTop - v.marginBottom;
                default -> actualHeight - v.marginBottom - v.actualHeight - thk;
            };
            x += stepX;
            y += stepY;
            v.updateLocation(xoff, yoff);
        }
    }

    @Override
    protected void updateActualWidth(int availableW) {
        int wOld = actualWidth;
        int thk2 = getBorderThickness() << 1;
        int contentW = 0;
        int matchParentCount = 0;
        int matchParentIdx = -1;
        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            int w = v.width;
            if (w >= 0 || w == View.WRAP_CONTENT || availableW < 0) {
                v.updateActualWidth(w);
                int tmp = v.actualWidth + v.marginLeft + v.marginRight;
                if (tmp > contentW) contentW = tmp;
            }
            else {
                matchParentCount++;
                if (matchParentIdx < 0) matchParentIdx = i;
            }
        }
        contentW += thk2;
        actualWidth = width >= 0 ? width : ((width == View.WRAP_CONTENT || availableW < 0) ? contentW : availableW);
        if (matchParentCount > 0 && availableW >= 0) {
            for (; matchParentCount > 0; matchParentIdx++) {
                View v = children[matchParentIdx];
                if (v.width == View.MATCH_PARENT) {
                    v.updateActualWidth(actualWidth - thk2 - v.marginLeft - v.marginRight);
                    matchParentCount--;
                }
            }
        }
        if (orientation == Orientation.HORIZONTAL && wOld != actualWidth)
            cancelAnimation();
    }

    @Override
    protected void updateActualHeight(int availableH) {
        int hOld = actualHeight;
        int thk2 = getBorderThickness() << 1;
        int contentH = 0;
        int matchParentCount = 0;
        int matchParentIdx = -1;
        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            int h = v.height;
            if (h >= 0 || h == View.WRAP_CONTENT || availableH < 0) {
                v.updateActualHeight(h);
                int tmp = v.actualHeight + v.marginTop + v.marginBottom;
                if (tmp > contentH) contentH = tmp;
            }
            else {
                matchParentCount++;
                if (matchParentIdx < 0) matchParentIdx = i;
            }
        }
        contentH += thk2;
        actualHeight = height >= 0 ? height : ((height == View.WRAP_CONTENT || availableH < 0) ? contentH : availableH);
        if (matchParentCount > 0 && availableH >= 0) {
            for (; matchParentCount > 0; matchParentIdx++) {
                View v = children[matchParentIdx];
                if (v.height == View.MATCH_PARENT) {
                    v.updateActualHeight(actualHeight - thk2 - v.marginTop - v.marginBottom);
                    matchParentCount--;
                }
            }
        }
        if (orientation == Orientation.VERTICAL && hOld != actualHeight)
            cancelAnimation();
    }

    @Override
    public void addView(View v) {
        super.addView(v);
        if (pageIndex < 0 && childrenCount > 0) {
            changePageIndex(0);
            cancelAnimation();
            notifyPageChanged();
        }
    }

    @Override
    public void removeViewAt(int index) {
        if (actView != null) {
            actView.cancelTouchGesture();
            actView = null;
        }
        super.removeViewAt(index);
        int pageIndex = this.pageIndex;
        if (index < pageIndex)
            pageIndex--;
        boolean changed = changePageIndex(pageIndex);
        cancelAnimation();
        if (changed)
            notifyPageChanged();
    }

    @Override
    public void removeAllView() {
        if (actView != null) {
            actView.cancelTouchGesture();
            actView = null;
        }
        super.removeAllView();
        boolean changed = changePageIndex(-1);
        cancelAnimation();
        if (changed)
            notifyPageChanged();
    }

    public Orientation getOrientation() {
        return orientation;
    }

    public void setOrientation(Orientation orientation) {
        if (this.orientation != orientation) {
            if (orientation == Orientation.NONE)
                throw new IllegalArgumentException("Orientation 'NONE' is not supported");
            this.orientation = orientation;
            cancelAnimation();
            invalidateLayout();
        }
    }

    public int getPageIndex() {
        return pageIndex;
    }

    public void setPageIndex(int index) {
        if (changePageIndex(index)) {
            cancelAnimation();
            invalidate(x, y, actualWidth, actualHeight, true);
            notifyPageChanged();
        }
    }

    public void setOnPageChangeListener(OnChangeListener listener) {
        onPageChangeListener = listener;
    }
}
