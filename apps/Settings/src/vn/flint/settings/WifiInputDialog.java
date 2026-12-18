package vn.flint.settings;

import flint.media.Display;
import flint.net.wifi.WiFiAuthMode;
import flint.ui.Button;
import flint.ui.EditText;
import flint.ui.HorizontalAlignment;
import flint.ui.KeyEvent;
import flint.ui.OnClickListener;
import flint.ui.Orientation;
import flint.ui.StackView;
import flint.ui.TextView;
import flint.ui.Theme;
import flint.ui.VerticalAlignment;
import flint.ui.View;

public class WifiInputDialog extends StackView {
    public static final int MODE_CONNECT = 0;
    public static final int MODE_MANUAL = 1;
    public static final int MODE_SOFTAP = 2;

    public interface Listener {
        void onSubmit(String ssid, String password, WiFiAuthMode authMode);
        void onCancel();
    }

    private static final int DESIGN_WIDTH = 740;

    /*
     * Display-only field. The framework EditText is focusable and would open
     * the system VirtualKeyboard and edit its own text on tap; this dialog
     * keeps the real SSID/password in Java strings, renders placeholders and a
     * "****" mask with setText, and takes input from its own keyboard.
     */
    private static final class LabelField extends EditText {
        @Override
        protected boolean isFocusable() {
            return false;
        }
    }

    private static final WiFiAuthMode[] CLIENT_AUTH_MODES = new WiFiAuthMode[] {
        WiFiAuthMode.WPA2_PSK,
        WiFiAuthMode.WPA_WPA2_PSK,
        WiFiAuthMode.WPA_PSK,
        WiFiAuthMode.WPA3_PSK,
        WiFiAuthMode.WEP,
        WiFiAuthMode.OPEN
    };

    private static final WiFiAuthMode[] AP_AUTH_MODES = new WiFiAuthMode[] {
        WiFiAuthMode.WPA2_PSK,
        WiFiAuthMode.OPEN
    };

    private static final String[] ROW1_LOWER = { "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "<-" };
    private static final String[] ROW2_LOWER = { "q", "w", "e", "r", "t", "y", "u", "i", "o", "p" };
    private static final String[] ROW3_LOWER = { "a", "s", "d", "f", "g", "h", "j", "k", "l" };
    private static final String[] ROW4_LOWER = { "Shift", "z", "x", "c", "v", "b", "n", "m", "Clr" };

    private static final String[] ROW1_UPPER = { "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "<-" };
    private static final String[] ROW2_UPPER = { "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P" };
    private static final String[] ROW3_UPPER = { "A", "S", "D", "F", "G", "H", "J", "K", "L" };
    private static final String[] ROW4_UPPER = { "Shift", "Z", "X", "C", "V", "B", "N", "M", "Clr" };

    private static final String[] ROW1_SYM = { "!", "@", "#", "$", "%", "^", "&", "*", "(", ")", "<-" };
    private static final String[] ROW2_SYM = { "-", "_", "=", "+", "[", "]", "{", "}", "|", "\\" };
    private static final String[] ROW3_SYM = { ";", ":", "'", "\"", ",", ".", "<", ">", "/" };
    private static final String[] ROW4_SYM = { "ABC", "?", "~", "`", ".", "-", "_", "@", "Clr" };

    private final int mode;
    private final Listener listener;

    private String ssidText;
    private String passwordText;
    private WiFiAuthMode authMode;
    private int authIndex;
    private boolean focusPassword;
    private boolean showPassword;
    private boolean shiftActive;
    private boolean symbolPage;

    private int dialogWidth;
    private EditText ssidEdit;
    private EditText passwordEdit;
    private Button showPassBtn;
    private Button authBtn;
    private TextView errorView;

    private Button[] row1Buttons;
    private Button[] row2Buttons;
    private Button[] row3Buttons;
    private Button[] row4Buttons;
    private Button symToggleBtn;

    public WifiInputDialog(int mode, String initialSsid, WiFiAuthMode initialAuth, Listener listener) {
        this.mode = mode;
        this.listener = listener;
        this.ssidText = initialSsid != null ? initialSsid : "";
        this.passwordText = "";
        this.authMode = initialAuth != null ? initialAuth : WiFiAuthMode.WPA2_PSK;
        this.focusPassword = (mode == MODE_CONNECT);
        this.showPassword = false;
        this.shiftActive = false;
        this.symbolPage = false;

        this.authIndex = 0;
        WiFiAuthMode[] modes = getAvailableModes();
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == this.authMode) {
                this.authIndex = i;
                break;
            }
        }

        buildUI();
        refreshFields();
        refreshKeyboardLabels();
    }

    private WiFiAuthMode[] getAvailableModes() {
        return mode == MODE_SOFTAP ? AP_AUTH_MODES : CLIENT_AUTH_MODES;
    }

    private void buildUI() {
        // Designed for 800x480; shrink to fit narrower screens.
        dialogWidth = Math.min(DESIGN_WIDTH, Display.getPrimaryWidth() - 16);
        setWidth(dialogWidth);
        setHeight(View.WRAP_CONTENT);
        setOrientation(Orientation.VERTICAL);
        setCornerRadius(10);
        setBackground(0xFF1E1E1E);
        int borderCol = Theme.getProperty("borderColor");
        setBorderColor(borderCol);

        // Title + Auth bar
        StackView titleRow = new StackView();
        titleRow.setOrientation(Orientation.NONE);
        titleRow.setHeight(View.WRAP_CONTENT);
        titleRow.setMargin(12, 10, 12, 4);

        TextView titleView = new TextView();
        if (mode == MODE_CONNECT) {
            titleView.setText("Connect to " + (ssidText.length() > 0 ? ssidText : "<Hidden>"));
        } else if (mode == MODE_SOFTAP) {
            titleView.setText("Hotspot (SoftAP) Setup");
        } else {
            titleView.setText("Add Wi-Fi Network");
        }
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setHorizontalAlignment(HorizontalAlignment.LEFT);
        titleView.setVerticalAlignment(VerticalAlignment.CENTER);
        titleRow.addView(titleView);

        if (mode == MODE_CONNECT) {
            TextView authLabel = new TextView();
            authLabel.setText(WifiSettingsView.formatAuthMode(authMode));
            authLabel.setTextColor(0xFFAAAAAA);
            authLabel.setHorizontalAlignment(HorizontalAlignment.RIGHT);
            authLabel.setVerticalAlignment(VerticalAlignment.CENTER);
            titleRow.addView(authLabel);
        } else {
            authBtn = new Button();
            authBtn.setText(WifiSettingsView.formatAuthMode(authMode));
            authBtn.setWidth(scaled(140));
            authBtn.setHeight(28);
            authBtn.setBackground(0xFF2B2B2B);
            authBtn.setPressedBackground(0xFF3E3E3E);
            authBtn.setHorizontalAlignment(HorizontalAlignment.RIGHT);
            authBtn.setVerticalAlignment(VerticalAlignment.CENTER);
            authBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    cycleAuthMode();
                }
            });
            titleRow.addView(authBtn);
        }
        addView(titleRow);

        // SSID input row (for manual / softAP)
        if (mode != MODE_CONNECT) {
            StackView ssidRow = new StackView();
            ssidRow.setOrientation(Orientation.HORIZONTAL);
            ssidRow.setHeight(View.WRAP_CONTENT);
            ssidRow.setMargin(12, 3, 12, 3);

            TextView ssidLbl = new TextView();
            ssidLbl.setText("SSID");
            ssidLbl.setWidth(scaled(84));
            ssidLbl.setTextColor(0xFFAAAAAA);
            ssidLbl.setVerticalAlignment(VerticalAlignment.CENTER);
            ssidRow.addView(ssidLbl);

            ssidEdit = new LabelField();
            ssidEdit.setWidth(View.MATCH_PARENT);
            ssidEdit.setHeight(32);
            ssidEdit.setPadding(8, 2, 8, 2);
            ssidEdit.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    focusPassword = false;
                    refreshFields();
                }
            });
            ssidRow.addView(ssidEdit);
            addView(ssidRow);
        }

        // Password input row
        StackView passRow = new StackView();
        passRow.setOrientation(Orientation.HORIZONTAL);
        passRow.setHeight(View.WRAP_CONTENT);
        passRow.setMargin(12, 3, 12, 2);

        TextView passLbl = new TextView();
        passLbl.setText("Pass");
        passLbl.setWidth(scaled(84));
        passLbl.setTextColor(0xFFAAAAAA);
        passLbl.setVerticalAlignment(VerticalAlignment.CENTER);
        passRow.addView(passLbl);

        passwordEdit = new LabelField();
        passwordEdit.setWidth(View.MATCH_PARENT);
        passwordEdit.setHeight(32);
        passwordEdit.setPadding(8, 2, 8, 2);
        passwordEdit.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                focusPassword = true;
                refreshFields();
            }
        });
        passRow.addView(passwordEdit);

        showPassBtn = new Button();
        showPassBtn.setText("Show");
        showPassBtn.setWidth(scaled(72));
        showPassBtn.setHeight(32);
        showPassBtn.setMargin(6, 0, 0, 0);
        showPassBtn.setBackground(0xFF2B2B2B);
        showPassBtn.setPressedBackground(0xFF3E3E3E);
        showPassBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showPassword = !showPassword;
                showPassBtn.setText(showPassword ? "Hide" : "Show");
                refreshFields();
            }
        });
        passRow.addView(showPassBtn);
        addView(passRow);

        // Validation / status line
        errorView = new TextView();
        errorView.setText(" ");
        errorView.setTextColor(0xFFFF6B6B);
        errorView.setMargin(12, 2, 12, 2);
        errorView.setHorizontalAlignment(HorizontalAlignment.LEFT);
        addView(errorView);

        // On-screen keyboard rows
        row1Buttons = buildKeyboardRow(ROW1_LOWER.length);
        row2Buttons = buildKeyboardRow(ROW2_LOWER.length);
        row3Buttons = buildKeyboardRow(ROW3_LOWER.length);
        row4Buttons = buildKeyboardRow(ROW4_LOWER.length);

        // Bottom control row: [Sym] [Space] [Cancel] [Connect]
        StackView bottomRow = new StackView();
        bottomRow.setOrientation(Orientation.HORIZONTAL);
        bottomRow.setHeight(View.WRAP_CONTENT);
        bottomRow.setMargin(10, 4, 10, 10);

        symToggleBtn = createKeyButton("!@#", scaled(92));
        symToggleBtn.setBackground(0xFF333333);
        symToggleBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                symbolPage = !symbolPage;
                refreshKeyboardLabels();
            }
        });
        bottomRow.addView(symToggleBtn);

        Button spaceBtn = createKeyButton("Space", View.MATCH_PARENT);
        spaceBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                appendText(" ");
            }
        });
        bottomRow.addView(spaceBtn);

        Button cancelBtn = createKeyButton("Cancel", scaled(110));
        cancelBtn.setBackground(0xFF333333);
        cancelBtn.setPressedBackground(0xFF4A4A4A);
        cancelBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onCancel();
                }
            }
        });
        bottomRow.addView(cancelBtn);

        Button submitBtn = createKeyButton(mode == MODE_SOFTAP ? "Start AP" : "Connect", scaled(128));
        submitBtn.setBackground(0xFF2196F3);
        submitBtn.setPressedBackground(0xFF1976BE);
        submitBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                submit();
            }
        });
        bottomRow.addView(submitBtn);

        addView(bottomRow);
    }

    private int scaled(int designW) {
        return designW * dialogWidth / DESIGN_WIDTH;
    }

    private Button[] buildKeyboardRow(int count) {
        StackView row = new StackView();
        row.setOrientation(Orientation.HORIZONTAL);
        row.setHeight(View.WRAP_CONTENT);
        row.setMargin(10, 2, 10, 2);

        Button[] btns = new Button[count];
        for (int i = 0; i < count; i++) {
            final int keyIndex = i;
            Button btn = createKeyButton("", View.MATCH_PARENT);
            btn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    onKeyButtonClicked(btns[keyIndex].getText());
                }
            });
            btns[i] = btn;
            row.addView(btn);
        }
        addView(row);
        return btns;
    }

    private Button createKeyButton(String text, int width) {
        Button b = new Button();
        b.setText(text);
        b.setWidth(width);
        b.setHeight(34);
        b.setMargin(2, 1, 2, 1);
        b.setBackground(0xFF2B2B2B);
        b.setPressedBackground(0xFF42A5F5);
        b.setBorderColor(0xFF3E3E3E);
        b.setCornerRadius(6);
        return b;
    }

    private void onKeyButtonClicked(String label) {
        if (label == null) {
            return;
        }
        if ("<-".equals(label)) {
            backspace();
            return;
        }
        if ("Clr".equals(label)) {
            clearActiveField();
            return;
        }
        if ("Shift".equals(label)) {
            shiftActive = !shiftActive;
            refreshKeyboardLabels();
            return;
        }
        if ("ABC".equals(label)) {
            symbolPage = false;
            refreshKeyboardLabels();
            return;
        }
        appendText(label);
        if (shiftActive && !symbolPage) {
            shiftActive = false;
            refreshKeyboardLabels();
        }
    }

    private void refreshKeyboardLabels() {
        String[] r1;
        String[] r2;
        String[] r3;
        String[] r4;
        if (symbolPage) {
            r1 = ROW1_SYM;
            r2 = ROW2_SYM;
            r3 = ROW3_SYM;
            r4 = ROW4_SYM;
            symToggleBtn.setText("ABC");
        } else if (shiftActive) {
            r1 = ROW1_UPPER;
            r2 = ROW2_UPPER;
            r3 = ROW3_UPPER;
            r4 = ROW4_UPPER;
            symToggleBtn.setText("!@#");
        } else {
            r1 = ROW1_LOWER;
            r2 = ROW2_LOWER;
            r3 = ROW3_LOWER;
            r4 = ROW4_LOWER;
            symToggleBtn.setText("!@#");
        }

        applyLabels(row1Buttons, r1);
        applyLabels(row2Buttons, r2);
        applyLabels(row3Buttons, r3);
        applyLabels(row4Buttons, r4);

        if (!symbolPage) {
            row4Buttons[0].setBackground(shiftActive ? 0xFF2196F3 : 0xFF3A3A3A);
        } else {
            row4Buttons[0].setBackground(0xFF3A3A3A);
        }
        row1Buttons[row1Buttons.length - 1].setBackground(0xFF3A3A3A);
        row4Buttons[row4Buttons.length - 1].setBackground(0xFF3A3A3A);
    }

    private static void applyLabels(Button[] btns, String[] labels) {
        for (int i = 0; i < btns.length && i < labels.length; i++) {
            btns[i].setText(labels[i]);
        }
    }

    private void cycleAuthMode() {
        WiFiAuthMode[] modes = getAvailableModes();
        authIndex = (authIndex + 1) % modes.length;
        authMode = modes[authIndex];
        if (authBtn != null) {
            authBtn.setText(WifiSettingsView.formatAuthMode(authMode));
        }
        if (authMode == WiFiAuthMode.OPEN && mode != MODE_CONNECT && ssidEdit != null) {
            focusPassword = false;
        }
        errorView.setText(" ");
        refreshFields();
    }

    private void appendText(String ch) {
        errorView.setText(" ");
        if (focusPassword || ssidEdit == null) {
            if (passwordText.length() < 64) {
                passwordText = passwordText + ch;
            }
        } else {
            if (ssidText.length() < 32) {
                ssidText = ssidText + ch;
            }
        }
        refreshFields();
    }

    private void backspace() {
        errorView.setText(" ");
        if (focusPassword || ssidEdit == null) {
            if (passwordText.length() > 0) {
                passwordText = passwordText.substring(0, passwordText.length() - 1);
            }
        } else {
            if (ssidText.length() > 0) {
                ssidText = ssidText.substring(0, ssidText.length() - 1);
            }
        }
        refreshFields();
    }

    private void clearActiveField() {
        errorView.setText(" ");
        if (focusPassword || ssidEdit == null) {
            passwordText = "";
        } else {
            ssidText = "";
        }
        refreshFields();
    }

    private void refreshFields() {
        int focusCol = 0xFF2196F3;
        int normalCol = Theme.getProperty("borderColor");

        if (ssidEdit != null) {
            ssidEdit.setText(ssidText.length() > 0 ? ssidText : "(tap to enter SSID)");
            ssidEdit.setTextColor(ssidText.length() > 0 ? 0xFFE0E0E0 : 0xFF787878);
            ssidEdit.setBorderColor(!focusPassword ? focusCol : normalCol);
        }

        if (authMode == WiFiAuthMode.OPEN && mode != MODE_CONNECT) {
            passwordEdit.setText("(no password for OPEN)");
            passwordEdit.setTextColor(0xFF787878);
        } else if (passwordText.length() == 0) {
            passwordEdit.setText("(enter password)");
            passwordEdit.setTextColor(0xFF787878);
        } else if (showPassword) {
            passwordEdit.setText(passwordText);
            passwordEdit.setTextColor(0xFFE0E0E0);
        } else {
            passwordEdit.setText(maskText(passwordText.length()));
            passwordEdit.setTextColor(0xFFE0E0E0);
        }
        passwordEdit.setBorderColor(focusPassword ? focusCol : normalCol);
    }

    private static String maskText(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append('*');
        }
        return sb.toString();
    }

    private void submit() {
        if (ssidText.length() == 0 || ssidText.length() > 32) {
            errorView.setText("SSID must be 1 to 32 characters");
            return;
        }
        if (authMode != WiFiAuthMode.OPEN) {
            if (passwordText.length() == 0) {
                errorView.setText("Password is required");
                focusPassword = true;
                refreshFields();
                return;
            }
            if (requiresPskLength(authMode) && passwordText.length() < 8) {
                errorView.setText(mode == MODE_SOFTAP
                        ? "Hotspot password must be at least 8 characters"
                        : "Password must be at least 8 characters");
                focusPassword = true;
                refreshFields();
                return;
            }
            if (passwordText.length() > 64) {
                errorView.setText("Password must be at most 64 characters");
                return;
            }
        }
        if (listener != null) {
            String passToSend = (authMode == WiFiAuthMode.OPEN) ? null : passwordText;
            listener.onSubmit(ssidText, passToSend, authMode);
        }
    }

    /* WPA/WPA2/WPA3 passphrases are 8..63 chars; WEP keys and EAP passwords are not. */
    private static boolean requiresPskLength(WiFiAuthMode auth) {
        switch (auth) {
            case WEP:
            case ENTERPRISE:
            case WPA2_ENTERPRISE:
            case WPA3_ENT_192:
                return false;
            default:
                return true;
        }
    }

    public boolean handleKeyEvent(KeyEvent event) {
        if (event == null || event.getAction() != KeyEvent.ACTION_DOWN) {
            return false;
        }
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK) {
            if (listener != null) {
                listener.onCancel();
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_ENTER) {
            submit();
            return true;
        }
        if (code == KeyEvent.KEYCODE_DEL) {
            backspace();
            return true;
        }
        if (code == KeyEvent.KEYCODE_SPACE) {
            appendText(" ");
            return true;
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            appendText(String.valueOf((char)('0' + (code - KeyEvent.KEYCODE_0))));
            return true;
        }
        if (code >= KeyEvent.KEYCODE_A && code <= KeyEvent.KEYCODE_Z) {
            char base = shiftActive ? 'A' : 'a';
            appendText(String.valueOf((char)(base + (code - KeyEvent.KEYCODE_A))));
            return true;
        }
        if (code == KeyEvent.KEYCODE_MINUS) {
            appendText("-");
            return true;
        }
        if (code == KeyEvent.KEYCODE_EQUALS) {
            appendText("=");
            return true;
        }
        return false;
    }
}
