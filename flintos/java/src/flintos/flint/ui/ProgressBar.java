package flint.ui;

import flint.drawing.Graphics;

public class ProgressBar extends PanelView {
    private static final int ANIMATION_DURATION = 500;

    private int color;
    private int max;
    private int value;

    private int currValue;
    private int diffValue;
    private int startTime;

    public ProgressBar() {
        color = Theme.getProperty("primaryColor");
        background = Theme.getProperty("surfaceColor");

        max = 100;

        width = View.MATCH_PARENT;
        height = 30;

        int defaultRadius = Theme.getProperty("cornerRadius");
        topLeftRadius = defaultRadius;
        topRightRadius = defaultRadius;
        bottomLeftRadius = defaultRadius;
        bottomRightRadius = defaultRadius;
    }

    @Override
    protected void onDraw(Graphics g) {
        super.onDraw(g);

        int value = valueWithAnimation();

        int thk = getBorderThickness();
        g.fillRoundRect(
            color,
            this.x + thk, this.y + thk,
            value, actualHeight - (thk << 1),
            topLeftRadius - thk, topRightRadius - thk, bottomRightRadius - thk, bottomLeftRadius - thk
        );
    }

    protected final int valueWithAnimation() {
        int thk = getBorderThickness();
        int w = actualWidth - (thk << 1);

        int target = w * this.value / max;
        int value = currValue;
        if (value != target) {
            value = calcCurrValue();
            if (value == target)
                currValue = value;
            invalidateVisual();
        }

        return value;
    }

    private final int calcCurrValue() {
        int time = (int)System.currentTimeMillis() - startTime;
        if (time < ANIMATION_DURATION)
            return currValue + (diffValue * time / ANIMATION_DURATION);
        else {
            int w = actualWidth - (getBorderThickness() << 1);
            return w * value / max;
        }
    }

    @Override
    protected void updateActualWidth(int availableW) {
        currValue = calcCurrValue();

        super.updateActualWidth(availableW);

        int w = actualWidth - (getBorderThickness() << 1);
        if (currValue > w) currValue = w;
        diffValue = (w * value / max) - currValue;
        startTime = (int)System.currentTimeMillis();
    }

    public int getColor() {
        return color;
    }

    public void setColor(int color) {
        if (this.color != color) {
            this.color = color;
            invalidateVisual();
        }
    }

    public int getMax() {
        return max;
    }

    public void setMax(int max) {
        if (max <= 0)
            max = 1;
        if (this.max != max) {
            if (value > max)
                value = max;
            int w = actualWidth - (getBorderThickness() << 1);
            currValue = (currValue > w) ? w : calcCurrValue();
            diffValue = (w * value / max) - currValue;
            startTime = (int)System.currentTimeMillis();
            this.max = max;
        }
        invalidateVisual();
    }

    public int getValue() {
        return value;
    }

    public void setValue(int value) {
        setValue(value, false);
    }

    public void setValue(int value, boolean animate) {
        if (value < 0)
            value = 0;
        else if (value > max)
            value = max;
        if (this.value != value) {
            int w = actualWidth - (getBorderThickness() << 1);
            if (!animate) {
                currValue = w * value / max;
                diffValue = 0;
            }
            else {
                currValue = calcCurrValue();
                diffValue = (w * value / max) - currValue;
                startTime = (int)System.currentTimeMillis();
            }
            this.value = value;
            invalidateVisual();
        }
    }
}
