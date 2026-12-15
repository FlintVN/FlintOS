package flint.system;

public class FlintOS {
    private FlintOS() {

    }

    public static native boolean isKeyLocked(int keyCode);

    public static native boolean hasHardwareKeyboard();

    public static native int getArchDataModel();
}
