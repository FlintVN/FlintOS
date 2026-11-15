package javax.wireless.messaging;

import java.io.*;

public interface MessageConnection extends javax.microedition.io.Connection {
    public static final String TEXT_MESSAGE = "text";

    public static final String BINARY_MESSAGE = "binary";

    public static final String MULTIPART_MESSAGE = "multipart";

    public Message newMessage(String type);

    public Message newMessage(String type, String address);

    public void send(Message msg) throws java.io.IOException, java.io.InterruptedIOException;

    public Message receive() throws java.io.IOException, java.io.InterruptedIOException;

    public void setMessageListener(MessageListener l) throws IOException;

    public int numberOfSegments(Message msg);
}
