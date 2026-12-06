package javax.microedition.io;

import java.io.*;

public class Connector {
    public final static int READ = 1;
    public final static int WRITE = 2;
    public final static int READ_WRITE = (READ | WRITE);

    private Connector() {

    }

    public static Connection open(String name) throws IOException {
        return open(name, READ_WRITE);
    }

    public static Connection open(String name, int mode) throws IOException {
        return open(name, mode, false);
    }

    public static Connection open(String name, int mode, boolean timeouts) throws IOException {
        if (mode != READ && mode != WRITE && mode != READ_WRITE)
            throw new IllegalArgumentException();

        if (name == null)
            throw new IllegalArgumentException();

        int colon = name.indexOf(':');

        if (colon < 1)
            throw new IllegalArgumentException();

        String protocol = name.substring(0, colon);
        char[] chars = protocol.toCharArray();
        for (int i = 0; i < chars.length; ++i) {
            char c = chars[i];
            if (('A' <= c && c <= 'Z') || ('a' <= c && c <= 'z') || ((i > 0) && (('0' <= c && c <= '9') || c == '+' || c == '-' || c == '.')))
                continue;
            throw new IllegalArgumentException("Invalid protocol name");
        }

        ConnectionHandler handler = ConnectionHandler.forProtocol(protocol);
        return handler.open(name, mode, timeouts);
    }

    public static DataInputStream openDataInputStream(String name) throws IOException {
        InputConnection con = null;
        try {
            con = (InputConnection)Connector.open(name, Connector.READ);
        }
        catch (ClassCastException e) {
            throw new IOException();
        }

        try {
            return con.openDataInputStream();
        }
        finally {
            con.close();
        }
    }

    public static DataOutputStream openDataOutputStream(String name) throws IOException {
        OutputConnection con = null;
        try {
            con = (OutputConnection)Connector.open(name, Connector.WRITE);
        }
        catch (ClassCastException e) {
            throw new IOException();
        }

        try {
            return con.openDataOutputStream();
        }
        finally {
            con.close();
        }
    }

    public static InputStream openInputStream(String name) throws IOException {
        return openDataInputStream(name);
    }

    public static OutputStream openOutputStream(String name) throws IOException {
        return openDataOutputStream(name);
    }
}
