package javax.microedition.io;

import java.io.DataOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import javax.microedition.pki.Certificate;
import flint.net.www.protocol.https.HttpsURLConnection;
import flint.net.www.protocol.https.HttpsURLConnection.SessionInfo;

final class HttpsConnectionImpl extends HttpConnectionImpl implements HttpsConnection {
    private final HttpsURLConnection https;
    private final int mode;
    private final Object transportState = new Object();
    private boolean openingOutput;
    private boolean closed;
    private volatile boolean aborted;
    private boolean inputOpened;
    private OutputStream requestOutput;
    private volatile boolean requestStarted;
    private int openStreams;

    HttpsConnectionImpl(HttpsURLConnection https, int mode) {
        super(https);
        this.mode = mode;
        this.https = https;
        https.enableSessionInfo();
    }

    @Override
    void beforeResponse() throws IOException {
        super.beforeResponse();
        if (requestOutput != null) {
            requestOutput.close();
            ensureOpen();
        }
        requestStarted = true;
    }

    @Override
    public synchronized SecurityInfo getSecurityInfo() throws IOException {
        beforeResponse();
        return new MidpSecurityInfo(https.getSessionInfo());
    }

    @Override
    boolean isClosed() {
        return closed || aborted;
    }

    @Override
    public synchronized void setRequestMethod(String method) throws IOException {
        ensureOpen();
        if (requestOutput == null || requestStarted)
            super.setRequestMethod(method);
    }

    @Override
    public synchronized void setRequestProperty(String key, String value) throws IOException {
        ensureOpen();
        if (requestOutput == null || requestStarted)
            super.setRequestProperty(key, value);
    }

    private synchronized void streamClosed() {
        if (--openStreams == 0 && closed && !aborted)
            https.disconnect();
    }

    private void abortTransport() {
        synchronized (transportState) {
            aborted = true;
            // FlintJDK holds its connection lock during the first output open.
            if (openingOutput)
                return;
        }
        https.disconnect();
    }

    private OutputStream startRequestBody() throws IOException {
        synchronized (transportState) {
            if (aborted)
                throw new InterruptedIOException("HTTPS stream closed during I/O");
            openingOutput = true;
            requestStarted = true;
        }

        try {
            return https.getOutputStream();
        }
        finally {
            boolean disconnect;
            synchronized (transportState) {
                openingOutput = false;
                disconnect = aborted;
            }
            if (disconnect)
                https.disconnect();
        }
    }

    private final class StreamState {
        private boolean closed;
        private boolean active;
        private boolean interrupted;

        synchronized void begin() throws IOException {
            if (closed || aborted)
                throw new IOException("Stream is closed");
            if (active)
                throw new IOException("Stream I/O is already in progress");
            active = true;
        }

        synchronized void finish() throws InterruptedIOException {
            active = false;
            if (interrupted || aborted)
                throw new InterruptedIOException("HTTPS stream closed during I/O");
        }

        synchronized boolean markClosed() {
            if (closed)
                return false;
            closed = true;
            interrupted = active;
            return true;
        }

        synchronized boolean hasInterruptedOperation() {
            return interrupted;
        }
    }

    @Override
    public synchronized InputStream openInputStream() throws IOException {
        ensureOpen();
        if (mode == Connector.WRITE || inputOpened)
            throw new IOException("Input stream unavailable");

        beforeResponse();
        InputStream stream = https.getInputStream();
        inputOpened = true;
        openStreams++;
        return new FilterInputStream(stream) {
            private final StreamState state = new StreamState();

            @Override
            public int read() throws IOException {
                state.begin();
                try {
                    return super.read();
                }
                finally {
                    state.finish();
                }
            }

            @Override
            public int read(byte[] data, int offset, int length) throws IOException {
                state.begin();
                try {
                    return super.read(data, offset, length);
                }
                finally {
                    state.finish();
                }
            }

            @Override
            public long skip(long count) throws IOException {
                state.begin();
                try {
                    return super.skip(count);
                }
                finally {
                    state.finish();
                }
            }

            @Override
            public int available() throws IOException {
                state.begin();
                try {
                    return super.available();
                }
                finally {
                    state.finish();
                }
            }

            @Override
            public void close() throws IOException {
                if (!state.markClosed())
                    return;
                try {
                    if (state.hasInterruptedOperation())
                        abortTransport();
                    else if (!aborted)
                        super.close();
                }
                finally {
                    streamClosed();
                }
            }
        };
    }

    @Override
    public synchronized OutputStream openOutputStream() throws IOException {
        ensureOpen();
        if (mode == Connector.READ || requestOutput != null)
            throw new IOException("Output stream unavailable");

        try {
            String contentLength = https.getRequestProperty("Content-Length");
            if (contentLength == null)
                https.setChunkedStreamingMode(0);
            else
                https.setFixedLengthStreamingMode(Long.parseLong(contentLength.trim()));
        }
        catch (IllegalArgumentException | IllegalStateException e) {
            throw new IOException(e.getMessage());
        }

        openStreams++;
        requestOutput = new OutputStream() {
            private final StreamState state = new StreamState();
            private OutputStream stream;

            private OutputStream requestStream() throws IOException {
                if (stream == null)
                    stream = startRequestBody();
                if (aborted)
                    throw new InterruptedIOException("HTTPS stream closed during I/O");
                return stream;
            }

            @Override
            public void write(int value) throws IOException {
                state.begin();
                try {
                    requestStream().write(value);
                }
                finally {
                    state.finish();
                }
            }

            @Override
            public void write(byte[] data, int offset, int length) throws IOException {
                if (offset < 0 || length < 0 || offset > data.length - length)
                    throw new IndexOutOfBoundsException();
                state.begin();
                try {
                    if (length != 0)
                        requestStream().write(data, offset, length);
                }
                finally {
                    state.finish();
                }
            }

            @Override
            public void flush() throws IOException {
                state.begin();
                try {
                    requestStream().flush();
                }
                finally {
                    state.finish();
                }
            }

            @Override
            public void close() throws IOException {
                if (!state.markClosed())
                    return;
                try {
                    if (state.hasInterruptedOperation())
                        abortTransport();
                    else if (!aborted)
                        requestStream().close();
                }
                catch (IOException e) {
                    if (!aborted)
                        abortTransport();
                    throw e;
                }
                finally {
                    streamClosed();
                }
            }
        };
        return requestOutput;
    }

    @Override
    public DataOutputStream openDataOutputStream() throws IOException {
        OutputStream stream = openOutputStream();
        return new DataOutputStream(stream) {
            @Override
            public void close() throws IOException {
                // FilterOutputStream.close() would wait on the DataOutputStream's write lock.
                stream.close();
            }
        };
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            if (openStreams == 0 && !aborted)
                https.disconnect();
        }
    }

    private static final class MidpSecurityInfo implements SecurityInfo, Certificate {
        private final SessionInfo session;

        MidpSecurityInfo(SessionInfo session) {
            this.session = session;
        }

        @Override
        public Certificate getServerCertificate() {
            return this;
        }

        @Override
        public String getProtocolName() {
            return "TLS";
        }

        @Override
        public String getProtocolVersion() {
            return session.protocolVersion;
        }

        @Override
        public String getCipherSuite() {
            return session.cipherSuite;
        }

        @Override
        public String getSubject() {
            return session.subject;
        }

        @Override
        public String getIssuer() {
            return session.issuer;
        }

        @Override
        public String getType() {
            return "X.509";
        }

        @Override
        public String getVersion() {
            return session.certificateVersion;
        }

        @Override
        public String getSigAlgName() {
            switch (session.signatureAlgorithm) {
                case "1.2.840.113549.1.1.5":
                    return "SHA1withRSA";
                case "1.2.840.113549.1.1.10":
                    return "RSASSA-PSS";
                case "1.2.840.113549.1.1.11":
                    return "SHA256withRSA";
                case "1.2.840.113549.1.1.12":
                    return "SHA384withRSA";
                case "1.2.840.113549.1.1.13":
                    return "SHA512withRSA";
                case "1.2.840.10045.4.3.2":
                    return "SHA256withECDSA";
                case "1.2.840.10045.4.3.3":
                    return "SHA384withECDSA";
                case "1.2.840.10045.4.3.4":
                    return "SHA512withECDSA";
                case "1.3.101.112":
                    return "Ed25519";
                case "1.3.101.113":
                    return "Ed448";
                default:
                    return session.signatureAlgorithm;
            }
        }

        @Override
        public String getSerialNumber() {
            return session.serialNumber;
        }

        @Override
        public long getNotBefore() {
            return session.notBefore;
        }

        @Override
        public long getNotAfter() {
            return session.notAfter;
        }
    }
}
