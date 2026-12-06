package javax.microedition.io;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;
import flint.net.www.protocol.https.HttpsURLConnection;

abstract class ConnectionHandler {
    private static final int HTTP_TIMEOUT_MS = 30_000;

    private static final ConnectionHandler SOCKET = new ConnectionHandler() {
        @Override
        Connection open(String name, int mode, boolean timeouts) throws IOException {
            String[] hp = parseHostPort(name, true);
            if (hp[0] == null)
                throw new IllegalArgumentException("socket:// requires a host");

            Socket socket = new Socket(hp[0], parsePort(hp[1]));
            return new SocketConnectionImpl(socket);
        }
    };

    private static final ConnectionHandler SERVER_SOCKET = new ConnectionHandler() {
        @Override
        Connection open(String name, int mode, boolean timeouts) throws IOException {
            String[] hp = parseHostPort(name, true);
            ServerSocket server = new ServerSocket(parsePort(hp[1]));
            return new ServerSocketConnectionImpl(server);
        }
    };

    private static final ConnectionHandler DATAGRAM = new ConnectionHandler() {
        @Override
        Connection open(String name, int mode, boolean timeouts) throws IOException {
            String[] hp = parseHostPort(name, false);
            String host = hp[0];
            int port = (hp[1] != null) ? parsePort(hp[1]) : 0;
            if (host == null) {
                DatagramSocket socket = new DatagramSocket(port);
                return new DatagramConnectionImpl(socket, null, 0);
            }
            else {
                DatagramSocket socket = new DatagramSocket();
                return new DatagramConnectionImpl(socket, host, port);
            }
        }
    };

    private static final ConnectionHandler HTTP = new ConnectionHandler() {
        @Override
        Connection open(String name, int mode, boolean timeouts) throws IOException {
            URLConnection connection = parseUrl(name).openConnection();
            if (!(connection instanceof HttpURLConnection))
                throw new ConnectionNotFoundException("Unsupported URL handler for http");

            HttpURLConnection http = (HttpURLConnection)connection;
            http.setDoInput(mode != Connector.WRITE);
            configureHttp(http, timeouts);
            return new HttpConnectionImpl(http);
        }
    };

    private static final ConnectionHandler HTTPS = new ConnectionHandler() {
        @Override
        Connection open(String name, int mode, boolean timeouts) throws IOException {
            URL url = parseUrl(name);
            String host = url.getHost();
            if (host == null || host.isEmpty())
                throw new IllegalArgumentException("Missing HTTPS host");

            int port = url.getPort();
            // URL uses -1 both for an omitted port and for a literal -1.
            if (port < -1 || port == 0 || port > 65535 || (port == -1 && hasPortNumber(url.getAuthority())))
                throw new IllegalArgumentException("Invalid HTTPS port: " + port);

            URLConnection connection = url.openConnection();
            if (!(connection instanceof HttpsURLConnection))
                throw new ConnectionNotFoundException("Unsupported URL handler for https");

            HttpsURLConnection https = (HttpsURLConnection)connection;
            https.setDoOutput(mode != Connector.READ);
            configureHttp(https, timeouts);
            return new HttpsConnectionImpl(https, mode);
        }
    };

    private ConnectionHandler() {
    }

    abstract Connection open(String name, int mode, boolean timeouts) throws IOException;

    static ConnectionHandler forProtocol(String protocol) throws ConnectionNotFoundException {
        return switch (protocol) {
            case "socket" -> SOCKET;
            case "serversocket" -> SERVER_SOCKET;
            case "datagram" -> DATAGRAM;
            case "http" -> HTTP;
            case "https" -> HTTPS;
            default -> throw new ConnectionNotFoundException("Unsupported protocol: " + protocol);
        };
    }

    private static URL parseUrl(String name) {
        try {
            return new URL(name);
        }
        catch (MalformedURLException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
    }

    private static boolean hasPortNumber(String authority) {
        if (authority == null)
            return false;
        int separator = authority.lastIndexOf(':');
        return separator > Math.max(authority.lastIndexOf('@'), authority.lastIndexOf(']'))
            && separator < authority.length() - 1;
    }

    private static void configureHttp(HttpURLConnection connection, boolean timeouts) {
        connection.setInstanceFollowRedirects(true);
        if (timeouts) {
            connection.setConnectTimeout(HTTP_TIMEOUT_MS);
            connection.setReadTimeout(HTTP_TIMEOUT_MS);
        }
    }

    private static String[] parseHostPort(String name, boolean portRequired) {
        String target = name.substring(name.indexOf(':') + 1);
        if (!target.startsWith("//"))
            throw new IllegalArgumentException("Malformed connection string: " + target);

        String hostPort = target.substring(2);

        int semi = hostPort.indexOf(';');
        if (semi >= 0)
            hostPort = hostPort.substring(0, semi);

        int colon = hostPort.lastIndexOf(':');
        String host;
        String port;

        if (colon < 0) {
            if (portRequired)
                throw new IllegalArgumentException("Missing port in: " + target);
            host = hostPort;
            port = null;
        }
        else {
            host = hostPort.substring(0, colon);
            port = hostPort.substring(colon + 1);
        }

        if (host.isEmpty())
            host = null;

        return new String[] { host, port };
    }

    private static int parsePort(String portStr) {
        try {
            int port = Integer.parseInt(portStr);
            if (port < 0 || port > 65535)
                throw new IllegalArgumentException("Port out of range: " + port);
            return port;
        }
        catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid port: " + portStr);
        }
    }
}
