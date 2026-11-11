package javax.microedition.midlet;

import com.sun.midp.midlet.MIDletSuite;
import javax.microedition.io.ConnectionNotFoundException;

public abstract class MIDlet {
    protected MIDlet() {

    }

    protected abstract void startApp() throws MIDletStateChangeException;

    protected abstract void pauseApp();

    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;

    public final void notifyDestroyed() {
        AMS.notifyDestroyed();
    }

    public final void notifyPaused() {
        // TODO
    }

    public final String getAppProperty(String key) {
        return MIDletSuite.getProperty(key);
    }

    public final void resumeRequest() {
        // TODO
    }

    public final boolean platformRequest(String URL) throws ConnectionNotFoundException {
        // TODO
        return false;
    }

    public final int checkPermission(String permission) {
        return -1;
    }
}
