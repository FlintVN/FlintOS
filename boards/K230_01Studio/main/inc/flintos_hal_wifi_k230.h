#ifndef __FLINTOS_HAL_WIFI_K230_H
#define __FLINTOS_HAL_WIFI_K230_H

#include "flintos_hal_wifi.h"

class K230WiFi : public HAL::WiFi {
public:
    void init(void) const override;
    bool connect(const char *ssid, uint8_t ssidLen, const char *password, uint8_t passLen, uint8_t authMode) const override;
    void disconnect(void) const override;
    bool isConnected(void) const override;
    bool getAPinfo(ApRecordType *apInfo) const override;
    bool softAP(const char *ssid, uint8_t ssidLen, const char *password, uint8_t passLen, uint8_t authMode, uint8_t channel, uint8_t maxConnection) const override;
    void softAPDisconnect(void) const override;
    bool startScan(bool blocked) const override;
    int32_t getScanAPCount(void) const override;
    bool getScanAPInfo(ApRecordType *apInfo) const override;
    void scanClear(void) const override;
    void stopScan(void) const override;
};

#endif /* __FLINTOS_HAL_WIFI_K230_H */
