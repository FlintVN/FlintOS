package javax.microedition.pki;

import java.io.IOException;

public class CertificateException extends IOException {
    public static final byte BAD_EXTENSIONS = 1;
    public static final byte CERTIFICATE_CHAIN_TOO_LONG = 2;
    public static final byte EXPIRED = 3;
    public static final byte UNAUTHORIZED_INTERMEDIATE_CA = 4;
    public static final byte MISSING_SIGNATURE = 5;
    public static final byte NOT_YET_VALID = 6;
    public static final byte SITENAME_MISMATCH = 7;
    public static final byte UNRECOGNIZED_ISSUER = 8;
    public static final byte UNSUPPORTED_SIGALG = 9;
    public static final byte INAPPROPRIATE_KEY_USAGE = 10;
    public static final byte BROKEN_CHAIN = 11;
    public static final byte ROOT_CA_EXPIRED = 12;
    public static final byte UNSUPPORTED_PUBLIC_KEY_TYPE = 13;
    public static final byte VERIFICATION_FAILED = 14;

    private final Certificate certificate;
    private final byte reason;

    public CertificateException(Certificate certificate, byte status) {
        this(messageForReason(status), certificate, status);
    }

    public CertificateException(String message, Certificate certificate, byte status) {
        super(message);
        if (status < BAD_EXTENSIONS || status > VERIFICATION_FAILED)
            throw new IllegalArgumentException("Invalid certificate error reason: " + status);
        this.certificate = certificate;
        this.reason = status;
    }

    public Certificate getCertificate() {
        return certificate;
    }

    public byte getReason() {
        return reason;
    }

    private static String messageForReason(byte status) {
        return switch (status) {
            case BAD_EXTENSIONS -> "Unrecognized critical certificate extension";
            case CERTIFICATE_CHAIN_TOO_LONG -> "Certificate chain exceeds the allowed length";
            case EXPIRED -> "Certificate expired";
            case UNAUTHORIZED_INTERMEDIATE_CA -> "Unauthorized intermediate certificate authority";
            case MISSING_SIGNATURE -> "Missing certificate signature";
            case NOT_YET_VALID -> "Certificate is not yet valid";
            case SITENAME_MISMATCH -> "Certificate site name does not match";
            case UNRECOGNIZED_ISSUER -> "Unrecognized certificate issuer";
            case UNSUPPORTED_SIGALG -> "Unsupported certificate signature algorithm";
            case INAPPROPRIATE_KEY_USAGE -> "Inappropriate use of the certificate key";
            case BROKEN_CHAIN -> "Certificate chain issuer mismatch";
            case ROOT_CA_EXPIRED -> "Root certificate authority key expired";
            case UNSUPPORTED_PUBLIC_KEY_TYPE -> "Unsupported certificate public key type";
            default -> "Certificate verification failed";
        };
    }
}
