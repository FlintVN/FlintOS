package vn.flint.settings;

import flint.media.AudioManager;
import flint.media.Display;
import flint.net.wifi.AccessPointRecord;
import flint.net.wifi.WiFi;
import flint.ui.HorizontalAlignment;
import flint.ui.KeyEvent;
import flint.ui.OnClickListener;
import flint.ui.OnSeekBarChangeListener;
import flint.ui.SeekBar;
import flint.ui.VerticalAlignment;
import flint.ui.View;

public class MainUI extends MainUIDesign {
    private WifiSettingsView wifiSettingsView;
    private WifiInputDialog activeInputDialog;
    private boolean showingWifiPage;

    private final OnClickListener exitOnClick = new OnClickListener() {
        @Override
        public void onClick(View v) {
            System.exit(0);
        }
    };

    private final OnClickListener wifiBackOnClick = new OnClickListener() {
        @Override
        public void onClick(View v) {
            showMainPage();
        }
    };

    public MainUI() {
        showingWifiPage = false;

        volumeBar.setValue(AudioManager.getVolume());
        // The slider spans 0..95 and maps to brightness 5..100 (never fully dark).
        brightnessBar.setValue(Display.getBrightness() - 5);

        backButton.setOnClickListener(exitOnClick);
        titleTextView.setOnClickListener(exitOnClick);

        volumeBar.setOnSeekBarChangeListener(new OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, boolean fromUser) {
                AudioManager.setVolume(volumeBar.getValue());
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        brightnessBar.setOnSeekBarChangeListener(new OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, boolean fromUser) {
                Display.setBrightness(brightnessBar.getValue() + 5);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        wifiRow.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showWifiPage();
            }
        });
    }

    @Override
    protected void onStart() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                String connectedSsid = null;
                try {
                    if (WiFi.isSupported() && WiFi.isConnected()) {
                        AccessPointRecord ap = WiFi.getAPinfo();
                        if (ap != null) {
                            connectedSsid = ap.getSsid();
                        }
                    }
                } catch (Exception ignored) {
                }
                final String fSsid = connectedSsid;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        updateMainWifiSummary(fSsid);
                    }
                });
            }
        });
        t.setDaemon(true);
        t.start();
    }

    public void updateMainWifiSummary(String ssid) {
        if (ssid != null && ssid.length() > 0) {
            wifiStatusText.setText(ssid + "  >");
            wifiStatusText.setTextColor(0xFF2196F3);
        } else {
            wifiStatusText.setText(">");
            wifiStatusText.setTextColor(0xFFE0E0E0);
        }
    }

    public void showWifiPage() {
        if (wifiSettingsView == null) {
            wifiSettingsView = new WifiSettingsView(this, wifiBackOnClick);
        }
        showingWifiPage = true;
        pageHost.removeAllView();
        pageHost.addView(wifiSettingsView);
        invalidateLayout();
        wifiSettingsView.onOpen();
    }

    public void showMainPage() {
        hideMenu();
        showingWifiPage = false;
        pageHost.removeAllView();
        pageHost.addView(mainPage);
        invalidateLayout();
    }

    public void showInputDialog(WifiInputDialog dialog) {
        activeInputDialog = dialog;
        showMenu(dialog, false);
    }

    public void showMenu(View view, boolean cancelable) {
        if (cancelable) {
            menuView.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideMenu();
                }
            });
        } else {
            menuView.setOnClickListener(null);
        }
        view.setHorizontalAlignment(HorizontalAlignment.CENTER);
        view.setVerticalAlignment(VerticalAlignment.CENTER);
        menuView.removeAllView();
        menuView.addView(view);
        menuView.setVisible(true);
        invalidateLayout();
    }

    public void hideMenu() {
        activeInputDialog = null;
        menuView.setVisible(false);
        menuView.removeAllView();
        invalidateLayout();
    }

    @Override
    protected void onKeyEvent(KeyEvent event) {
        if (activeInputDialog != null && activeInputDialog.handleKeyEvent(event)) {
            return;
        }
        if (event != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (menuView.getVisible()) {
                hideMenu();
                return;
            }
            if (showingWifiPage) {
                showMainPage();
                return;
            }
            System.exit(0);
        }
    }
}
