package javax.microedition.midlet;

import flint.midp.midlet.MIDletSuite;
import flint.internal.drawing.DisplayGraphics;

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
