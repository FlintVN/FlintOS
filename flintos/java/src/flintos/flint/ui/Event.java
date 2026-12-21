package flint.ui;

public class Event {
    boolean isConsumed;

    public Event() {

    }

    public boolean isConsumed() {
        return isConsumed;
    }

    public void consumed() {
        isConsumed = true;
    }
}
