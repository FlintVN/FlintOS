package flint.ui;

import flint.drawing.ClipMode;
import flint.drawing.Graphics;

public class StackView extends GroupView {
    private Orientation orientation;

    public StackView() {
        width = View.MATCH_PARENT;
        height = View.MATCH_PARENT;
        orientation = Orientation.VERTICAL;
    }

    @Override
    protected void onDraw(Graphics g) {
        super.onDraw(g);

        int gClipX = g.getClipX();
        int gClipY = g.getClipY();
        int gClipW = g.getClipWidth();
        int gClipH = g.getClipHeight();

        int thk = getBorderThickness();
        int thk2 = thk << 1;
        g.setClip(this.x + thk, this.y + thk, actualWidth - thk2, actualHeight - thk2, ClipMode.INTERSECT);

        for (int i = 0; i < childrenCount; i++) {
            if (children[i].isVisible(g))
                children[i].onDraw(g);
        }

        g.setClip(gClipX, gClipY, gClipW, gClipH, ClipMode.REPLACE);
    }

    @Override
    protected void updateLocation(int x, int y) {
        this.x = x;
        this.y = y;

        int thk = getBorderThickness();
        if (orientation == Orientation.VERTICAL) {
            int yoff = y + thk;
            for (int i = 0; i < childrenCount; i++) {
                View v = children[i];
                yoff += v.marginTop;
                int xoff = x + switch (v.hAlignment.value) {
                    case 0 -> thk + v.marginLeft;
                    case 1 -> (actualWidth - v.actualWidth) / 2 + v.marginLeft - v.marginRight;
                    default -> actualWidth - v.marginRight - v.actualWidth - thk;
                };
                v.updateLocation(xoff, yoff);
                yoff += v.actualHeight + v.marginBottom;
            }
        }
        else if (orientation == Orientation.HORIZONTAL) {
            int xoff = x + thk;
            for (int i = 0; i < childrenCount; i++) {
                View v = children[i];
                xoff += v.marginLeft;
                int yoff = y + switch (v.vAlignment.value) {
                    case 0 -> thk + v.marginTop;
                    case 1 -> (actualHeight - v.actualHeight) / 2 + v.marginTop - v.marginBottom;
                    default -> actualHeight - v.marginBottom - v.actualHeight - thk;
                };
                v.updateLocation(xoff, yoff);
                xoff += v.actualWidth + v.marginRight;
            }
        }
        else {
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
                v.updateLocation(xoff, yoff);
            }
        }
    }

    @Override
    protected void updateActualWidth(int availableW) {
        if (orientation == Orientation.HORIZONTAL)
            updateActualWidthHorizontal(availableW);
        else
            updateActualWidthVertical(availableW);
    }

    @Override
    protected void updateActualHeight(int availableH) {
        if (orientation == Orientation.VERTICAL)
            updateActualHeightVertical(availableH);
        else
            updateActualHeightHorizontal(availableH);
    }

    private void updateActualWidthHorizontal(int availableW) {
        int contentW = getBorderThickness() << 1;
        int matchParentCount = 0;
        int matchParentIdx = -1;
        boolean isWrap = (width == View.WRAP_CONTENT) || (width == View.MATCH_PARENT && availableW < 0);
        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            int w = v.width;
            contentW += v.marginLeft + v.marginRight;
            if (w >= 0 || w == View.WRAP_CONTENT || isWrap) {
                v.updateActualWidth(w);
                contentW += v.actualWidth;
            }
            else {
                matchParentCount++;
                if (matchParentIdx < 0) matchParentIdx = i;
            }
        }
        actualWidth = width >= 0 ? width : (isWrap ? contentW : availableW);
        if (matchParentCount > 0) {
            int remaining = actualWidth - contentW;
            if (remaining < 0) remaining = 0;
            int elementW = remaining / matchParentCount;
            int remainder = remaining % matchParentCount;
            for (; matchParentCount > 0; matchParentIdx++) {
                View v = children[matchParentIdx];
                if (v.width == View.MATCH_PARENT) {
                    int w = elementW;
                    if (remainder > 0) {
                        w++;
                        remainder--;
                    }
                    v.updateActualWidth(w);
                    matchParentCount--;
                }
            }
        }
    }

    private void updateActualHeightHorizontal(int availableH) {
        int thk2 = getBorderThickness() << 1;
        int contentH = 0;
        int matchParentCount = 0;
        int matchParentIdx = -1;
        boolean isWrap = (height == View.WRAP_CONTENT) || (height == View.MATCH_PARENT && availableH < 0);
        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            int h = v.height;
            if (h >= 0 || h == View.WRAP_CONTENT || isWrap) {
                v.updateActualHeight(h);
                int tmp = v.actualHeight + v.marginTop + v.marginBottom;
                if (tmp > contentH) contentH = tmp;
            }
            if (h == View.MATCH_PARENT) {
                matchParentCount++;
                if (matchParentIdx < 0) matchParentIdx = i;
            }
        }
        contentH += thk2;
        actualHeight = height >= 0 ? height : (isWrap ? contentH : availableH);
        if (matchParentCount > 0) {
            for (; matchParentCount > 0; matchParentIdx++) {
                View v = children[matchParentIdx];
                if (v.height == View.MATCH_PARENT) {
                    int h = actualHeight - thk2 - v.marginTop - v.marginBottom;
                    if (!isWrap || v.actualHeight < h)
                        v.updateActualHeight(h > 0 ? h : 0);
                    matchParentCount--;
                }
            }
        }
    }

    private void updateActualWidthVertical(int availableW) {
        int thk2 = getBorderThickness() << 1;
        int contentW = 0;
        int matchParentCount = 0;
        int matchParentIdx = -1;
        boolean isWrap = (width == View.WRAP_CONTENT) || (width == View.MATCH_PARENT && availableW < 0);
        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            int w = v.width;
            if (w >= 0 || w == View.WRAP_CONTENT || isWrap) {
                v.updateActualWidth(w);
                int tmp = v.actualWidth + v.marginLeft + v.marginRight;
                if (tmp > contentW) contentW = tmp;
            }
            if (w == View.MATCH_PARENT) {
                matchParentCount++;
                if (matchParentIdx < 0) matchParentIdx = i;
            }
        }
        contentW += thk2;
        actualWidth = width >= 0 ? width : (isWrap ? contentW : availableW);
        if (matchParentCount > 0) {
            for (; matchParentCount > 0; matchParentIdx++) {
                View v = children[matchParentIdx];
                if (v.width == View.MATCH_PARENT) {
                    int w = actualWidth - thk2 - v.marginLeft - v.marginRight;
                    if (!isWrap || v.actualWidth < w)
                        v.updateActualWidth(w > 0 ? w : 0);
                    matchParentCount--;
                }
            }
        }
    }

    private void updateActualHeightVertical(int availableH) {
        int contentH = getBorderThickness() << 1;
        int matchParentCount = 0;
        int matchParentIdx = -1;
        boolean isWrap = (height == View.WRAP_CONTENT) || (height == View.MATCH_PARENT && availableH < 0);
        for (int i = 0; i < childrenCount; i++) {
            View v = children[i];
            int h = v.height;
            contentH += v.marginTop + v.marginBottom;
            if (h >= 0 || h == View.WRAP_CONTENT || isWrap) {
                v.updateActualHeight(h);
                contentH += v.actualHeight;
            }
            else {
                matchParentCount++;
                if (matchParentIdx < 0) matchParentIdx = i;
            }
        }
        actualHeight = height >= 0 ? height : (isWrap ? contentH : availableH);
        if (matchParentCount > 0) {
            int remaining = actualHeight - contentH;
            if (remaining < 0) remaining = 0;
            int elementH = remaining / matchParentCount;
            int remainder = remaining % matchParentCount;
            for (; matchParentCount > 0; matchParentIdx++) {
                View v = children[matchParentIdx];
                if (v.height == View.MATCH_PARENT) {
                    int h = elementH;
                    if (remainder > 0) {
                        h++;
                        remainder--;
                    }
                    v.updateActualHeight(h);
                    matchParentCount--;
                }
            }
        }
    }

    public Orientation getOrientation() {
        return orientation;
    }

    public void setOrientation(Orientation orientation) {
        if (this.orientation != orientation) {
            this.orientation = orientation;
            invalidateLayout();
        }
    }
}
