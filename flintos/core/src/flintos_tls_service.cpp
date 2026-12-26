
#include <atomic>
#include <mutex>
#include <new>
#include <stdio.h>
#include <string.h>

#include "flint_mutex.h"
#include "flint_system_api.h"
#include "flintos_tls_service.h"

#include "flintos_mbedtls_symbols.h"
extern "C" {
#include "mbedtls/net_sockets.h"
#include "mbedtls/oid.h"
#include "mbedtls/platform_time.h"
#include "mbedtls/platform.h"
#include "mbedtls/ssl.h"
#include "mbedtls/x509_crt.h"
#include "psa/crypto.h"
}

namespace Net = FlintAPI::Socket;
namespace System = FlintAPI::System;
namespace Thread = FlintAPI::Thread;

struct TlsPeerIp {
    uint32_t bytes[4];
    size_t len;
};

struct CaBundle {
    const uint8_t *data;
    size_t length;
    uint32_t count;

    static uint16_t read16(const uint8_t *p) {
        return p[0] | (uint16_t)p[1] << 8;
    }

    static uint32_t read32(const uint8_t *p) {
        return read16(p) | (uint32_t)read16(p + 2) << 16;
    }

    struct Entry {
        const uint8_t *der;
        size_t length;
        const uint8_t *name;
        size_t nameLen;

        int compare(const uint8_t *other, size_t len) const {
            int cmp = memcmp(name, other, nameLen < len ? nameLen : len);
            return cmp != 0 ? cmp : (nameLen > len) - (nameLen < len);
        }
    };

    bool get(uint32_t i, Entry &entry) const {
        const uint8_t *p = data + 8 + i * 8;
        size_t start = read32(p);
        size_t end = i + 1 < count ? read32(p + 8) : length;
        size_t offset = read16(p + 4);
        size_t len = read16(p + 6);
        if (start < 8 + count * 8 || end > length || start >= end || !len || offset + len > end - start)
            return false;
        entry = {data + start, end - start, data + start + offset, len};
        return true;
    }

    bool valid() {
        if (data == NULL || length < 16 || length > FLINTOS_TLS_CA_MAX_SIZE || memcmp(data, "FCA1", 4))
            return false;
        count = read32(data + 4);
        if (!count || count > (length - 8) / 8 || read32(data + 8) != 8 + count * 8)
            return false;
        Entry prev = {};
        for (uint32_t i = 0; i < count; ++i) {
            Entry cur;
            if (!get(i, cur) || (i && prev.compare(cur.name, cur.nameLen) > 0))
                return false;
            prev = cur;
        }
        return true;
    }
};

static int findTrustedCa(void *ctx, const mbedtls_x509_crt *child, mbedtls_x509_crt **candidates) {
    *candidates = NULL;
    const CaBundle &bundle = *(const CaBundle *)ctx;
    const auto &issuer = child->issuer_raw;
    uint32_t first = 0, last = bundle.count;
    CaBundle::Entry entry;
    while (first < last) {
        uint32_t mid = first + (last - first) / 2;
        if (!bundle.get(mid, entry))
            return MBEDTLS_ERR_X509_INVALID_FORMAT;
        if (entry.compare(issuer.p, issuer.len) < 0)
            first = mid + 1;
        else
            last = mid;
    }
    for (uint32_t i = first; i < bundle.count; ++i) {
        if (!bundle.get(i, entry))
            return MBEDTLS_ERR_X509_INVALID_FORMAT;
        if (entry.compare(issuer.p, issuer.len) != 0)
            break;
        if (*candidates == NULL) {
            *candidates = (mbedtls_x509_crt *)mbedtls_calloc(1, sizeof(mbedtls_x509_crt));
            if (*candidates == NULL)
                return MBEDTLS_ERR_X509_ALLOC_FAILED;
            mbedtls_x509_crt_init(*candidates);
        }
        int result = mbedtls_x509_crt_parse_der(*candidates, entry.der, entry.length);
        if (result != 0)
            return result;
    }
    return 0;
}

struct TlsSrv::Socket {
    mbedtls_ssl_context ssl;
    mbedtls_ssl_config config;
    CaBundle ca;
    FMutex lock;
    TlsPeerIp peerIp;
    Net::SockHandle fd = NULL;
    bool handshaken = false;
    bool closed = false;
};

static std::atomic<bool> clockReady{true};
static FMutex cryptoLock;

static constexpr uint32_t TIME_SYNC_POLL_MS = 50;
static constexpr uint32_t POLL_MS = 2;
static constexpr uint32_t IO_TIMEOUT_MS = FLINTOS_TLS_IO_TIMEOUT_MS != 0 ? FLINTOS_TLS_IO_TIMEOUT_MS : 10000u;
static constexpr uint32_t CLOSE_TIMEOUT_MS = 1000;

#if defined(MBEDTLS_PLATFORM_MS_TIME_ALT)
extern "C" mbedtls_ms_time_t mbedtls_ms_time(void) {
    return (mbedtls_ms_time_t)System::getTimeMillis();
}
#endif

#if defined(MBEDTLS_PSA_DRIVER_GET_ENTROPY)
extern "C" int mbedtls_platform_get_entropy(psa_driver_get_entropy_flags_t flags, size_t *estimateBits, unsigned char *output, size_t len) {
    *estimateBits = 0;
    if (flags != PSA_DRIVER_GET_ENTROPY_FLAGS_NONE)
        return PSA_ERROR_NOT_SUPPORTED;
    if (len > SIZE_MAX / 8)
        return PSA_ERROR_INVALID_ARGUMENT;
    size_t remaining = len;
    while (remaining > 0) {
        uint32_t word = System::rand();
        size_t count = remaining < sizeof(word) ? remaining : sizeof(word);
        memcpy(output, &word, count);
        output += count;
        remaining -= count;
    }
    *estimateBits = len * 8;
    return PSA_SUCCESS;
}
#endif

void TlsSrv::setClockReady(bool ready) {
    clockReady.store(ready, std::memory_order_release);
}

static bool getSocketAddress(Net::SockAddrInfo entry, uint16_t port, Net::SockAddr *address) {
    *address = {};
    address->port = port;
    switch (Net::getAddrFamily(entry)) {
        case Net::NET_INET4: {
            uint32_t ip = Net::getIPv4Addr(entry);
            address->addr[10] = 0xFF;
            address->addr[11] = 0xFF;
            address->addr[12] = (uint8_t)(ip >> 24);
            address->addr[13] = (uint8_t)(ip >> 16);
            address->addr[14] = (uint8_t)(ip >> 8);
            address->addr[15] = (uint8_t)ip;
            return true;
        }
        case Net::NET_INET6:
            Net::getIPv6Addr(entry, address->addr, &address->scopeId);
            return true;
        default:
            return false;
    }
}

static TlsSrv::Result checkOpenDeadline(int64_t deadline, TlsSrv::AbortCallback abort, void *arg) {
    if (abort != NULL && abort(arg))
        return TlsSrv::ERR_ABORTED;
    if (System::getTimeMillis() >= deadline)
        return TlsSrv::ERR_TIMEOUT;
    return TlsSrv::OK;
}

static TlsSrv::Result connectSocket(TlsSrv::Socket *socket, const char *host, uint16_t port, int64_t deadline, TlsSrv::AbortCallback abort, void *arg) {
    char service[6];
    snprintf(service, sizeof(service), "%u", (unsigned)port);

    Net::SockAddrInfo addresses = Net::getAddrInfo(host, service);
    TlsSrv::Result result = checkOpenDeadline(deadline, abort, arg);
    if (result == TlsSrv::OK && addresses == NULL)
        return TlsSrv::ERR_DNS;

    for (Net::SockAddrInfo entry = addresses; entry != NULL && result == TlsSrv::OK;
         entry = Net::nextAddrInfo(entry)) {
        Net::SockAddr address;
        if (!getSocketAddress(entry, port, &address))
            continue;
        Net::SockHandle fd = Net::socket(true);
        if (fd == NULL)
            continue;

        Net::SockError status = Net::connect(fd, &address);
        while (status == Net::SOCK_INPROGRESS && result == TlsSrv::OK) {
            bool connected = false;
            if (Net::isConnected(fd, &connected) != Net::SOCK_OK)
                status = Net::SOCK_ERR;
            else if (connected)
                status = Net::SOCK_OK;
            else
                Thread::sleep(POLL_MS);
            result = checkOpenDeadline(deadline, abort, arg);
        }
        if (status == Net::SOCK_OK && result == TlsSrv::OK) {
            socket->fd = fd;
            break;
        }
        Net::close(fd);
        result = checkOpenDeadline(deadline, abort, arg);
    }
    if (addresses != NULL)
        Net::freeAddrInfo(addresses);
    if (result == TlsSrv::OK && socket->fd == NULL)
        return TlsSrv::ERR_CONNECT;
    return result;
}

static int bioSend(void *arg, const unsigned char *buf, size_t len) {
    TlsSrv::Socket *socket = (TlsSrv::Socket *)arg;
    int32_t sent = 0;
    Net::SockError status = Net::send(socket->fd, (uint8_t *)buf, (uint32_t)len, &sent);
    if (status == Net::SOCK_OK && sent > 0)
        return sent;
    if (status == Net::SOCK_ERR || status == Net::SOCK_CLOSED)
        return MBEDTLS_ERR_NET_SEND_FAILED;
    return MBEDTLS_ERR_SSL_WANT_WRITE;
}

static int bioRecv(void *arg, unsigned char *buf, size_t len) {
    TlsSrv::Socket *socket = (TlsSrv::Socket *)arg;
    int32_t received = 0;
    Net::SockError status = Net::recv(socket->fd, buf, (uint32_t)len, &received);
    if (status == Net::SOCK_OK && received > 0)
        return received;
    if (status == Net::SOCK_CLOSED)
        return 0;
    if (status == Net::SOCK_ERR)
        return MBEDTLS_ERR_NET_RECV_FAILED;
    return MBEDTLS_ERR_SSL_WANT_READ;
}

static bool wantsIO(int result) {
    return result == MBEDTLS_ERR_SSL_WANT_READ || result == MBEDTLS_ERR_SSL_WANT_WRITE;
}

static bool preparePeer(const char *host, TlsPeerIp *ip, char *dnsName) {
    size_t len = strlen(host);
    if (len == 0 || len > TlsSrv::MAX_HOST_LEN)
        return false;

    bool absolute = host[len - 1] == '.';
    if (absolute)
        --len;
    if (len == 0 || len >= TlsSrv::MAX_HOST_LEN)
        return false;

    memcpy(dnsName, host, len);
    dnsName[len] = '\0';
    ip->len = mbedtls_x509_crt_parse_cn_inet_pton(dnsName, ip->bytes);
    if (ip->len != 0)
        return !absolute;

    size_t labelLen = 0;
    for (size_t i = 0; i < len; ++i) {
        char c = dnsName[i];
        if (c == '.') {
            if (labelLen == 0 || dnsName[i - 1] == '-')
                return false;
            labelLen = 0;
            continue;
        }
        bool alphaNumeric = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
        if (!alphaNumeric && (c != '-' || labelLen == 0))
            return false;
        if (++labelLen > 63)
            return false;
    }
    return labelLen != 0 && dnsName[len - 1] != '-';
}

static int verifyPeerName(void *arg, mbedtls_x509_crt *cert, int depth, uint32_t *flags) {
    if (depth != 0 || *flags != 0)
        return 0;

    const TlsPeerIp *ip = (const TlsPeerIp *)arg;
    bool isIp = ip->len != 0;
    int tag = MBEDTLS_ASN1_CONTEXT_SPECIFIC |
              (isIp ? MBEDTLS_X509_SAN_IP_ADDRESS : MBEDTLS_X509_SAN_DNS_NAME);
    for (const mbedtls_x509_sequence *entry = &cert->subject_alt_names; entry != NULL; entry = entry->next) {
        if (entry->buf.tag != tag || entry->buf.p == NULL)
            continue;
        if (!isIp || (entry->buf.len == ip->len && memcmp(entry->buf.p, ip->bytes, ip->len) == 0))
            return 0;
    }

    *flags |= MBEDTLS_X509_BADCERT_CN_MISMATCH;
    return 0;
}

static TlsSrv::Result handshake(TlsSrv::Socket *socket, int64_t deadline, TlsSrv::AbortCallback abort, void *arg) {
    for (;;) {
        TlsSrv::Result status = checkOpenDeadline(deadline, abort, arg);
        if (status != TlsSrv::OK)
            return status;

        cryptoLock.lock();
        int result = mbedtls_ssl_handshake(&socket->ssl);
        cryptoLock.unlock();
        if (result == 0)
            return TlsSrv::OK;
        if (result == MBEDTLS_ERR_SSL_TIMEOUT)
            return TlsSrv::ERR_TIMEOUT;
        if (result == MBEDTLS_ERR_X509_CERT_VERIFY_FAILED)
            return TlsSrv::ERR_CERT_VERIFY;
        if (result == PSA_ERROR_INSUFFICIENT_MEMORY)
            return TlsSrv::ERR_NO_MEM;
        if (!wantsIO(result))
            return TlsSrv::ERR_HANDSHAKE;

        Thread::sleep(POLL_MS);
    }
}

TlsSrv::Result TlsSrv::open(const char *host, uint16_t port, uint32_t timeout, const uint8_t *caData, size_t caLen,
                            AbortCallback abort, void *abortArg, Socket **out, const char **what) {
    *out = NULL;
    *what = NULL;
    int64_t deadline = timeout == 0 ? INT64_MAX : System::getTimeMillis() + timeout;
    TlsPeerIp ip = {};
    char dnsName[MAX_HOST_LEN];
    if (!preparePeer(host, &ip, dnsName))
        return ERR_INVALID_HOST;

    CaBundle ca = {caData, caLen, 0};
    if (!ca.valid()) {
        *what = "Invalid CA bundle";
        return ERR_TLS_INIT;
    }

    while (!clockReady.load(std::memory_order_acquire)) {
        Result status = checkOpenDeadline(deadline, abort, abortArg);
        if (status != OK) {
            if (status == ERR_TIMEOUT)
                *what = "Waiting for system clock synchronization";
            return status;
        }
        int64_t remaining = deadline - System::getTimeMillis();
        if (remaining > 0)
            Thread::sleep(remaining < TIME_SYNC_POLL_MS ? (uint32_t)remaining : TIME_SYNC_POLL_MS);
    }
    Result status = checkOpenDeadline(deadline, abort, abortArg);
    if (status != OK)
        return status;

    Socket *socket = new (std::nothrow) Socket;
    if (socket == NULL)
        return ERR_NO_MEM;
    socket->peerIp = ip;

    cryptoLock.lock();
    mbedtls_ssl_init(&socket->ssl);
    mbedtls_ssl_config_init(&socket->config);
    socket->ca = ca;
    int result = psa_crypto_init();
    if (result == PSA_SUCCESS)
        result = mbedtls_ssl_config_defaults(&socket->config, MBEDTLS_SSL_IS_CLIENT, MBEDTLS_SSL_TRANSPORT_STREAM,
                                             MBEDTLS_SSL_PRESET_DEFAULT);
    if (result == 0) {
        mbedtls_ssl_conf_authmode(&socket->config, MBEDTLS_SSL_VERIFY_REQUIRED);
        mbedtls_ssl_conf_ca_cb(&socket->config, findTrustedCa, &socket->ca);
        result = mbedtls_ssl_setup(&socket->ssl, &socket->config);
    }
    if (result == 0) {
        mbedtls_ssl_set_verify(&socket->ssl, verifyPeerName, &socket->peerIp);
        result = mbedtls_ssl_set_hostname(&socket->ssl, ip.len != 0 ? NULL : dnsName);
    }
    if (result == 0)
        mbedtls_ssl_set_bio(&socket->ssl, socket, bioSend, bioRecv, NULL);
    cryptoLock.unlock();

    if (result == 0) {
        status = checkOpenDeadline(deadline, abort, abortArg);
        if (status == OK)
            status = connectSocket(socket, host, port, deadline, abort, abortArg);
        if (status == OK)
            status = handshake(socket, deadline, abort, abortArg);
        if (status == OK) {
            socket->ca = {};
            socket->handshaken = true;
            *out = socket;
            return OK;
        }
    }
    else
        status = result == PSA_ERROR_INSUFFICIENT_MEMORY ? ERR_NO_MEM : ERR_TLS_INIT;
    close(socket);
    return status;
}

int TlsSrv::read(Socket *socket, uint8_t *buf, size_t len) {
    std::lock_guard<FMutex> guard(socket->lock);
    if (socket->closed)
        return ERR_CONN_CLOSED;

    std::lock_guard<FMutex> cryptoGuard(cryptoLock);
    int result;
    do {
        result = mbedtls_ssl_read(&socket->ssl, buf, len);
    } while (result == MBEDTLS_ERR_SSL_RECEIVED_NEW_SESSION_TICKET);

    if (result > 0)
        return result;
    if (wantsIO(result))
        return 0;

    socket->closed = true;
    if (result == 0 || result == MBEDTLS_ERR_SSL_PEER_CLOSE_NOTIFY || result == MBEDTLS_ERR_SSL_CONN_EOF)
        return ERR_CONN_CLOSED;
    socket->handshaken = false;
    return ERR_RECV;
}

TlsSrv::Result TlsSrv::write(Socket *socket, const uint8_t *buf, size_t len) {
    std::lock_guard<FMutex> guard(socket->lock);
    if (socket->closed)
        return ERR_CONN_CLOSED;

    int64_t deadline = System::getTimeMillis() + IO_TIMEOUT_MS;
    Result status = ERR_SEND;
    while (len > 0) {
        if (System::getTimeMillis() >= deadline) {
            status = ERR_TIMEOUT;
            break;
        }
        cryptoLock.lock();
        int result = mbedtls_ssl_write(&socket->ssl, buf, len);
        cryptoLock.unlock();
        if (result > 0) {
            buf += result;
            len -= result;
            deadline = System::getTimeMillis() + IO_TIMEOUT_MS;
        }
        else if (wantsIO(result))
            Thread::sleep(POLL_MS);
        else
            break;
    }
    if (len == 0)
        return OK;
    socket->closed = true;
    socket->handshaken = false;
    return status;
}

static void copyString(char *dst, size_t size, const char *src) {
    if (size == 0)
        return;
    size_t n = (src != NULL) ? strlen(src) : 0u;
    if (n >= size)
        n = size - 1u;
    if (n > 0)
        memcpy(dst, src, n);
    dst[n] = '\0';
}

static void cipherToIana(char *dst, size_t size, const char *src) {
    if (src == NULL) {
        copyString(dst, size, "");
        return;
    }
    if (strncmp(src, "TLS1-3-", 7) == 0) {
        copyString(dst, size, "TLS_");
        size_t used = strlen(dst);
        copyString(dst + used, size - used, src + 7);
    }
    else
        copyString(dst, size, src);
    for (char *p = dst; *p != '\0'; p++) {
        if (*p == '-')
            *p = '_';
    }
}

static void reverseDn(char *dst, size_t size, const char *src) {
    size_t end = strlen(src);
    size_t out = 0;
    while (end > 0 && out + 1u < size) {
        size_t begin = 0;
        for (size_t i = end; i >= 2; i--) {
            if (src[i - 2] == ',' && src[i - 1] == ' ' && (i < 3 || src[i - 3] != '\\')) {
                begin = i;
                break;
            }
        }
        if (out > 0) {
            if (out + 3u > size)
                break;
            dst[out++] = ',';
            dst[out++] = ' ';
        }
        size_t part = end - begin;
        if (out + part >= size)
            part = size - 1u - out;
        memcpy(dst + out, src + begin, part);
        out += part;
        end = (begin >= 2) ? begin - 2u : 0u;
    }
    dst[out] = '\0';
}

struct SignatureAlgorithm {
    const char *oid;
    const char *name;
    size_t len;

    template<size_t N>
    constexpr SignatureAlgorithm(const char (&oid)[N], const char *name) : oid(oid), name(name), len(N - 1) {}
};

static void signatureAlgorithmName(char *dst, size_t size, const mbedtls_x509_crt *crt) {
    static constexpr SignatureAlgorithm algorithms[] = {
        {MBEDTLS_OID_PKCS1_SHA256, "SHA256withRSA"},
        {MBEDTLS_OID_PKCS1_SHA384, "SHA384withRSA"},
        {MBEDTLS_OID_PKCS1_SHA512, "SHA512withRSA"},
        {MBEDTLS_OID_PKCS1_SHA224, "SHA224withRSA"},
        {MBEDTLS_OID_PKCS1_SHA1,   "SHA1withRSA"},
        {MBEDTLS_OID_RSASSA_PSS,   "RSASSA-PSS"},
        {MBEDTLS_OID_ECDSA_SHA256, "SHA256withECDSA"},
        {MBEDTLS_OID_ECDSA_SHA384, "SHA384withECDSA"},
        {MBEDTLS_OID_ECDSA_SHA512, "SHA512withECDSA"},
        {MBEDTLS_OID_ECDSA_SHA224, "SHA224withECDSA"},
        {MBEDTLS_OID_ECDSA_SHA1,   "SHA1withECDSA"}
    };
    for (const auto &alg : algorithms) {
        if (crt->sig_oid.len == alg.len && memcmp(crt->sig_oid.p, alg.oid, crt->sig_oid.len) == 0) {
            copyString(dst, size, alg.name);
            return;
        }
    }
    if (mbedtls_oid_get_numeric_string(dst, size, &crt->sig_oid) < 0)
        dst[0] = '\0';
}

static int64_t x509TimeToMillis(const mbedtls_x509_time *tm) {
    int y = tm->year - (tm->mon <= 2 ? 1 : 0);
    int era = (y >= 0 ? y : y - 399) / 400;
    int yoe = y - era * 400;
    int mp = (tm->mon + 9) % 12;
    int doy = (153 * mp + 2) / 5 + tm->day - 1;
    int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    int64_t days = (int64_t)era * 146097 + doe - 719468;
    int64_t secs = days * 86400 + (int64_t)tm->hour * 3600 + tm->min * 60 + tm->sec;
    return secs * 1000;
}

void TlsSrv::getSessionInfo(Socket *socket, SessionInfo *info) {
    std::lock_guard<FMutex> guard(socket->lock);
    std::lock_guard<FMutex> cryptoGuard(cryptoLock);
    *info = {};
    copyString(info->protocol, sizeof(info->protocol), mbedtls_ssl_get_version(&socket->ssl));
    cipherToIana(info->cipherSuite, sizeof(info->cipherSuite), mbedtls_ssl_get_ciphersuite(&socket->ssl));
    const mbedtls_x509_crt *crt = mbedtls_ssl_get_peer_cert(&socket->ssl);
    if (crt != NULL) {
        char dn[256];
        if (mbedtls_x509_dn_gets(dn, sizeof(dn), &crt->subject) >= 0)
            reverseDn(info->subject, sizeof(info->subject), dn);
        if (mbedtls_x509_dn_gets(dn, sizeof(dn), &crt->issuer) >= 0)
            reverseDn(info->issuer, sizeof(info->issuer), dn);
        info->certVersion = crt->version;
        signatureAlgorithmName(info->sigAlg, sizeof(info->sigAlg), crt);
        if (mbedtls_x509_serial_gets(info->serial, sizeof(info->serial), &crt->serial) < 0)
            info->serial[0] = '\0';
        info->notBeforeMs = x509TimeToMillis(&crt->valid_from);
        info->notAfterMs = x509TimeToMillis(&crt->valid_to);
    }
}

void TlsSrv::close(Socket *socket, bool notifyPeer) {
    if (socket->handshaken && notifyPeer) {
        uint32_t timeout = IO_TIMEOUT_MS < CLOSE_TIMEOUT_MS ? IO_TIMEOUT_MS : CLOSE_TIMEOUT_MS;
        int64_t deadline = System::getTimeMillis() + timeout;
        do {
            cryptoLock.lock();
            int result = mbedtls_ssl_close_notify(&socket->ssl);
            cryptoLock.unlock();
            if (!wantsIO(result))
                break;
            Thread::sleep(POLL_MS);
        } while (System::getTimeMillis() < deadline);
    }
    if (socket->fd != NULL)
        Net::close(socket->fd);
    cryptoLock.lock();
    mbedtls_ssl_free(&socket->ssl);
    mbedtls_ssl_config_free(&socket->config);
    cryptoLock.unlock();
    delete socket;
}

const char *TlsSrv::errorMessage(int err) {
    switch (err) {
        case OK:              return "OK";
        case ERR_NO_MEM:      return "out of memory";
        case ERR_DNS:         return "DNS lookup failed";
        case ERR_CONNECT:     return "TCP connect failed";
        case ERR_TLS_INIT:    return "TLS init failed";
        case ERR_HANDSHAKE:   return "TLS handshake failed";
        case ERR_CERT_VERIFY: return "server certificate verification failed";
        case ERR_SEND:        return "send failed";
        case ERR_RECV:        return "receive failed";
        case ERR_TIMEOUT:     return "timeout";
        case ERR_CONN_CLOSED: return "connection closed by peer";
        case ERR_ABORTED:     return "aborted by callback";
        case ERR_INVALID_HOST: return "invalid host";
        default:              return "unknown error";
    }
}
