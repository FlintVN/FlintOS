package com.sun.midp.midlet;

import java.io.InputStream;
import java.util.Hashtable;

public final class MIDletSuite {
    private static final Object LOCK = new Object();

    private static Class<?> mainClass;
    private static Hashtable<String, String> props;

    private MIDletSuite() {

    }

    public static void init(Class<?> cls) {
        mainClass = cls;
        props = null;
    }

    public static String getProperty(String key) {
        if (key == null)
            throw new NullPointerException();
        return getProps().get(key);
    }

    public static String getName() {
        String name = getProps().get("MIDlet-Name");
        if (name == null || name.isEmpty())
            name = (mainClass != null) ? mainClass.getName() : "unknown";
        return name;
    }

    public static InputStream getResourceAsStream(String name) {
        if (name == null)
            throw new NullPointerException();
        Class<?> cls = mainClass;
        if (cls == null)
            return null;
        return cls.getResourceAsStream(name.startsWith("/") ? name : "/" + name);
    }

    public static String getVendor() {
        String vendor = getProps().get("MIDlet-Vendor");
        return (vendor != null) ? vendor : "";
    }

    private static Hashtable<String, String> getProps() {
        synchronized (LOCK) {
            if (props == null)
                props = loadProps(mainClass);
            return props;
        }
    }

    private static Hashtable<String, String> loadProps(Class<?> cls) {
        Hashtable<String, String> p = new Hashtable<>();
        if (cls == null)
            return p;
        try (InputStream is = cls.getResourceAsStream("/META-INF/MANIFEST.MF")) {
            if (is != null)
                parseManifest(new String(is.readAllBytes()), p);
        }
        catch (Exception e) {

        }
        return p;
    }

    private static void parseManifest(String s, Hashtable<String, String> p) {
        String key = null;
        StringBuilder value = new StringBuilder();
        int start = 0;
        int len = s.length();
        while (start < len) {
            int nl = s.indexOf('\n', start);
            if (nl < 0)
                nl = len;
            int end = (nl > start && s.charAt(nl - 1) == '\r') ? nl - 1 : nl;
            String line = s.substring(start, end);
            start = nl + 1;

            if (line.startsWith(" ")) {
                if (key != null)
                    value.append(line, 1, line.length());
                continue;
            }

            if (key != null)
                p.put(key, value.toString().trim());
            key = null;

            int colon = line.indexOf(':');
            if (colon > 0) {
                key = line.substring(0, colon).trim();
                value.setLength(0);
                value.append(line, colon + 1, line.length());
            }
        }
        if (key != null)
            p.put(key, value.toString().trim());
    }
}
