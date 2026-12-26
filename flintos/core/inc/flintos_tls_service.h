#ifndef __FLINTOS_TLS_SERVICE_H
#define __FLINTOS_TLS_SERVICE_H

#include <stddef.h>
#include <stdint.h>

#if __has_include("flintos_conf.h")
#include "flintos_conf.h"
#endif

#ifndef FLINTOS_TLS_CA_PATH
#define FLINTOS_TLS_CA_PATH "/sys/certs/ca.pem"
#endif

#ifndef FLINTOS_TLS_CA_MAX_SIZE
#define FLINTOS_TLS_CA_MAX_SIZE (256u * 1024u)
#endif

#ifndef FLINTOS_TLS_IO_TIMEOUT_MS
#define FLINTOS_TLS_IO_TIMEOUT_MS 15000u
#endif

class TlsSrv {
public:
    static constexpr uint32_t MAX_HOST_LEN = 254;

    enum Result {
        OK = 0,
        ERR_NO_MEM = -1,
        ERR_DNS = -2,
        ERR_CONNECT = -3,
        ERR_TLS_INIT = -4,
        ERR_HANDSHAKE = -5,
        ERR_CERT_VERIFY = -6,
        ERR_SEND = -7,
        ERR_RECV = -8,
        ERR_TIMEOUT = -9,
        ERR_CONN_CLOSED = -10,
        ERR_ABORTED = -11,
        ERR_INVALID_HOST = -12,
    };

    struct Socket;
    struct SessionInfo {
        char protocol[16];
        char cipherSuite[64];
        char subject[256];
        char issuer[256];
        int certVersion;
        char sigAlg[48];
        char serial[96];
        int64_t notBeforeMs;
        int64_t notAfterMs;
    };
    using AbortCallback = bool (*)(void *);

    static void setClockReady(bool ready);
    static void setCaBundle(const char *pem, size_t len);
    static Result open(const char *host, uint16_t port, uint32_t timeout, AbortCallback abort, void *abortArg, Socket **socket, const char **what);
    static int read(Socket *socket, uint8_t *buf, size_t len);
    static Result write(Socket *socket, const uint8_t *buf, size_t len);
    static void getSessionInfo(Socket *socket, SessionInfo *info);

    static void close(Socket *socket, bool notifyPeer = true);
    static const char *errorMessage(int err);
};

#endif
