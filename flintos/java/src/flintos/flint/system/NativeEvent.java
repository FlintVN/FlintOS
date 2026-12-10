package flint.system;

public class NativeEvent extends Event {
    private int[] data;

    public NativeEvent() {
        super(0);
        data = new int[4];
    }

    public int getData(int index) {
        return data[index];
    }

    public static boolean postKeyEvent(int action, int keyCode) {
        return postKeyEvent(action, keyCode, false);
    }

    public static native boolean postKeyEvent(int action, int keyCode, boolean capsLock);
}
