package vn.flint.settings;

import flint.ui.MotionEvent;
import flint.ui.Orientation;
import flint.ui.StackView;
import flint.ui.View;

public class ClickableRow extends StackView {
    private int normalBackground;
    private int pressedBackground;
    private boolean pressedState;

    public ClickableRow() {
        setOrientation(Orientation.NONE);
        setHeight(View.WRAP_CONTENT);
        normalBackground = 0;
        pressedBackground = 0xFF2D2D2D;
        pressedState = false;
    }

    public void setRowBackgrounds(int normalBg, int pressedBg) {
        this.normalBackground = normalBg;
        this.pressedBackground = pressedBg;
        if (!pressedState) {
            setBackground(normalBg);
        }
    }

    @Override
    protected View hitTest(int x, int y) {
        return (containsPoint(x, y) && visible) ? this : null;
    }

    @Override
    protected void onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                pressedState = true;
                if (pressedBackground != background) {
                    setBackground(pressedBackground);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (pressedState && !isPressing) {
                    pressedState = false;
                    setBackground(normalBackground);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (pressedState) {
                    pressedState = false;
                    setBackground(normalBackground);
                }
                break;
            default:
                break;
        }
    }
}
