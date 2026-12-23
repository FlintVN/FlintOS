
#include <atomic>
#include <string.h>
#include "esp_wifi.h"
#include "esp_netif_sntp.h"
#include "flintos_hal_devices.h"
#include "flintos_hal_wifi_esp.h"

static std::atomic<bool> timeSynchronized{false};

static void onTimeSynchronized(struct timeval *) {
    timeSynchronized.store(true, std::memory_order_release);
}

bool HAL::Devices::isTimeSynchronized(void) {
    return timeSynchronized.load(std::memory_order_acquire);
}

static void onStaConnected(void *netif, esp_event_base_t, int32_t, void *) {
    ESP_ERROR_CHECK_WITHOUT_ABORT(esp_netif_create_ip6_linklocal((esp_netif_t *)netif));
}

static void onGotIp(void *arg, esp_event_base_t base, int32_t id, void *data) {
    (void)arg;
    (void)base;
    (void)id;
    (void)data;
    esp_netif_sntp_start();
}

void EspWiFi::init(void) const {
    ESP_ERROR_CHECK(esp_netif_init());
    ESP_ERROR_CHECK(esp_event_loop_create_default());

    esp_sntp_config_t sntpCfg = ESP_NETIF_SNTP_DEFAULT_CONFIG("pool.ntp.org");
    sntpCfg.start = false;
    sntpCfg.wait_for_sync = false;
    sntpCfg.sync_cb = onTimeSynchronized;
    ESP_ERROR_CHECK(esp_netif_sntp_init(&sntpCfg));
    ESP_ERROR_CHECK(esp_event_handler_register(IP_EVENT, IP_EVENT_STA_GOT_IP, onGotIp, NULL));

    wifi_init_config_t cfg = WIFI_INIT_CONFIG_DEFAULT();
    esp_netif_t *staNetif = esp_netif_create_default_wifi_sta();
    esp_netif_create_default_wifi_ap();
    ESP_ERROR_CHECK(esp_event_handler_register(WIFI_EVENT, WIFI_EVENT_STA_CONNECTED, onStaConnected, staNetif));
    ESP_ERROR_CHECK(esp_wifi_init(&cfg));
    ESP_ERROR_CHECK(esp_wifi_set_mode(WIFI_MODE_STA));
}

bool EspWiFi::connect(const char *ssid, uint8_t ssidLen, const char *password, uint8_t passLen, uint8_t authMode) const {
    wifi_config_t wifiConfig = {};
    memcpy(wifiConfig.sta.ssid, ssid, ssidLen);
    memcpy(wifiConfig.sta.password, password, passLen);
    wifiConfig.sta.threshold.authmode = (wifi_auth_mode_t)authMode;
    wifiConfig.sta.pmf_cfg.capable = true;
    wifiConfig.sta.pmf_cfg.required = false;

    esp_err_t ret = esp_wifi_set_config(WIFI_IF_STA, &wifiConfig);
    if (ret == ESP_OK)
        ret = esp_wifi_start();
    if (ret == ESP_OK)
        ret = esp_wifi_connect();

    return ret == ESP_OK;
}

void EspWiFi::disconnect(void) const {
    esp_wifi_disconnect();
}

bool EspWiFi::isConnected(void) const {
    wifi_ap_record_t ap_info;
    if (esp_wifi_sta_get_ap_info(&ap_info) != ESP_OK)
        return false;

    esp_netif_t *netif = esp_netif_get_handle_from_ifkey("WIFI_STA_DEF");
    esp_netif_ip_info_t ip_info;
    esp_netif_get_ip_info(netif, &ip_info);
    return ip_info.ip.addr ? true : false;
}

bool EspWiFi::getAPinfo(EspWiFi::ApRecordType *apInfo) const {
    wifi_ap_record_t apRecord;
    esp_err_t ret = esp_wifi_sta_get_ap_info(&apRecord);
    if (ret != ESP_OK) return false;
    memcpy(apInfo->mac, apRecord.bssid, 6);
    memcpy(apInfo->ssid, apRecord.ssid, 32);
    apInfo->rssi = apRecord.rssi;
    apInfo->authmode = (uint8_t)apRecord.authmode;
    return true;
}

bool EspWiFi::softAP(const char *ssid, uint8_t ssidLen, const char *password, uint8_t passLen, uint8_t authMode, uint8_t channel, uint8_t maxConnection) const {
    wifi_config_t wifiConfig = {};
    wifiConfig.ap.ssid_len = ssidLen;
    wifiConfig.ap.channel = channel;
    wifiConfig.ap.max_connection = maxConnection;
    wifiConfig.ap.authmode = (wifi_auth_mode_t)authMode;
    wifiConfig.ap.pmf_cfg.required = false;
    memcpy(wifiConfig.ap.ssid, ssid, ssidLen);
    memcpy(wifiConfig.ap.password, password, passLen);

    esp_err_t ret = esp_wifi_set_mode(WIFI_MODE_APSTA);
    if (ret == ESP_OK)
        ret = esp_wifi_set_config(WIFI_IF_AP, &wifiConfig);
    if (ret == ESP_OK)
        ret = esp_wifi_start();

    return ret == ESP_OK;
}

void EspWiFi::softAPDisconnect(void) const {
    esp_wifi_set_mode(WIFI_MODE_STA);
}

bool EspWiFi::startScan(bool blocked) const {
    return esp_wifi_scan_start(NULL, blocked ? true : false) == ESP_OK;
}

int32_t EspWiFi::getScanAPCount(void) const {
    uint16_t count = 0;
    esp_err_t ret = esp_wifi_scan_get_ap_num(&count);
    return (ret == ESP_OK) ? count : -1;
}

bool EspWiFi::getScanAPInfo(EspWiFi::ApRecordType *apInfo) const {
    wifi_ap_record_t apRecord;
    esp_err_t ret = esp_wifi_scan_get_ap_record(&apRecord);
    if (ret != ESP_OK) return false;
    memcpy(apInfo->mac, apRecord.bssid, 6);
    memcpy(apInfo->ssid, apRecord.ssid, 32);
    apInfo->rssi = apRecord.rssi;
    apInfo->authmode = (uint8_t)apRecord.authmode;
    return true;
}

void EspWiFi::scanClear(void) const {
    esp_wifi_clear_ap_list();
}

void EspWiFi::stopScan(void) const {
    esp_wifi_scan_stop();
}
