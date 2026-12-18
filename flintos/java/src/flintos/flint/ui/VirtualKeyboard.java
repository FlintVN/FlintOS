package flint.ui;

import flint.system.FlintOS;
import flint.media.Display;
import flint.drawing.Font;
import flint.drawing.Color;
import flint.drawing.Graphics;
import flint.system.NativeEvent;

public class VirtualKeyboard extends View implements FrameCallback {
    private static final int DEL_DELAY_1 = 500;
    private static final int DEL_DELAY_2 = 100;

    private static Font keyboardSymbolFont = FlintUI.loadFont("/sys/fonts/keyboard_symbol.font");

    private static char[] keyLowerCase = {
        'q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p', 'a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l', 'z', 'x', 'c', 'v', 'b', 'n', 'm'
    };

    private static char[] keyUpperCase = {
        'Q', 'W', 'E', 'R', 'T', 'Y', 'U', 'I', 'O', 'P', 'A', 'S', 'D', 'F', 'G', 'H', 'J', 'K', 'L', 'Z', 'X', 'C', 'V', 'B', 'N', 'M'
    };

    private static char[] keyNumbersAndSymbols1 = {
        '1', '2', '3', '4', '5', '6', '7', '8', '9', '0', '-', '/', ':', ';', '(', ')', '`', '&', '@', '"', ',', '?', '!', '\'', '[', ']'
    };

    private static char[] keyNumbersAndSymbols2 = {
        '1', '2', '3', '4', '5', '6', '7', '8', '9', '0', '{', '}', '#', '%', '^', '*', '+', '=', '_', '\\', '|', '~', '<', '>', '$', '¥',
    };

    private static class KeyBox {
        public int keyCode;
        public int x;
        public int y;
        public int w;
        public boolean isPress;
        public boolean shift;
    }

    private static final int KEY_CORNER_RADIUS = 4;
    private static final int KEY_MARGIN = 1;
    private static final int KEY_BACKGROUND = 0xFF272727;
    private static final int KEY_PRESS_BACKGROUND = 0xFF1976BE;
    private static final int KEY_TEXT_COLOR = 0xFFE0E0E0;

    private KeyBox[] keys;
    private KeyBox keyPressed;
    private int caps;
    private int layout;

    private int unitH;
    private int txtYOff;
    private int txt123W;
    private int txtABCW;
    private int txtSymW;

    private Font font;

    private boolean deleted = false;
    private int delDelay;
    private int startTime;

    public VirtualKeyboard() {
        keys = new KeyBox[32];
        for (int i = 0; i < keys.length; i++)
            keys[i] = new KeyBox();
        updateKeyCode();
        caps = 1;
        background = Theme.getProperty("backgroundColor");
        font = Theme.getProperty("defaultFont");
        txt123W = font.measureWidth("123");
        txtABCW = font.measureWidth("ABC");
        txtSymW = font.measureWidth("#+=");
    }

    private void updateKeyCode() {
        KeyBox[] keys = this.keys;

        keys[10].shift = false;
        keys[11].shift = false;
        keys[12].shift = false;
        keys[13].shift = false;
        keys[14].shift = false;
        keys[17].shift = false;
        keys[18].shift = false;
        keys[19].shift = false;
        keys[20].shift = false;
        keys[21].shift = false;
        keys[22].shift = false;
        keys[23].shift = false;
        keys[24].shift = false;

        if (layout == 0) {
            int i;
            char[] keyChars = keyUpperCase;
            for (i = 0; i < keyChars.length; i++)
                keys[i].keyCode = (int)keyChars[i] - 36;
            keys[26].keyCode = KeyEvent.KEYCODE_CAPS_LOCK;
            keys[27].keyCode = KeyEvent.KEYCODE_DEL;
            keys[29].keyCode = KeyEvent.KEYCODE_PERIOD;
            keys[30].keyCode = KeyEvent.KEYCODE_SPACE;
            keys[31].keyCode = KeyEvent.KEYCODE_ENTER;
        }
        else {
            for (int i = 0; i < 9; i++)
                keys[i].keyCode = i + 8;
            keys[9].keyCode = KeyEvent.KEYCODE_0;
            if (layout == 1) {
                keys[10].keyCode = KeyEvent.KEYCODE_MINUS;              // '-'
                keys[11].keyCode = KeyEvent.KEYCODE_SLASH;              // '/'
                keys[12].keyCode = KeyEvent.KEYCODE_SEMICOLON;          // ':'
                keys[12].shift = true;
                keys[13].keyCode = KeyEvent.KEYCODE_SEMICOLON;          // ';'
                keys[14].keyCode = KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN;  // '('
                keys[15].keyCode = KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN; // ')'
                keys[16].keyCode = KeyEvent.KEYCODE_GRAVE;              // '`'
                keys[17].keyCode = KeyEvent.KEYCODE_7;                  // '&'
                keys[17].shift = true;
                keys[18].keyCode = KeyEvent.KEYCODE_AT;                 // '@'
                keys[19].keyCode = KeyEvent.KEYCODE_APOSTROPHE;         // '"'
                keys[19].shift = true;
                keys[20].keyCode = KeyEvent.KEYCODE_COMMA;              // ','
                keys[21].keyCode = KeyEvent.KEYCODE_SLASH;              // '?'
                keys[21].shift = true;
                keys[22].keyCode = KeyEvent.KEYCODE_1;                  // '!'
                keys[22].shift = true;
                keys[23].keyCode = KeyEvent.KEYCODE_APOSTROPHE;         // '\''
                keys[24].keyCode = KeyEvent.KEYCODE_LEFT_BRACKET;       // '['
                keys[25].keyCode = KeyEvent.KEYCODE_RIGHT_BRACKET;      // ']'
            }
            else {
                keys[10].keyCode = KeyEvent.KEYCODE_LEFT_BRACKET;       // '{'
                keys[10].shift = true;
                keys[11].keyCode = KeyEvent.KEYCODE_RIGHT_BRACKET;      // '}'
                keys[11].shift = true;
                keys[12].keyCode = KeyEvent.KEYCODE_POUND;              // '#'
                keys[13].keyCode = KeyEvent.KEYCODE_5;                  // '%'
                keys[13].shift = true;
                keys[14].keyCode = KeyEvent.KEYCODE_6;                  // '^'
                keys[14].shift = true;
                keys[15].keyCode = KeyEvent.KEYCODE_STAR;               // '*'
                keys[16].keyCode = KeyEvent.KEYCODE_PLUS;               // '+'
                keys[17].keyCode = KeyEvent.KEYCODE_EQUALS;             // '='
                keys[18].keyCode = KeyEvent.KEYCODE_MINUS;              // '_'
                keys[18].shift = true;
                keys[19].keyCode = KeyEvent.KEYCODE_BACKSLASH;          // '\\'
                keys[20].keyCode = KeyEvent.KEYCODE_BACKSLASH;          // '|'
                keys[20].shift = true;
                keys[21].keyCode = KeyEvent.KEYCODE_GRAVE;              // '~'
                keys[21].shift = true;
                keys[22].keyCode = KeyEvent.KEYCODE_COMMA;              // '<'
                keys[22].shift = true;
                keys[23].keyCode = KeyEvent.KEYCODE_PERIOD;             // '>'
                keys[23].shift = true;
                keys[24].keyCode = KeyEvent.KEYCODE_4;                  // '$'
                keys[24].shift = true;
                keys[25].keyCode = KeyEvent.KEYCODE_YEN;                // '¥'
            }
        }
    }

    @Override
    public void doFrame(int frameTimeMillis) {
        FlintUI ui = topView;
        if (ui != null && keys[27].isPress) {
            int time = frameTimeMillis - startTime;
            if (time > delDelay) {
                startTime = frameTimeMillis;
                delDelay = DEL_DELAY_2;
                deleted = true;
                NativeEvent.postKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL);
                NativeEvent.postKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL);
            }
            ui.postFrameCallback(this);
        }
    }

    @Override
    protected void onDraw(Graphics g) {
        int bg = background;
        if ((bg >>> 24) > 0)
            g.fillRect(bg, x, y, actualWidth, actualHeight);

        Font f = font;
        int layout = this.layout;
        int i, kh = unitH - (KEY_MARGIN << 1);
        KeyBox[] keys = this.keys;
        char[] keyChars = switch (layout) {
            case 1 -> keyNumbersAndSymbols1;
            case 2 -> keyNumbersAndSymbols2;
            default -> caps > 0 ? keyUpperCase : keyLowerCase;
        };
        int len = keyChars.length;
        for (i = 0; i < len; i++) {
            KeyBox k = keys[i];
            char c = keyChars[i];
            int txtX = k.x + (k.w - f.measureWidth(c)) / 2;
            bg = k.isPress ? KEY_PRESS_BACKGROUND : KEY_BACKGROUND;
            g.fillRoundRect(bg, k.x, k.y, k.w, kh, KEY_CORNER_RADIUS);
            g.drawChar(c, f, KEY_TEXT_COLOR, txtX, k.y + txtYOff);
        }
        len = keys.length;
        for (; i < len; i++) {
            KeyBox k = keys[i];
            bg = k.isPress ? KEY_PRESS_BACKGROUND : KEY_BACKGROUND;
            g.fillRoundRect(bg, k.x, k.y, k.w, kh, KEY_CORNER_RADIUS);
        }

        if (layout == 0)
            g.drawString("123", f, KEY_TEXT_COLOR, keys[28].x + (keys[28].w - txt123W) / 2, keys[28].y + txtYOff);
        else
            g.drawString("ABC", f, KEY_TEXT_COLOR, keys[28].x + (keys[28].w - txtABCW) / 2, keys[28].y + txtYOff);
        g.drawChar('.', f, KEY_TEXT_COLOR, keys[29].x + (keys[29].w - f.measureWidth('.')) / 2, keys[29].y + txtYOff);

        f = keyboardSymbolFont;
        int symbolYOff = (unitH - f.measureHeight("")) / 2;
        if (layout == 0) {
            if (caps > 0)
                g.drawChar('⬆', f, KEY_TEXT_COLOR, keys[26].x + (keys[26].w - f.measureWidth('⬆')) / 2, keys[26].y + symbolYOff);
            else
                g.drawChar('⇧', f, KEY_TEXT_COLOR, keys[26].x + (keys[26].w - f.measureWidth('⇧')) / 2, keys[26].y + symbolYOff);
        }
        else
            g.drawString("#+=", font, KEY_TEXT_COLOR, keys[26].x + (keys[26].w - txtSymW) / 2, keys[26].y + txtYOff);
        g.drawChar('⌫', f, KEY_TEXT_COLOR, keys[27].x + (keys[27].w - f.measureWidth('⌫')) / 2, keys[27].y + symbolYOff);
        g.drawChar('↵', f, KEY_TEXT_COLOR, keys[31].x + (keys[31].w - f.measureWidth('↵')) / 2, keys[31].y + symbolYOff);
    }

    /* Keys are tracked by onTouchEvent itself; finger travel across the
     * keyboard must not cancel the press. */
    @Override
    protected boolean manipulationMode() {
        return true;
    }

    @Override
    protected void onTouchEvent(MotionEvent event) {
        switch (event.action) {
            case MotionEvent.ACTION_DOWN: {
                KeyBox k = null;
                int row = (event.y - this.y) / unitH;
                switch (row) {
                    case 0: {
                        int unitW = actualWidth / 10;
                        int col = (event.x - this.x) / unitW;
                        k = keys[col];
                        break;
                    }
                    case 1: {
                        int unitW = actualWidth / 10;
                        int offset = this.x + (actualWidth - 9 * unitW) / 2;
                        int col = (event.x >= offset) ? (event.x - offset) / unitW : -1;
                        if (0 <= col && col <= 8) k = keys[col + 10];
                        break;
                    }
                    case 2: {
                        int unitW = actualWidth / 10;
                        int offset = this.x + (actualWidth - 7 * unitW) / 2;
                        if (event.x < offset)
                            k = keys[26];
                        else {
                            int col = (event.x - offset) / unitW;
                            if (col <= 6) k = keys[col + 19];
                            else k = keys[27];
                        }
                        break;
                    }
                    case 3: {
                        int x = event.x;
                        for (int i = 28; i < keys.length; i++) {
                            if (x < (keys[i].x + keys[i].w)) {
                                k = keys[i];
                                break;
                            }
                        }
                        break;
                    }
                    default:
                        break;
                }
                if (k != null) {
                    keyPressed = k;
                    if (!k.isPress) {
                        k.isPress = true;
                        if (k.keyCode == KeyEvent.KEYCODE_DEL) {
                            delDelay = DEL_DELAY_1;
                            deleted = false;
                            startTime = topView.postFrameCallback(this);
                        }
                        invalidate(k.x, k.y, k.w, unitH - (KEY_MARGIN << 1), false);
                    }
                }
                return;
            }
            case MotionEvent.ACTION_UP: {
                KeyBox k = keyPressed;
                if (k != null) {
                    keyPressed = null;
                    k.isPress = false;
                    int keyCode = k.keyCode;
                    if (keyCode == KeyEvent.KEYCODE_CAPS_LOCK) {
                        if (layout == 0)
                            caps = caps == 0 ? 1 : 0;
                        else {
                            layout = layout == 1 ? 2 : 1;
                            updateKeyCode();
                        }
                        invalidateVisual();
                    }
                    else if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
                        layout = layout == 0 ? 1 : 0;
                        caps = 0;
                        updateKeyCode();
                        invalidateVisual();
                    }
                    else {
                        if (keyCode > 0 && (keyCode != KeyEvent.KEYCODE_DEL || !deleted)) {
                            boolean needShift = k.shift || (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z && ((caps > 0) != FlintOS.isKeyLocked(KeyEvent.KEYCODE_CAPS_LOCK)));
                            if (needShift) {
                                NativeEvent.postKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT);
                                NativeEvent.postKeyEvent(KeyEvent.ACTION_DOWN, keyCode);
                                NativeEvent.postKeyEvent(KeyEvent.ACTION_UP, keyCode);
                                NativeEvent.postKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT);
                            }
                            else {
                                NativeEvent.postKeyEvent(KeyEvent.ACTION_DOWN, keyCode);
                                NativeEvent.postKeyEvent(KeyEvent.ACTION_UP, keyCode);
                            }
                        }
                        if (keyCode != KeyEvent.KEYCODE_SPACE && keyCode != KeyEvent.KEYCODE_ENTER && caps == 1) {
                            caps = 0;
                            invalidateVisual();
                        }
                        else
                            invalidate(k.x, k.y, k.w, unitH - (KEY_MARGIN << 1), false);
                    }
                }
                return;
            }
            case MotionEvent.ACTION_CANCEL: {
                /* Lost the gesture (app backgrounded, keyboard hidden, a new
                 * touch started): release the key without typing it. */
                KeyBox k = keyPressed;
                if (k != null) {
                    keyPressed = null;
                    k.isPress = false;
                    invalidate(k.x, k.y, k.w, unitH - (KEY_MARGIN << 1), false);
                }
                return;
            }
        }
    }

    @Override
    protected void updateLocation(int x, int y) {
        this.x = x;
        this.y = y;
        int w = actualWidth;
        int unitW = w / 10;
        int kw = unitW - (KEY_MARGIN << 1);
        y += KEY_MARGIN;

        for (int i = 0; i < 10; i++) {
            KeyBox k = keys[i];
            k.x = x + i * w / 10 + KEY_MARGIN;
            k.y = y;
        }

        int xoff = x + (w - 9 * unitW) / 2;
        y += unitH;
        for (int i = 0; i < 9; i++) {
            KeyBox k = keys[i + 10];
            k.x = xoff + i * unitW + KEY_MARGIN;
            k.y = y;
        }

        xoff = x + (w - 7 * unitW) / 2;
        y += unitH;
        for (int i = 0; i < 7; i++) {
            KeyBox k = keys[i + 19];
            k.x = xoff + i * unitW + KEY_MARGIN;
            k.y = y;
        }

        keys[26].x = x + KEY_MARGIN;
        keys[26].y = y;

        kw = (w - 7 * unitW) / 2 - (KEY_MARGIN << 1);
        keys[27].x = x + w - kw - KEY_MARGIN;
        keys[27].y = y;

        y += unitH;
        xoff = x + KEY_MARGIN;
        keys[28].x = xoff;
        keys[28].y = y;

        xoff += kw + (KEY_MARGIN << 1);
        keys[29].x = xoff;
        keys[29].y = y;

        xoff += unitW;
        keys[30].x = xoff;
        keys[30].y = y;

        keys[31].x = xoff + keys[30].w + (KEY_MARGIN << 1);
        keys[31].y = y;
    }

    @Override
    protected void updateActualWidth(int availableW) {
        int w = Display.getPrimaryWidth();
        actualWidth = w;
        int unitW = w / 10;
        int kw = unitW - (KEY_MARGIN << 1);

        for (int i = 0; i < 26; i++)
            keys[i].w = kw;
        keys[29].w = kw;

        kw = (w - 7 * unitW) / 2 - (KEY_MARGIN << 1);
        keys[26].w = kw;
        keys[27].w = kw;
        keys[28].w = kw;
        keys[30].w = (5 * unitW) - (KEY_MARGIN << 1);

        kw = (w - 5 * unitW) / 2 - (KEY_MARGIN << 1);
        keys[31].w = kw;
    }

    @Override
    protected void updateActualHeight(int availableH) {
        int unitH;
        if (Display.getPrimaryHeight() >= Display.getPrimaryWidth())
            unitH = actualWidth / 10 * 13 / 10;
        else
            unitH = actualWidth / 10 * 10 / 13;
        actualHeight = unitH * 4;
        this.unitH = unitH;
        this.txtYOff = (unitH - font.measureHeight('A')) / 2;
    }
}
