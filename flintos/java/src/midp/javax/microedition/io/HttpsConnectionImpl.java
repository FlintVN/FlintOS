package javax.microedition.io;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import javax.microedition.pki.Certificate;
import flint.net.www.protocol.https.HttpsURLConnection;
import flint.net.www.protocol.https.HttpsURLConnection.SessionInfo;

final class HttpsConnectionImpl extends HttpConnectionImpl implements HttpsConnection {
    private final HttpsURLConnection https;
    private final int mode;
    private boolean closed;
    private boolean inputOpened;
    private boolean outputOpened;
    private int openStreams;

    HttpsConnectionImpl(HttpsURLConnection https, int mode) {
        super(https);
        this.mode = mode;
        this.https = https;
        https.enableSessionInfo();
    }

    @Override
    public synchronized SecurityInfo getSecurityInfo() throws IOException {
        ensureOpen();
        return new MidpSecurityInfo(https.getSessionInfo());
    }

    @Override
    boolean isClosed() {
        return closed;
    }

    private synchronized void streamClosed() {
        if (--openStreams == 0 && closed)
            https.disconnect();
    }

    @Override
    public synchronized InputStream openInputStream() throws IOException {
        ensureOpen();
        if (mode == Connector.WRITE || inputOpened)
            throw new IOException("Input stream unavailable");

        InputStream stream = https.getInputStream();
        inputOpened = true;
        openStreams++;
        return new FilterInputStream(stream) {
            private boolean released;

            @Override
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

    @Override
    public synchronized OutputStream openOutputStream() throws IOException {
        ensureOpen();
        if (mode == Connector.READ || outputOpened)
            throw new IOException("Output stream unavailable");

        OutputStream stream = https.getOutputStream();
        outputOpened = true;
        openStreams++;
        return new OutputStream() {
            private boolean released;

            private void ensureWritable() throws IOException {
                if (released)
                    throw new IOException("Output stream is closed");
            }

            @Override
            public synchronized void write(int value) throws IOException {
                ensureWritable();
                stream.write(value);
            }

            @Override
            public synchronized void write(byte[] data, int offset, int length) throws IOException {
                ensureWritable();
                stream.write(data, offset, length);
            }

            @Override
            public synchronized void flush() throws IOException {
                ensureWritable();
                stream.flush();
            }

            @Override
            public synchronized void close() throws IOException {
                if (released)
                    return;
                released = true;
                try {
                    stream.close();
                    // The HTTP implementation buffers request data until response processing.
                    https.getResponseCode();
                }
                finally {
                    streamClosed();
                }
            }
        };
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            if (openStreams == 0)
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
