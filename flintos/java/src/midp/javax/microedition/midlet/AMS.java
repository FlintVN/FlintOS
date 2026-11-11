package javax.microedition.midlet;

import com.sun.midp.midlet.MIDletSuite;

class AMS {
    public static void startApp(Class<? extends MIDlet> mainClass) throws Exception {
        MIDletSuite.init(mainClass);
        MIDlet midlet = mainClass.getConstructor().newInstance();
        midlet.startApp();
    }

    static void notifyDestroyed() {
        System.exit(0);
    }
}
