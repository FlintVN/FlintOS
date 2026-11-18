package javax.microedition.io;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.URL;
import java.net.HttpURLConnection;

class HttpConnectionImpl implements HttpConnection {
    private final HttpURLConnection conn;

    HttpConnectionImpl(HttpURLConnection conn) {
        this.conn = conn;
    }

    boolean isClosed() {
        return false;
    }

    final void ensureOpen() throws IOException {
        if (isClosed())
            throw new IOException("Connection is closed");
    }

    public synchronized String getType() {
        return isClosed() ? null : conn.getContentType();
    }

    public synchronized String getEncoding() {
        return isClosed() ? null : conn.getContentEncoding();
    }

    public synchronized long getLength() {
        return isClosed() ? -1 : conn.getContentLengthLong();
    }

    public String getURL() {
        return conn.getURL().toString();
    }

    public String getProtocol() {
        return conn.getURL().getProtocol();
    }

    public String getHost() {
        return conn.getURL().getHost();
    }

    public String getFile() {
        return conn.getURL().getPath();
    }

    public String getRef() {
        return conn.getURL().getRef();
    }

    public String getQuery() {
        return conn.getURL().getQuery();
    }

    public int getPort() {
        URL url = conn.getURL();
        int port = url.getPort();
        return port != -1 ? port : url.getDefaultPort();
    }

    public String getRequestMethod() {
        return conn.getRequestMethod();
    }

    public synchronized void setRequestMethod(String method) throws IOException {
        ensureOpen();
        if (!HttpConnection.GET.equals(method) && !HttpConnection.POST.equals(method) && !HttpConnection.HEAD.equals(method))
            throw new IOException("Unsupported method: " + method);
        conn.setRequestMethod(method);
    }

    public String getRequestProperty(String key) {
        return conn.getRequestProperty(key);
    }

    public synchronized void setRequestProperty(String key, String value) throws IOException {
        ensureOpen();
        try {
            conn.setRequestProperty(key, value);
        }
        catch (IllegalStateException e) {
            throw new IOException(e.getMessage());
        }
    }

    public synchronized int getResponseCode() throws IOException {
        ensureOpen();
        return conn.getResponseCode();
    }

    public synchronized String getResponseMessage() throws IOException {
        ensureOpen();
        return conn.getResponseMessage();
    }

    public synchronized long getExpiration() throws IOException {
        ensureOpen();
        return conn.getExpiration();
    }

    public synchronized long getDate() throws IOException {
        ensureOpen();
        return conn.getDate();
    }

    public synchronized long getLastModified() throws IOException {
        ensureOpen();
        return conn.getLastModified();
    }

    public synchronized String getHeaderField(String name) throws IOException {
        ensureOpen();
        return conn.getHeaderField(name);
    }

    public synchronized int getHeaderFieldInt(String name, int def) throws IOException {
        ensureOpen();
        return conn.getHeaderFieldInt(name, def);
    }

    public synchronized long getHeaderFieldDate(String name, long def) throws IOException {
        ensureOpen();
        return conn.getHeaderFieldDate(name, def);
    }

    public synchronized String getHeaderField(int n) throws IOException {
        ensureOpen();
        return conn.getHeaderField(n + 1);
    }

    public synchronized String getHeaderFieldKey(int n) throws IOException {
        ensureOpen();
        return conn.getHeaderFieldKey(n + 1);
    }

    public InputStream openInputStream() throws IOException {
        return conn.getInputStream();
    }

    public DataInputStream openDataInputStream() throws IOException {
        return new DataInputStream(openInputStream());
    }

    public OutputStream openOutputStream() throws IOException {
        try {
            conn.setDoOutput(true);
        }
        catch (IllegalStateException e) {
            throw new IOException(e.getMessage());
        }
        return conn.getOutputStream();
    }

    public DataOutputStream openDataOutputStream() throws IOException {
        return new DataOutputStream(openOutputStream());
    }

    public void close() throws IOException {
        conn.disconnect();
    }
}
