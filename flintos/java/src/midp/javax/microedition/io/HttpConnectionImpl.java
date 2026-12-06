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
        try {
            beforeResponse();
            return conn.getContentType();
        }
        catch (IOException e) {
            return null;
        }
    }

    public synchronized String getEncoding() {
        try {
            beforeResponse();
            return conn.getContentEncoding();
        }
        catch (IOException e) {
            return null;
        }
    }

    public synchronized long getLength() {
        try {
            beforeResponse();
            return conn.getContentLengthLong();
        }
        catch (IOException e) {
            return -1;
        }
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

    void beforeResponse() throws IOException {
        ensureOpen();
    }

    public synchronized int getResponseCode() throws IOException {
        beforeResponse();
        return conn.getResponseCode();
    }

    public synchronized String getResponseMessage() throws IOException {
        beforeResponse();
        return conn.getResponseMessage();
    }

    public synchronized long getExpiration() throws IOException {
        return getHeaderFieldDate("expires", 0);
    }

    public synchronized long getDate() throws IOException {
        return getHeaderFieldDate("date", 0);
    }

    public synchronized long getLastModified() throws IOException {
        return getHeaderFieldDate("last-modified", 0);
    }

    public synchronized String getHeaderField(String name) throws IOException {
        getResponseCode();
        return conn.getHeaderField(name);
    }

    public synchronized int getHeaderFieldInt(String name, int def) throws IOException {
        getResponseCode();
        return conn.getHeaderFieldInt(name, def);
    }

    public synchronized long getHeaderFieldDate(String name, long def) throws IOException {
        return HttpDate.parse(getHeaderField(name), def);
    }

    public synchronized String getHeaderField(int n) throws IOException {
        getResponseCode();
        return conn.getHeaderField(n + 1);
    }

    public synchronized String getHeaderFieldKey(int n) throws IOException {
        getResponseCode();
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
