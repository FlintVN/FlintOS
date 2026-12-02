package javax.microedition.io;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;

abstract class HttpsConnectionImpl extends HttpConnectionImpl implements HttpsConnection {
    private final int mode;
    private boolean closed;
    private boolean inputOpened;
    private boolean outputOpened;
    private int openStreams;

    HttpsConnectionImpl(HttpURLConnection conn, int mode) {
        super(conn);
        this.mode = mode;
    }

    boolean isClosed() {
        return closed;
    }

    private synchronized void streamClosed() {
        if (--openStreams == 0 && closed)
            conn.disconnect();
    }

    public synchronized InputStream openInputStream() throws IOException {
        ensureOpen();
        if (mode == Connector.WRITE || inputOpened)
            throw new IOException("Input stream unavailable");

        InputStream stream = conn.getInputStream();
        inputOpened = true;
        openStreams++;
        return new FilterInputStream(stream) {
            private boolean released;

            public synchronized void close() throws IOException {
                if (released)
                    return;
                released = true;
                try {
                    super.close();
                }
                finally {
                    streamClosed();
                }
            }
        };
    }

    public synchronized OutputStream openOutputStream() throws IOException {
        ensureOpen();
        if (mode == Connector.READ || outputOpened)
            throw new IOException("Output stream unavailable");

        OutputStream stream = conn.getOutputStream();
        outputOpened = true;
        openStreams++;
        return new OutputStream() {
            private boolean released;

            private void ensureWritable() throws IOException {
                if (released)
                    throw new IOException("Output stream is closed");
            }

            public synchronized void write(int value) throws IOException {
                ensureWritable();
                stream.write(value);
            }

            public synchronized void write(byte[] data, int offset, int length) throws IOException {
                ensureWritable();
                stream.write(data, offset, length);
            }

            public synchronized void flush() throws IOException {
                ensureWritable();
                stream.flush();
            }

            public synchronized void close() throws IOException {
                if (released)
                    return;
                released = true;
                try {
                    stream.close();
                    conn.getResponseCode();
                }
                finally {
                    streamClosed();
                }
            }
        };
    }

    public synchronized void close() {
        if (!closed) {
            closed = true;
            if (openStreams == 0)
                conn.disconnect();
        }
    }
}
