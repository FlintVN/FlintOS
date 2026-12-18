package vn.flint.settings;

import flint.net.wifi.AccessPointRecord;
import flint.net.wifi.WiFi;
import flint.net.wifi.WiFiAuthMode;
import flint.ui.Button;
import flint.ui.HorizontalAlignment;
import flint.ui.ImageView;
import flint.ui.OnCheckedChangeListener;
import flint.ui.OnClickListener;
import flint.ui.Orientation;
import flint.ui.ScrollView;
import flint.ui.StackView;
import flint.ui.TextView;
import flint.ui.ToggleButton;
import flint.ui.VerticalAlignment;
import flint.ui.View;

public class WifiSettingsView extends StackView {
    private static final int CARD_BG = 0xFF181818;
    private static final int ROW_BG = 0xFF202020;
    private static final int ROW_PRESSED_BG = 0xFF2D2D2D;
    private static final int BTN_BG = 0xFF2B2B2B;
    private static final int BTN_PRESSED_BG = 0xFF3E3E3E;
    private static final int PRIMARY_BLUE = 0xFF2196F3;
    private static final int TEXT_PRIMARY = 0xFFE0E0E0;
    private static final int TEXT_SECONDARY = 0xFFAAAAAA;
    private static final int TEXT_SUCCESS = 0xFF81C784;
    private static final int TEXT_ERROR = 0xFFFF6B6B;
    private static final int CONNECT_POLL_COUNT = 10;
    private static final int CONNECT_POLL_MS = 500;

    private final MainUI ui;
    private final OnClickListener backListener;

    private ScrollView scrollView;
    private Button scanBtn;
    private Button manualBtn;
    private ToggleButton wifiToggle;
    private TextView statusLabel;
    private StackView connectedDetailBox;
    private StackView networksSection;
    private TextView networksCountLabel;
    private StackView networksList;
    private TextView softApStatusLabel;
    private Button softApBtn;

    private boolean wifiEnabled;
    private boolean scanning;
    private boolean connecting;
    private boolean softApActive;
    private String softApSsid;
    private String connectedSsid;
    private AccessPointRecord[] lastRecords;
    private int scanGeneration;
    // Separate from scanGeneration so a scan started mid-connect does not drop the connect result.
    private int connectGeneration;
    // ToggleButton.setChecked fires the listener; ignore those programmatic changes.
    private boolean updatingToggle;

    public WifiSettingsView(MainUI ui, OnClickListener backListener) {
        this.ui = ui;
        this.backListener = backListener;
        this.wifiEnabled = safeIsSupported();
        this.scanning = false;
        this.connecting = false;
        this.softApActive = false;
        this.softApSsid = null;
        this.connectedSsid = null;
        this.lastRecords = null;
        this.scanGeneration = 0;

        setOrientation(Orientation.VERTICAL);
        setWidth(View.MATCH_PARENT);
        setHeight(View.MATCH_PARENT);
        buildUI();
    }

    private void buildUI() {
        // Header bar
        StackView header = new StackView();
        header.setMargin(0, 0, 0, 2);
        header.setOrientation(Orientation.NONE);
        header.setBackground(CARD_BG);
        header.setHeight(42);

        StackView leftHeader = new StackView();
        leftHeader.setOrientation(Orientation.HORIZONTAL);
        leftHeader.setWidth(View.WRAP_CONTENT);
        leftHeader.setHeight(View.MATCH_PARENT);
        leftHeader.setHorizontalAlignment(HorizontalAlignment.LEFT);
        leftHeader.setVerticalAlignment(VerticalAlignment.CENTER);

        ImageView backButton = new ImageView();
        backButton.setImage(MainUI.loadImage("flint-app://res/icons/back.png"));
        backButton.setScaleType(ImageView.ScaleType.CENTER);
        backButton.setWidth(32);
        backButton.setHeight(40);
        backButton.setVerticalAlignment(VerticalAlignment.CENTER);
        backButton.setOnClickListener(backListener);
        leftHeader.addView(backButton);

        TextView titleView = new TextView();
        titleView.setText("Wi-Fi");
        titleView.setMargin(8, 0, 12, 0);
        titleView.setVerticalAlignment(VerticalAlignment.CENTER);
        titleView.setOnClickListener(backListener);
        leftHeader.addView(titleView);
        header.addView(leftHeader);

        StackView rightHeader = new StackView();
        rightHeader.setOrientation(Orientation.HORIZONTAL);
        rightHeader.setWidth(View.WRAP_CONTENT);
        rightHeader.setHeight(View.MATCH_PARENT);
        rightHeader.setHorizontalAlignment(HorizontalAlignment.RIGHT);
        rightHeader.setVerticalAlignment(VerticalAlignment.CENTER);
        rightHeader.setMargin(0, 0, 8, 0);

        manualBtn = new Button();
        manualBtn.setText("Manual");
        manualBtn.setWidth(80);
        manualBtn.setHeight(28);
        manualBtn.setMargin(0, 0, 8, 0);
        manualBtn.setBackground(BTN_BG);
        manualBtn.setPressedBackground(BTN_PRESSED_BG);
        manualBtn.setVerticalAlignment(VerticalAlignment.CENTER);
        manualBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                openManualConnectDialog();
            }
        });
        rightHeader.addView(manualBtn);

        scanBtn = new Button();
        scanBtn.setText("Scan");
        scanBtn.setWidth(76);
        scanBtn.setHeight(28);
        scanBtn.setVerticalAlignment(VerticalAlignment.CENTER);
        scanBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerScan();
            }
        });
        rightHeader.addView(scanBtn);
        header.addView(rightHeader);

        addView(header);

        // Scrollable content body
        scrollView = new ScrollView();
        scrollView.setWidth(View.MATCH_PARENT);
        scrollView.setHeight(View.MATCH_PARENT);

        StackView body = new StackView();
        body.setOrientation(Orientation.VERTICAL);
        body.setHeight(View.WRAP_CONTENT);

        // Card 1: Wi-Fi toggle + connection status
        StackView statusCard = new StackView();
        statusCard.setMargin(5);
        statusCard.setOrientation(Orientation.VERTICAL);
        statusCard.setBackground(CARD_BG);
        statusCard.setCornerRadius(10);
        statusCard.setHeight(View.WRAP_CONTENT);

        StackView toggleRow = new StackView();
        toggleRow.setMargin(10, 10, 10, 6);
        toggleRow.setOrientation(Orientation.NONE);
        toggleRow.setHeight(View.WRAP_CONTENT);

        TextView wifiLbl = new TextView();
        wifiLbl.setText("Wi-Fi");
        wifiLbl.setHorizontalAlignment(HorizontalAlignment.LEFT);
        wifiLbl.setVerticalAlignment(VerticalAlignment.CENTER);
        toggleRow.addView(wifiLbl);

        wifiToggle = new ToggleButton();
        wifiToggle.setChecked(wifiEnabled);
        wifiToggle.setHorizontalAlignment(HorizontalAlignment.RIGHT);
        wifiToggle.setVerticalAlignment(VerticalAlignment.CENTER);
        wifiToggle.setOnCheckedChangeListener(new OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(View buttonView, boolean isChecked) {
                if (!updatingToggle) {
                    onWifiToggleChanged(isChecked);
                }
            }
        });
        toggleRow.addView(wifiToggle);
        statusCard.addView(toggleRow);

        statusLabel = new TextView();
        statusLabel.setText(wifiEnabled ? "Checking Wi-Fi..." : "Wi-Fi is off");
        statusLabel.setTextColor(TEXT_SECONDARY);
        statusLabel.setMargin(10, 2, 10, 10);
        statusLabel.setHorizontalAlignment(HorizontalAlignment.LEFT);
        statusCard.addView(statusLabel);

        connectedDetailBox = new StackView();
        connectedDetailBox.setOrientation(Orientation.VERTICAL);
        connectedDetailBox.setHeight(View.WRAP_CONTENT);
        statusCard.addView(connectedDetailBox);

        body.addView(statusCard);

        // Card 2: Available networks
        networksSection = new StackView();
        networksSection.setMargin(5);
        networksSection.setOrientation(Orientation.VERTICAL);
        networksSection.setBackground(CARD_BG);
        networksSection.setCornerRadius(10);
        networksSection.setHeight(View.WRAP_CONTENT);

        StackView netHeaderRow = new StackView();
        netHeaderRow.setMargin(10, 10, 10, 6);
        netHeaderRow.setOrientation(Orientation.NONE);
        netHeaderRow.setHeight(View.WRAP_CONTENT);

        TextView netHeaderLbl = new TextView();
        netHeaderLbl.setText("Available Networks");
        netHeaderLbl.setHorizontalAlignment(HorizontalAlignment.LEFT);
        netHeaderLbl.setVerticalAlignment(VerticalAlignment.CENTER);
        netHeaderRow.addView(netHeaderLbl);

        networksCountLabel = new TextView();
        networksCountLabel.setText("");
        networksCountLabel.setTextColor(TEXT_SECONDARY);
        networksCountLabel.setHorizontalAlignment(HorizontalAlignment.RIGHT);
        networksCountLabel.setVerticalAlignment(VerticalAlignment.CENTER);
        netHeaderRow.addView(networksCountLabel);
        networksSection.addView(netHeaderRow);

        networksList = new StackView();
        networksList.setOrientation(Orientation.VERTICAL);
        networksList.setHeight(View.WRAP_CONTENT);
        networksList.setMargin(0, 0, 0, 6);
        networksSection.addView(networksList);

        body.addView(networksSection);

        // Card 3: Hotspot (SoftAP)
        StackView apCard = new StackView();
        apCard.setMargin(5, 5, 5, 10);
        apCard.setOrientation(Orientation.NONE);
        apCard.setBackground(CARD_BG);
        apCard.setCornerRadius(10);
        apCard.setHeight(View.WRAP_CONTENT);

        StackView apLeft = new StackView();
        apLeft.setOrientation(Orientation.VERTICAL);
        apLeft.setWidth(View.WRAP_CONTENT);
        apLeft.setHeight(View.WRAP_CONTENT);
        apLeft.setMargin(10, 10, 10, 10);
        apLeft.setHorizontalAlignment(HorizontalAlignment.LEFT);
        apLeft.setVerticalAlignment(VerticalAlignment.CENTER);

        TextView apTitle = new TextView();
        apTitle.setText("Hotspot (SoftAP)");
        apTitle.setTextColor(TEXT_PRIMARY);
        apLeft.addView(apTitle);

        softApStatusLabel = new TextView();
        softApStatusLabel.setText("Off");
        softApStatusLabel.setTextColor(TEXT_SECONDARY);
        softApStatusLabel.setMargin(0, 4, 0, 0);
        apLeft.addView(softApStatusLabel);
        apCard.addView(apLeft);

        softApBtn = new Button();
        softApBtn.setText("Setup");
        softApBtn.setWidth(92);
        softApBtn.setHeight(30);
        softApBtn.setMargin(0, 0, 10, 0);
        softApBtn.setBackground(BTN_BG);
        softApBtn.setPressedBackground(BTN_PRESSED_BG);
        softApBtn.setHorizontalAlignment(HorizontalAlignment.RIGHT);
        softApBtn.setVerticalAlignment(VerticalAlignment.CENTER);
        softApBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                onSoftApButtonClicked();
            }
        });
        apCard.addView(softApBtn);

        body.addView(apCard);

        scrollView.setContent(body);
        addView(scrollView);
    }

    public void onOpen() {
        scrollView.scrollTo(0, 0);
        if (!safeIsSupported()) {
            wifiEnabled = false;
            setToggleChecked(false);
            setStatus("Wi-Fi is not supported on this device", TEXT_ERROR);
            renderEmptyNetworks("Hardware Wi-Fi interface is unavailable.");
            return;
        }
        refreshConnectionStatusAsync();
        if (wifiEnabled) {
            triggerScan();
        } else {
            setStatus("Wi-Fi is off", TEXT_SECONDARY);
            renderEmptyNetworks("Turn Wi-Fi on to scan for nearby networks.");
        }
    }

    private void onWifiToggleChanged(boolean enabled) {
        if (enabled && !safeIsSupported()) {
            setToggleChecked(false);
            wifiEnabled = false;
            setStatus("Wi-Fi is not supported on this device", TEXT_ERROR);
            renderEmptyNetworks("Hardware Wi-Fi interface is unavailable.");
            return;
        }

        wifiEnabled = enabled;
        scanGeneration++;

        if (!enabled) {
            connectGeneration++;
            scanning = false;
            scanBtn.setText("Scan");
            connectedSsid = null;
            lastRecords = null;
            connectedDetailBox.removeAllView();
            setStatus("Turning off Wi-Fi...", TEXT_SECONDARY);
            renderEmptyNetworks("Wi-Fi is off.");
            ui.updateMainWifiSummary(null);

            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        WiFi.stopScan();
                    } catch (Exception ignored) {
                    }
                    try {
                        if (WiFi.isConnected()) {
                            WiFi.disconnect();
                        }
                    } catch (Exception ignored) {
                    }
                    ui.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (!wifiEnabled) {
                                setStatus("Wi-Fi is off", TEXT_SECONDARY);
                                invalidateLayout();
                            }
                        }
                    });
                }
            });
            t.setDaemon(true);
            t.start();
        } else {
            refreshConnectionStatusAsync();
            triggerScan();
        }
    }

    private void refreshConnectionStatusAsync() {
        final int gen = scanGeneration;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                boolean supported = safeIsSupported();
                boolean connected = false;
                AccessPointRecord currentAp = null;
                if (supported) {
                    try {
                        connected = WiFi.isConnected();
                        if (connected) {
                            currentAp = WiFi.getAPinfo();
                        }
                    } catch (Exception ignored) {
                    }
                }
                final boolean fSupported = supported;
                final boolean fConnected = connected;
                final AccessPointRecord fAp = currentAp;
                ui.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != scanGeneration) {
                            return;
                        }
                        applyConnectionStatus(fSupported, fConnected, fAp);
                    }
                });
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void applyConnectionStatus(boolean supported, boolean connected, AccessPointRecord currentAp) {
        connectedDetailBox.removeAllView();
        if (!supported) {
            connectedSsid = null;
            setStatus("Wi-Fi is not supported on this device", TEXT_ERROR);
            ui.updateMainWifiSummary(null);
            invalidateLayout();
            return;
        }
        if (connected && currentAp != null) {
            String ssid = safeSsid(currentAp.getSsid());
            connectedSsid = ssid;
            setStatus("Connected to " + ssid, TEXT_SUCCESS);
            ui.updateMainWifiSummary(ssid);

            StackView infoBox = new StackView();
            infoBox.setOrientation(Orientation.NONE);
            infoBox.setHeight(View.WRAP_CONTENT);
            infoBox.setBackground(ROW_BG);
            infoBox.setCornerRadius(8);
            infoBox.setMargin(10, 0, 10, 10);

            StackView detailsCol = new StackView();
            detailsCol.setOrientation(Orientation.VERTICAL);
            detailsCol.setWidth(View.WRAP_CONTENT);
            detailsCol.setHeight(View.WRAP_CONTENT);
            detailsCol.setMargin(10, 8, 10, 8);
            detailsCol.setHorizontalAlignment(HorizontalAlignment.LEFT);
            detailsCol.setVerticalAlignment(VerticalAlignment.CENTER);

            TextView line1 = new TextView();
            line1.setText(ssid + "  (" + formatAuthMode(currentAp.getAuthMode()) + ")");
            line1.setTextColor(TEXT_PRIMARY);
            detailsCol.addView(line1);

            TextView line2 = new TextView();
            line2.setText("Signal: " + currentAp.getRssi() + " dBm   MAC: " + formatMac(currentAp.getMac()));
            line2.setTextColor(TEXT_SECONDARY);
            line2.setMargin(0, 3, 0, 0);
            detailsCol.addView(line2);
            infoBox.addView(detailsCol);

            Button discBtn = new Button();
            discBtn.setText("Disconnect");
            discBtn.setWidth(112);
            discBtn.setHeight(30);
            discBtn.setMargin(0, 0, 10, 0);
            discBtn.setBackground(0xFFC62828);
            discBtn.setPressedBackground(0xFF8E0000);
            discBtn.setHorizontalAlignment(HorizontalAlignment.RIGHT);
            discBtn.setVerticalAlignment(VerticalAlignment.CENTER);
            discBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    disconnectCurrent();
                }
            });
            infoBox.addView(discBtn);
            connectedDetailBox.addView(infoBox);
        } else {
            connectedSsid = null;
            if (wifiEnabled && !scanning && !connecting) {
                setStatus("Not connected", TEXT_SECONDARY);
            }
            ui.updateMainWifiSummary(null);
        }
        if (lastRecords != null && wifiEnabled) {
            renderNetworks(lastRecords);
        }
        invalidateLayout();
    }

    private void triggerScan() {
        if (!wifiEnabled) {
            setToggleChecked(true);
            wifiEnabled = true;
        }
        if (!safeIsSupported()) {
            setStatus("Wi-Fi is not supported on this device", TEXT_ERROR);
            renderEmptyNetworks("Hardware Wi-Fi interface is unavailable.");
            return;
        }
        if (scanning) {
            return;
        }

        scanning = true;
        final int gen = ++scanGeneration;
        scanBtn.setText("Scanning");
        networksCountLabel.setText("Scanning...");
        if (connectedSsid == null) {
            setStatus("Scanning for Wi-Fi networks...", TEXT_SECONDARY);
        }
        if (lastRecords == null || lastRecords.length == 0) {
            renderEmptyNetworks("Scanning for nearby networks...");
        }

        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                AccessPointRecord[] scanned = null;
                AccessPointRecord currentAp = null;
                boolean connected = false;
                String errMsg = null;

                try {
                    connected = WiFi.isConnected();
                    if (connected) {
                        currentAp = WiFi.getAPinfo();
                    }
                } catch (Exception ignored) {
                }

                try {
                    scanned = WiFi.scanNetworks();
                } catch (Exception ex) {
                    errMsg = ex.getMessage();
                    if (errMsg == null || errMsg.length() == 0) {
                        errMsg = ex.getClass().getSimpleName();
                    }
                }

                final AccessPointRecord[] fScanned = scanned;
                final AccessPointRecord fAp = currentAp;
                final boolean fConnected = connected;
                final String fErr = errMsg;

                ui.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != scanGeneration || !wifiEnabled) {
                            return;
                        }
                        scanning = false;
                        scanBtn.setText("Scan");
                        applyConnectionStatus(true, fConnected, fAp);

                        if (fErr != null) {
                            lastRecords = null;
                            networksCountLabel.setText("Error");
                            if (!fConnected) {
                                setStatus("Scan unavailable (" + fErr + ")", TEXT_ERROR);
                            }
                            renderEmptyNetworks("Could not scan Wi-Fi networks: " + fErr
                                    + ". Tap Scan to retry or Manual to connect.");
                            invalidateLayout();
                            return;
                        }

                        AccessPointRecord[] sorted = sortAndClean(fScanned);
                        lastRecords = sorted;
                        if (sorted.length == 0) {
                            networksCountLabel.setText("0 found");
                            if (!fConnected) {
                                setStatus("No networks found", TEXT_SECONDARY);
                            }
                            renderEmptyNetworks("No Wi-Fi networks found. Tap Scan to refresh.");
                        } else {
                            networksCountLabel.setText(sorted.length + (sorted.length == 1 ? " network" : " networks"));
                            if (!fConnected) {
                                setStatus("Select a network to connect", TEXT_SECONDARY);
                            }
                            renderNetworks(sorted);
                        }
                        invalidateLayout();
                    }
                });
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void renderEmptyNetworks(String msg) {
        networksList.removeAllView();
        TextView info = new TextView();
        info.setText(msg);
        info.setTextColor(TEXT_SECONDARY);
        info.setMargin(12, 8, 12, 10);
        info.setHorizontalAlignment(HorizontalAlignment.LEFT);
        networksList.addView(info);
        invalidateLayout();
    }

    private void renderNetworks(AccessPointRecord[] records) {
        networksList.removeAllView();
        if (records == null || records.length == 0) {
            renderEmptyNetworks("No Wi-Fi networks found.");
            return;
        }
        for (int i = 0; i < records.length; i++) {
            final AccessPointRecord ap = records[i];
            final String ssid = safeSsid(ap.getSsid());
            final WiFiAuthMode auth = ap.getAuthMode();
            final boolean isCurr = connectedSsid != null && connectedSsid.equals(ssid);

            ClickableRow row = new ClickableRow();
            row.setRowBackgrounds(ROW_BG, ROW_PRESSED_BG);
            row.setCornerRadius(8);
            row.setMargin(8, 2, 8, 2);

            StackView leftCol = new StackView();
            leftCol.setOrientation(Orientation.VERTICAL);
            leftCol.setWidth(View.WRAP_CONTENT);
            leftCol.setHeight(View.WRAP_CONTENT);
            leftCol.setMargin(12, 8, 10, 8);
            leftCol.setHorizontalAlignment(HorizontalAlignment.LEFT);
            leftCol.setVerticalAlignment(VerticalAlignment.CENTER);

            TextView ssidLbl = new TextView();
            ssidLbl.setText(ssid.length() > 0 ? ssid : "<Hidden Network>");
            ssidLbl.setTextColor(isCurr ? PRIMARY_BLUE : TEXT_PRIMARY);
            leftCol.addView(ssidLbl);

            TextView metaLbl = new TextView();
            metaLbl.setText(formatAuthMode(auth) + "  |  " + ap.getRssi() + " dBm  " + formatSignalBars(ap.getRssi()));
            metaLbl.setTextColor(TEXT_SECONDARY);
            metaLbl.setMargin(0, 3, 0, 0);
            leftCol.addView(metaLbl);
            row.addView(leftCol);

            StackView rightCol = new StackView();
            rightCol.setOrientation(Orientation.HORIZONTAL);
            rightCol.setWidth(View.WRAP_CONTENT);
            rightCol.setHeight(View.WRAP_CONTENT);
            rightCol.setMargin(10, 8, 12, 8);
            rightCol.setHorizontalAlignment(HorizontalAlignment.RIGHT);
            rightCol.setVerticalAlignment(VerticalAlignment.CENTER);

            TextView badge = new TextView();
            if (isCurr) {
                badge.setText("Connected");
                badge.setTextColor(PRIMARY_BLUE);
            } else if (auth == WiFiAuthMode.OPEN) {
                badge.setText("[Open]");
                badge.setTextColor(TEXT_SUCCESS);
            } else {
                badge.setText("[Lock]");
                badge.setTextColor(TEXT_SECONDARY);
            }
            rightCol.addView(badge);

            TextView chevron = new TextView();
            chevron.setText("  >");
            chevron.setTextColor(TEXT_SECONDARY);
            rightCol.addView(chevron);
            row.addView(rightCol);

            row.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    onNetworkRowClicked(ap, isCurr);
                }
            });
            networksList.addView(row);
        }
        invalidateLayout();
    }

    private void onNetworkRowClicked(final AccessPointRecord ap, boolean isCurrent) {
        final String ssid = safeSsid(ap.getSsid());
        if (isCurrent) {
            String msg = "SSID: " + ssid
                    + "\nSecurity: " + formatAuthMode(ap.getAuthMode())
                    + "\nSignal: " + ap.getRssi() + " dBm"
                    + "\nMAC: " + formatMac(ap.getMac());
            WifiConfirmDialog dlg = new WifiConfirmDialog(
                    "Connected Network", msg, "Disconnect", "Close",
                    0xFFC62828, 0xFF8E0000,
                    new WifiConfirmDialog.Listener() {
                        @Override
                        public void onConfirm() {
                            ui.hideMenu();
                            disconnectCurrent();
                        }

                        @Override
                        public void onCancel() {
                            ui.hideMenu();
                        }
                    });
            ui.showMenu(dlg, true);
            return;
        }

        if (ssid.length() == 0) {
            openManualConnectDialog();
            return;
        }

        WiFiAuthMode auth = ap.getAuthMode();
        if (auth == WiFiAuthMode.OPEN) {
            WifiConfirmDialog dlg = new WifiConfirmDialog(
                    "Connect to Open Network",
                    "Network: " + ssid + "\nSecurity: OPEN (no password)\nSignal: " + ap.getRssi() + " dBm",
                    "Connect", "Cancel", 0, 0,
                    new WifiConfirmDialog.Listener() {
                        @Override
                        public void onConfirm() {
                            ui.hideMenu();
                            connectAsync(ssid, null, WiFiAuthMode.OPEN);
                        }

                        @Override
                        public void onCancel() {
                            ui.hideMenu();
                        }
                    });
            ui.showMenu(dlg, true);
            return;
        }

        WifiInputDialog dlg = new WifiInputDialog(
                WifiInputDialog.MODE_CONNECT, ssid, auth,
                new WifiInputDialog.Listener() {
                    @Override
                    public void onSubmit(String submitSsid, String password, WiFiAuthMode submitAuth) {
                        ui.hideMenu();
                        connectAsync(submitSsid, password, submitAuth);
                    }

                    @Override
                    public void onCancel() {
                        ui.hideMenu();
                    }
                });
        ui.showInputDialog(dlg);
    }

    private void openManualConnectDialog() {
        if (!safeIsSupported()) {
            setStatus("Wi-Fi is not supported on this device", TEXT_ERROR);
            return;
        }
        WifiInputDialog dlg = new WifiInputDialog(
                WifiInputDialog.MODE_MANUAL, "", WiFiAuthMode.WPA2_PSK,
                new WifiInputDialog.Listener() {
                    @Override
                    public void onSubmit(String ssid, String password, WiFiAuthMode authMode) {
                        ui.hideMenu();
                        if (!wifiEnabled) {
                            wifiEnabled = true;
                            setToggleChecked(true);
                        }
                        connectAsync(ssid, password, authMode);
                    }

                    @Override
                    public void onCancel() {
                        ui.hideMenu();
                    }
                });
        ui.showInputDialog(dlg);
    }

    private void onSoftApButtonClicked() {
        if (softApActive) {
            WifiConfirmDialog dlg = new WifiConfirmDialog(
                    "Stop Hotspot (SoftAP)",
                    "Stop broadcasting \"" + safeSsid(softApSsid) + "\"?",
                    "Stop AP", "Cancel",
                    0xFFC62828, 0xFF8E0000,
                    new WifiConfirmDialog.Listener() {
                        @Override
                        public void onConfirm() {
                            ui.hideMenu();
                            stopSoftApAsync();
                        }

                        @Override
                        public void onCancel() {
                            ui.hideMenu();
                        }
                    });
            ui.showMenu(dlg, true);
            return;
        }

        if (!safeIsSupported()) {
            softApStatusLabel.setText("Not supported");
            softApStatusLabel.setTextColor(TEXT_ERROR);
            return;
        }

        WifiInputDialog dlg = new WifiInputDialog(
                WifiInputDialog.MODE_SOFTAP, "FlintOS-AP", WiFiAuthMode.WPA2_PSK,
                new WifiInputDialog.Listener() {
                    @Override
                    public void onSubmit(String ssid, String password, WiFiAuthMode authMode) {
                        ui.hideMenu();
                        startSoftApAsync(ssid, password, authMode);
                    }

                    @Override
                    public void onCancel() {
                        ui.hideMenu();
                    }
                });
        ui.showInputDialog(dlg);
    }

    private void connectAsync(final String ssid, final String password, final WiFiAuthMode authMode) {
        if (connecting) {
            return;
        }
        connecting = true;
        final int gen = ++connectGeneration;
        setStatus("Connecting to " + ssid + "...", TEXT_SECONDARY);

        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                String errMsg = null;
                boolean connected = false;
                AccessPointRecord currentAp = null;
                try {
                    if (authMode == WiFiAuthMode.OPEN) {
                        WiFi.connect(ssid);
                    } else {
                        WiFi.connect(ssid, password, authMode);
                    }
                    // connect() may return before association completes: poll briefly.
                    for (int i = 0; i < CONNECT_POLL_COUNT; i++) {
                        connected = WiFi.isConnected();
                        if (connected) {
                            break;
                        }
                        Thread.sleep(CONNECT_POLL_MS);
                    }
                    if (connected) {
                        currentAp = WiFi.getAPinfo();
                    }
                } catch (Exception ex) {
                    errMsg = ex.getMessage();
                    if (errMsg == null || errMsg.length() == 0) {
                        errMsg = ex.getClass().getSimpleName();
                    }
                }

                final String fErr = errMsg;
                final boolean fConnected = connected;
                final AccessPointRecord fAp = currentAp;
                ui.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        connecting = false;
                        if (gen != connectGeneration || !wifiEnabled) {
                            return;
                        }
                        if (fErr != null) {
                            setStatus("Failed to connect to " + ssid + ": " + fErr, TEXT_ERROR);
                            invalidateLayout();
                            return;
                        }
                        applyConnectionStatus(true, fConnected, fAp);
                        if (!fConnected) {
                            setStatus("Could not connect to " + ssid
                                    + (authMode == WiFiAuthMode.OPEN ? "" : " (check the password)"), TEXT_ERROR);
                        }
                    }
                });
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void disconnectCurrent() {
        setStatus("Disconnecting...", TEXT_SECONDARY);
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    WiFi.disconnect();
                } catch (Exception ignored) {
                }
                ui.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        connectedSsid = null;
                        connectedDetailBox.removeAllView();
                        setStatus(wifiEnabled ? "Disconnected" : "Wi-Fi is off", TEXT_SECONDARY);
                        ui.updateMainWifiSummary(null);
                        if (lastRecords != null && wifiEnabled) {
                            renderNetworks(lastRecords);
                        }
                        invalidateLayout();
                    }
                });
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void startSoftApAsync(final String ssid, final String password, final WiFiAuthMode authMode) {
        softApStatusLabel.setText("Starting " + ssid + "...");
        softApStatusLabel.setTextColor(TEXT_SECONDARY);
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                String errMsg = null;
                try {
                    if (authMode == WiFiAuthMode.OPEN) {
                        WiFi.softAP(ssid);
                    } else {
                        WiFi.softAP(ssid, password, authMode);
                    }
                } catch (Exception ex) {
                    errMsg = ex.getMessage();
                    if (errMsg == null || errMsg.length() == 0) {
                        errMsg = ex.getClass().getSimpleName();
                    }
                }
                final String fErr = errMsg;
                ui.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (fErr != null) {
                            softApActive = false;
                            softApSsid = null;
                            softApBtn.setText("Setup");
                            softApStatusLabel.setText("Failed: " + fErr);
                            softApStatusLabel.setTextColor(TEXT_ERROR);
                        } else {
                            softApActive = true;
                            softApSsid = ssid;
                            softApBtn.setText("Stop");
                            softApStatusLabel.setText("Active: " + ssid + " (" + formatAuthMode(authMode) + ")");
                            softApStatusLabel.setTextColor(TEXT_SUCCESS);
                        }
                        invalidateLayout();
                    }
                });
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void stopSoftApAsync() {
        softApStatusLabel.setText("Stopping...");
        softApStatusLabel.setTextColor(TEXT_SECONDARY);
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    WiFi.softAPdisconnect();
                } catch (Exception ignored) {
                }
                ui.runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        softApActive = false;
                        softApSsid = null;
                        softApBtn.setText("Setup");
                        softApStatusLabel.setText("Off");
                        softApStatusLabel.setTextColor(TEXT_SECONDARY);
                        invalidateLayout();
                    }
                });
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void setToggleChecked(boolean checked) {
        updatingToggle = true;
        try {
            wifiToggle.setChecked(checked);
        } finally {
            updatingToggle = false;
        }
    }

    private void setStatus(String text, int color) {
        statusLabel.setText(text);
        statusLabel.setTextColor(color);
    }

    private static boolean safeIsSupported() {
        try {
            return WiFi.isSupported();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static AccessPointRecord[] sortAndClean(AccessPointRecord[] input) {
        if (input == null || input.length == 0) {
            return new AccessPointRecord[0];
        }
        int valid = 0;
        for (int i = 0; i < input.length; i++) {
            if (input[i] != null) {
                valid++;
            }
        }
        AccessPointRecord[] out = new AccessPointRecord[valid];
        int idx = 0;
        for (int i = 0; i < input.length; i++) {
            if (input[i] != null) {
                out[idx++] = input[i];
            }
        }
        // Sort strongest RSSI first
        for (int i = 0; i < out.length - 1; i++) {
            for (int j = i + 1; j < out.length; j++) {
                if (out[j].getRssi() > out[i].getRssi()) {
                    AccessPointRecord tmp = out[i];
                    out[i] = out[j];
                    out[j] = tmp;
                }
            }
        }
        return out;
    }

    private static String safeSsid(String s) {
        return s != null ? s : "";
    }

    public static String formatAuthMode(WiFiAuthMode mode) {
        if (mode == null) {
            return "UNKNOWN";
        }
        switch (mode) {
            case OPEN:
                return "OPEN";
            case WEP:
                return "WEP";
            case WPA_PSK:
                return "WPA";
            case WPA2_PSK:
                return "WPA2";
            case WPA_WPA2_PSK:
                return "WPA/WPA2";
            case ENTERPRISE:
                return "Enterprise";
            case WPA2_ENTERPRISE:
                return "WPA2-Ent";
            case WPA3_PSK:
                return "WPA3";
            case WPA2_WPA3_PSK:
                return "WPA2/WPA3";
            default:
                return mode.name();
        }
    }

    private static String formatSignalBars(byte rssi) {
        if (rssi >= -55) {
            return "[||||]";
        }
        if (rssi >= -67) {
            return "[||| ]";
        }
        if (rssi >= -78) {
            return "[||  ]";
        }
        return "[|   ]";
    }

    private static String formatMac(byte[] mac) {
        if (mac == null || mac.length < 6) {
            return "00:00:00:00:00:00";
        }
        StringBuilder sb = new StringBuilder(17);
        for (int i = 0; i < 6; i++) {
            if (i > 0) {
                sb.append(':');
            }
            int b = mac[i] & 0xFF;
            if (b < 16) {
                sb.append('0');
            }
            sb.append(Integer.toHexString(b).toUpperCase());
        }
        return sb.toString();
    }
}
