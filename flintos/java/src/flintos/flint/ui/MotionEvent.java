package flint.ui;

public class MotionEvent extends Event {
    public static final int ACTION_DOWN = 0;
    public static final int ACTION_UP = 1;
    public static final int ACTION_MOVE = 2;
    public static final int ACTION_CANCEL = 3;

    int action;
    int x;
    int y;
    boolean clickConsumed;

    public MotionEvent() {

    }

    public MotionEvent(int action, int x, int y) {
        this.action = action;
        this.x = x;
        this.y = y;
    }

    public int getAction() {
        return action;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }
}
