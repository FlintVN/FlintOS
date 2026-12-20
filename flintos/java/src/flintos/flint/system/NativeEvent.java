package flint.system;

public class NativeEvent {
    private int type;
    private int[] data;

    public NativeEvent() {
        type = 0;
        data = new int[4];
    }

    public int getType() {
        return type;
    }

    public int getData(int index) {
        return data[index];
    }

    public static native boolean postKeyEvent(int action, int keyCode);
}
