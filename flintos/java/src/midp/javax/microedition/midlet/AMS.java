package javax.microedition.midlet;

class AMS {
    public static void startApp(Class<? extends MIDlet> mainClass) throws Exception {
        MIDlet midlet = mainClass.getConstructor().newInstance();
        midlet.startApp();
    }
}
