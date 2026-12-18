#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>
#include "flintos_hal_wifi_k230.h"
#include "k230_log.h"

/*
 * K230 WiFi HAL Driver for RT-Smart via /dev/netmgmt
 *
 * ABI reverse-engineered from CanMV K230 RT-Smart user-space hal_netmgmt:
 *   Device node: /dev/netmgmt (O_RDWR)
 *   IOCTL base:  _IOWR('N', nr, void *) -> 0xc0084e00 + nr (WLAN), 0xc0084f00 + nr (utils)
 */

namespace {

static constexpr int32_t NETMGMT_MAX_SCAN_AP = 64;

/* /dev/netmgmt ioctl request codes (passed as int to musl ioctl) */
static constexpr uint32_t NETMGMT_WLAN_STA_SET_AUTO_RECONNECT = 0xc0084e01u;
static constexpr uint32_t NETMGMT_WLAN_STA_CONNECT            = 0xc0084e10u;
static constexpr uint32_t NETMGMT_WLAN_STA_DISCONNECT         = 0xc0084e11u;
static constexpr uint32_t NETMGMT_WLAN_STA_ISCONNECTED        = 0xc0084e12u;
static constexpr uint32_t NETMGMT_WLAN_STA_GET_AP_INFO        = 0xc0084e15u;
static constexpr uint32_t NETMGMT_WLAN_STA_GET_RSSI           = 0xc0084e16u;
static constexpr uint32_t NETMGMT_WLAN_STA_SCAN_RESULT        = 0xc0084e17u;
static constexpr uint32_t NETMGMT_WLAN_AP_START               = 0xc0084e20u;
static constexpr uint32_t NETMGMT_WLAN_AP_STOP                = 0xc0084e21u;
static constexpr uint32_t NETMGMT_UTILS_IFCONFIG              = 0xc0084f00u;
static constexpr uint32_t NETMGMT_UTILS_PROBE_DEVICE          = 0xc0084f04u;

static constexpr uint16_t IFCONFIG_MODE_GET    = 0;
static constexpr uint16_t IFCONFIG_MODE_STATIC = 1;
static constexpr uint16_t IFCONFIG_MODE_DHCP   = 2;

static constexpr int32_t RT_802_11_BAND_UNKNOWN = 0x7fffffff;

struct k230_wlan_ssid {
    uint8_t len;
    uint8_t val[33];
};
static_assert(sizeof(k230_wlan_ssid) == 34, "k230_wlan_ssid size mismatch");

struct k230_wlan_info {
    int64_t security;
    int32_t band;
    uint32_t datarate;
    int16_t channel;
    int16_t rssi;
    k230_wlan_ssid ssid;
    uint8_t bssid[6];
    uint8_t hidden;
    uint8_t reserved[3];
};
static_assert(sizeof(k230_wlan_info) == 64, "k230_wlan_info size mismatch");
static_assert(offsetof(k230_wlan_info, band) == 8, "band offset mismatch");
static_assert(offsetof(k230_wlan_info, channel) == 16, "channel offset mismatch");
static_assert(offsetof(k230_wlan_info, rssi) == 18, "rssi offset mismatch");
static_assert(offsetof(k230_wlan_info, ssid) == 20, "ssid offset mismatch");
static_assert(offsetof(k230_wlan_info, bssid) == 54, "bssid offset mismatch");
static_assert(offsetof(k230_wlan_info, hidden) == 60, "hidden offset mismatch");

struct k230_wlan_connect_config {
    int32_t use_scan_info;
    int32_t reserved;
    union {
        k230_wlan_ssid ssid;
        k230_wlan_info info;
    };
    uint8_t password_len;
    char password[65];
    uint8_t pad[6];
};
static_assert(sizeof(k230_wlan_connect_config) == 144, "k230_wlan_connect_config size mismatch");
static_assert(offsetof(k230_wlan_connect_config, ssid) == 8, "connect_config.ssid offset mismatch");
static_assert(offsetof(k230_wlan_connect_config, password_len) == 72, "connect_config.password_len offset mismatch");
static_assert(offsetof(k230_wlan_connect_config, password) == 73, "connect_config.password offset mismatch");

struct k230_wlan_scan_result {
    int32_t num;
    int32_t reserved;
    k230_wlan_info *info;
    k230_wlan_info entries[NETMGMT_MAX_SCAN_AP];
};
static_assert(sizeof(k230_wlan_scan_result) == 0x1010, "k230_wlan_scan_result size mismatch");
static_assert(offsetof(k230_wlan_scan_result, info) == 8, "scan_result.info offset mismatch");
static_assert(offsetof(k230_wlan_scan_result, entries) == 16, "scan_result.entries offset mismatch");

struct k230_netmgmt_ifconfig {
    int32_t if_idx;
    uint16_t mode;
    uint16_t reserved;
    uint32_t ip;
    uint32_t netmask;
    uint32_t gw;
    uint32_t dns;
};
static_assert(sizeof(k230_netmgmt_ifconfig) == 24, "k230_netmgmt_ifconfig size mismatch");

// NETMGMT_UTILS_PROBE_DEVICE takes an int32_t device type (0=sta, 1=ap, 2=u0, 3=u1)
// and overwrites the same 4-byte word with 1 (found) or 0 (not found).
enum {
    K230_NETMGMT_DEV_STA = 0,
    K230_NETMGMT_DEV_AP  = 1,
    K230_NETMGMT_DEV_U0  = 2,
    K230_NETMGMT_DEV_U1  = 3,
};

static int g_netmgmt_fd = -1;
static pthread_mutex_t g_fd_mutex = PTHREAD_MUTEX_INITIALIZER;
static pthread_mutex_t g_scan_mutex = PTHREAD_MUTEX_INITIALIZER;

static HAL::WiFi::ApRecordType g_scan_records[NETMGMT_MAX_SCAN_AP];
static int32_t g_scan_count = 0;
static int32_t g_scan_index = 0;
static bool g_scan_failed = false;
static bool g_scan_running = false;   /* an async scan worker is in its ioctl */
static bool g_scan_discard = false;   /* stopScan(): drop that worker's result */

static int getNetmgmtFd(void) {
    pthread_mutex_lock(&g_fd_mutex);
    if (g_netmgmt_fd < 0) {
        g_netmgmt_fd = ::open("/dev/netmgmt", O_RDWR);
    }
    int fd = g_netmgmt_fd;
    pthread_mutex_unlock(&g_fd_mutex);
    return fd;
}

/* The fd stays open for the life of the program: closing it while another
 * thread is inside an ioctl on it could redirect that call to a reused fd. */
static int netmgmtIoctl(uint32_t cmd, void *arg) {
    int fd = getNetmgmtFd();
    if (fd < 0) return -1;
    return ::ioctl(fd, (int)cmd, arg);
}

/* Map RT-Smart rt_wlan_security_t bitmask to Java WiFiAuthMode enum value */
static uint8_t mapSecurityToAuthMode(int64_t security) {
    uint64_t sec = (uint64_t)security;
    if (sec == 0) return 0; /* OPEN */
    if (security == -1) return 3; /* UNKNOWN -> default WPA2_PSK */

    if (sec & 0x80000000ULL) {
        return (sec & 0x400000ULL) ? 6 : 5; /* WPA2_ENTERPRISE : ENTERPRISE */
    }
    if ((sec & 0xC00000ULL) == 0xC00000ULL) return 8; /* WPA2_WPA3_PSK */
    if (sec & 0x800000ULL) return 7; /* WPA3_PSK */
    if ((sec & 0x600000ULL) == 0x600000ULL) return 4; /* WPA_WPA2_PSK */
    if (sec & 0x400000ULL) return 3; /* WPA2_PSK */
    if ((sec & 0x200000ULL) || sec == 0x8003ULL) return 2; /* WPA_PSK */
    if (sec & 0x01ULL) return 1; /* WEP */
    return 3; /* WPA2_PSK */
}

static void convertWlanInfoToRecord(const k230_wlan_info &info, HAL::WiFi::ApRecordType *out) {
    memcpy(out->mac, info.bssid, 6);
    memset(out->ssid, 0, sizeof(out->ssid));
    /* NativeWiFi calls newString((char *)apRecord->ssid), which expects NUL-terminated string */
    uint8_t slen = info.ssid.len;
    if (slen > sizeof(out->ssid) - 1) {
        slen = sizeof(out->ssid) - 1;
    }
    if (slen > 0) {
        memcpy(out->ssid, info.ssid.val, slen);
    }
    int16_t rssi = info.rssi;
    if (rssi < -128) rssi = -128;
    if (rssi > 127) rssi = 127;
    out->rssi = (int8_t)rssi;
    out->authmode = mapSecurityToAuthMode(info.security);
}

static bool fillConnectConfig(
    k230_wlan_connect_config *cfg,
    const char *ssid, uint8_t ssidLen,
    const char *password, uint8_t passLen
) {
    if (!ssid || ssidLen == 0 || ssidLen > 32) return false;
    if (passLen > 64) return false;

    memset(cfg, 0, sizeof(*cfg));
    cfg->use_scan_info = 0;
    cfg->ssid.len = ssidLen;
    memcpy(cfg->ssid.val, ssid, ssidLen);
    if (password && passLen > 0) {
        cfg->password_len = passLen;
        memcpy(cfg->password, password, passLen);
    }
    return true;
}

static bool runScanBlocking(bool async) {
    k230_wlan_scan_result *res = (k230_wlan_scan_result *)calloc(1, sizeof(k230_wlan_scan_result));
    if (!res) {
        pthread_mutex_lock(&g_scan_mutex);
        g_scan_count = 0;
        g_scan_index = 0;
        g_scan_failed = true;
        pthread_mutex_unlock(&g_scan_mutex);
        return false;
    }

    res->num = NETMGMT_MAX_SCAN_AP;
    res->info = res->entries;
    res->entries[0].security = -1;
    res->entries[0].band = RT_802_11_BAND_UNKNOWN;
    res->entries[0].channel = -1;

    int ret = netmgmtIoctl(NETMGMT_WLAN_STA_SCAN_RESULT, res);

    pthread_mutex_lock(&g_scan_mutex);
    if (async && g_scan_discard) {
        /* Cancelled by stopScan(): publish nothing. */
    }
    else if (ret == 0) {
        int32_t count = res->num;
        if (count < 0) count = 0;
        if (count > NETMGMT_MAX_SCAN_AP) count = NETMGMT_MAX_SCAN_AP;
        for (int32_t i = 0; i < count; i++) {
            convertWlanInfoToRecord(res->entries[i], &g_scan_records[i]);
        }
        g_scan_count = count;
        g_scan_index = 0;
        g_scan_failed = false;
    } else {
        g_scan_count = 0;
        g_scan_index = 0;
        g_scan_failed = true;
    }
    pthread_mutex_unlock(&g_scan_mutex);

    free(res);
    return ret == 0;
}

static void *asyncScanWorker(void *arg) {
    (void)arg;
    runScanBlocking(true);
    pthread_mutex_lock(&g_scan_mutex);
    g_scan_running = false;
    g_scan_discard = false;
    pthread_mutex_unlock(&g_scan_mutex);
    return NULL;
}

} /* namespace */

void K230WiFi::init(void) const {
    int fd = getNetmgmtFd();
    int32_t staProbe = 0;
    int tries = 0;
    if (fd >= 0) {
        /* The WLAN station may still be coming up when FlintOS starts, so
         * give the probe up to 1 s before reporting it absent. */
        for (; tries < 20; tries++) {
            int32_t probeVal = K230_NETMGMT_DEV_STA;
            if (netmgmtIoctl(NETMGMT_UTILS_PROBE_DEVICE, &probeVal) == 0 && probeVal != 0) {
                staProbe = probeVal;
                break;
            }
            usleep(50000);
        }
    }
    k230_logf("[K230WiFi] init: /dev/netmgmt fd=%d sta_probe=%d tries=%d\r\n",
              fd, (int)staProbe, tries + 1);
}

bool K230WiFi::connect(const char *ssid, uint8_t ssidLen, const char *password, uint8_t passLen, uint8_t authMode) const {
    (void)authMode; /* netmgmt negotiates the security mode itself */
    k230_wlan_connect_config cfg;
    if (!fillConnectConfig(&cfg, ssid, ssidLen, password, passLen)) {
        return false;
    }

    int ret = netmgmtIoctl(NETMGMT_WLAN_STA_CONNECT, &cfg);
    if (ret != 0) {
        k230_logf("[K230WiFi] connect failed: ret=%d errno=%d\r\n", ret, errno);
        return false;
    }

    int autoReconnect = 1;
    netmgmtIoctl(NETMGMT_WLAN_STA_SET_AUTO_RECONNECT, &autoReconnect);

    k230_netmgmt_ifconfig ifcfg = {};
    ifcfg.if_idx = 0; /* STA */
    ifcfg.mode = IFCONFIG_MODE_DHCP;
    if (netmgmtIoctl(NETMGMT_UTILS_IFCONFIG, &ifcfg) != 0)
        k230_logf("[K230WiFi] DHCP request failed errno=%d\r\n", errno);
    /* Association succeeded; callers poll isConnected() for the IP address. */
    return true;
}

void K230WiFi::disconnect(void) const {
    int autoReconnect = 0;
    netmgmtIoctl(NETMGMT_WLAN_STA_SET_AUTO_RECONNECT, &autoReconnect);
    netmgmtIoctl(NETMGMT_WLAN_STA_DISCONNECT, NULL);
}

bool K230WiFi::isConnected(void) const {
    int32_t connected = 0;
    if (netmgmtIoctl(NETMGMT_WLAN_STA_ISCONNECTED, &connected) != 0 || connected == 0) {
        return false;
    }

    k230_netmgmt_ifconfig ifcfg = {};
    ifcfg.if_idx = 0; /* STA */
    ifcfg.mode = IFCONFIG_MODE_GET;
    if (netmgmtIoctl(NETMGMT_UTILS_IFCONFIG, &ifcfg) == 0) {
        return ifcfg.ip != 0;
    }
    return true;
}

bool K230WiFi::getAPinfo(ApRecordType *apInfo) const {
    if (!apInfo) return false;

    k230_wlan_info info = {};
    if (netmgmtIoctl(NETMGMT_WLAN_STA_GET_AP_INFO, &info) != 0) {
        return false;
    }

    int32_t rssi = 0;
    if (info.rssi == 0 && netmgmtIoctl(NETMGMT_WLAN_STA_GET_RSSI, &rssi) == 0 && rssi != 0) {
        info.rssi = (int16_t)rssi;
    }

    convertWlanInfoToRecord(info, apInfo);
    return true;
}

bool K230WiFi::softAP(const char *ssid, uint8_t ssidLen, const char *password, uint8_t passLen, uint8_t authMode, uint8_t channel, uint8_t maxConnection) const {
    (void)authMode;
    (void)channel;
    (void)maxConnection;

    k230_wlan_connect_config cfg;
    if (!fillConnectConfig(&cfg, ssid, ssidLen, password, passLen)) {
        return false;
    }

    int ret = netmgmtIoctl(NETMGMT_WLAN_AP_START, &cfg);
    if (ret != 0) {
        k230_logf("[K230WiFi] softAP failed: ret=%d errno=%d\r\n", ret, errno);
        return false;
    }
    return true;
}

void K230WiFi::softAPDisconnect(void) const {
    netmgmtIoctl(NETMGMT_WLAN_AP_STOP, NULL);
}

bool K230WiFi::startScan(bool blocked) const {
    if (getNetmgmtFd() < 0) return false;

    if (blocked) {
        return runScanBlocking(false);
    }

    pthread_mutex_lock(&g_scan_mutex);
    if (g_scan_running) {
        /* Reuse the scan in flight, even one stopScan() asked to drop. */
        g_scan_discard = false;
        pthread_mutex_unlock(&g_scan_mutex);
        return true;
    }
    g_scan_running = true;
    g_scan_count = 0;
    g_scan_index = 0;
    g_scan_failed = false;
    pthread_mutex_unlock(&g_scan_mutex);

    pthread_t tid;
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setdetachstate(&attr, PTHREAD_CREATE_DETACHED);
    int rc = pthread_create(&tid, &attr, asyncScanWorker, NULL);
    pthread_attr_destroy(&attr);
    if (rc != 0) {
        pthread_mutex_lock(&g_scan_mutex);
        g_scan_running = false;
        g_scan_failed = true;
        pthread_mutex_unlock(&g_scan_mutex);
        return false;
    }
    return true;
}

int32_t K230WiFi::getScanAPCount(void) const {
    pthread_mutex_lock(&g_scan_mutex);
    int32_t ret = g_scan_failed ? -1 : g_scan_count;
    pthread_mutex_unlock(&g_scan_mutex);
    return ret;
}

bool K230WiFi::getScanAPInfo(ApRecordType *apInfo) const {
    if (!apInfo) return false;
    pthread_mutex_lock(&g_scan_mutex);
    if (g_scan_index >= g_scan_count) {
        pthread_mutex_unlock(&g_scan_mutex);
        return false;
    }
    *apInfo = g_scan_records[g_scan_index++];
    pthread_mutex_unlock(&g_scan_mutex);
    return true;
}

void K230WiFi::scanClear(void) const {
    pthread_mutex_lock(&g_scan_mutex);
    g_scan_count = 0;
    g_scan_index = 0;
    g_scan_failed = false;
    pthread_mutex_unlock(&g_scan_mutex);
}

void K230WiFi::stopScan(void) const {
    /* The scan ioctl cannot be interrupted: keep g_scan_running set so no
     * second worker starts, and drop the result when it arrives. */
    pthread_mutex_lock(&g_scan_mutex);
    if (g_scan_running)
        g_scan_discard = true;
    pthread_mutex_unlock(&g_scan_mutex);
}
