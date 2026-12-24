package flint.ui;

import flint.drawing.Graphics;

public class GroupView extends PanelView {
    private static final int MIN_CAPACITY = 8;

    protected View[] children;
    protected int childrenCount;

    protected GroupView() {
        children = new View[MIN_CAPACITY];
    }

    @Override
    protected View hitTest(int x, int y) {
        if (containsPoint(x, y) && visible) {
            for (int i = childrenCount - 1; i >= 0; i--) {
                View v = children[i].hitTest(x, y);
                if (v != null)
                    return v;
            }
            return this;
        }
        return null;
    }

    @Override
    void setCurrentUI(FlintUI ui) {
        topView = ui;
        for (int i = 0; i < childrenCount; i++)
            children[i].setCurrentUI(ui);
    }

    public int getChildCount() {
        return childrenCount;
    }

    public View getChildAt(int index) {
        return children[index];
    }

    public void addView(View v) {
        if (v == null)
            throw new NullPointerException("view cannot be null");
        if (v.parent != null)
            throw new IllegalStateException("The specified child already has a parent");
        ensureCapacityInternal(childrenCount + 1);
        v.parent = this;
        v.setCurrentUI(this.topView);
        children[childrenCount] = v;
        childrenCount++;

        if (width == View.WRAP_CONTENT || height == View.WRAP_CONTENT)
            invalidateLayout();
        else
            invalidate(x, y, actualWidth, actualHeight, true);
    }

    public void removeView(View v) {
        for (int i = 0; i < childrenCount; i++) {
            if (v == children[i]) {
                removeViewAt(i);
                break;
            }
        }
    }

    public void removeViewAt(int index) {
        if (index < 0 || index >= childrenCount)
            throw new IndexOutOfBoundsException("Index: " + index);
        childrenCount--;
        children[index].parent = null;
        children[index].setCurrentUI(null);
        if (index < childrenCount)
            System.arraycopy(children, index + 1, children, index, childrenCount - index);
        else
            children[index] = null;

        if (width == View.WRAP_CONTENT || height == View.WRAP_CONTENT)
            invalidateLayout();
        else
            invalidate(x, y, actualWidth, actualHeight, true);
    }

    public void removeAllView() {
        if (children.length > MIN_CAPACITY * 4) {
            for (int i = 0; i < childrenCount; i++) {
                children[i].parent = null;
                children[i].setCurrentUI(null);
            }
            children = new View[MIN_CAPACITY];
        }
        else {
            for (int i = 0; i < childrenCount; i++) {
                children[i].parent = null;
                children[i].setCurrentUI(null);
                children[i] = null;
            }
        }
        childrenCount = 0;
        if (width == View.WRAP_CONTENT || height == View.WRAP_CONTENT)
            invalidateLayout();
        else
            invalidate(x, y, actualWidth, actualHeight, true);
    }

    private void ensureCapacityInternal(int minimumCapacity) {
        if (minimumCapacity > children.length) {
            minimumCapacity += MIN_CAPACITY;
            View[] buff = new View[minimumCapacity];
            System.arraycopy(children, 0, buff, 0, childrenCount);
            children = buff;
        }
    }

    protected void drawChildren(Graphics g) {
        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            if (v.isVisible(g))
                v.onDraw(g);
        }
    }

    protected void drawChild(int childIndex, Graphics g) {
        View v = children[childIndex];
        if (v.isVisible(g))
            v.onDraw(g);
    }

    protected void updateChildLocation(int childIndex, int x, int y) {
        children[childIndex].updateLocation(x, y);
    }

    protected void updateChildActualWidth(int childIndex, int availableW) {
        children[childIndex].updateActualWidth(availableW);
    }

    protected void updateChildActualHeight(int childIndex, int availableH) {
        children[childIndex].updateActualHeight(availableH);
    }
}
