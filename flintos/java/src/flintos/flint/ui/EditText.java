package flint.ui;

import flint.system.FlintOS;
import flint.drawing.Size;
import flint.drawing.Font;
import flint.drawing.ClipMode;
import flint.drawing.Graphics;

public class EditText extends PanelView implements FrameCallback {
    private static final int CURSOR_DELAY = 400;
    private static final String SHIFT_DIGITS = ")!@#$%^&*(";

    private String text;
    private Font font;
    private int textColor;
    private int focusedColor;
    private int textWidth;
    private int lineHeight;
    private int maxLength;

    private int cursorX;
    private int cursorPos;
    private int cursorStatus;
    private int cursorStartTime;
    private int scrollX;
    private boolean shiftLeft, shiftRight;

    private int paddingLeft;
    private int paddingTop;
    private int paddingRight;
    private int paddingBottom;

    private OnChangeListener onTextChangeListener;

    public EditText() {
        background = Theme.getProperty("surfaceColor");
        borderColor = Theme.getProperty("borderColor");
        focusedColor = Theme.getProperty("focusedColor");

        maxLength = 255;
        font = Theme.getProperty("defaultFont");
        textColor = Theme.getProperty("textColor");
        lineHeight = font.measureHeight("");

        width = 120;
        height = 26;

        int defaultRadius = Theme.getProperty("cornerRadius");
        topLeftRadius = defaultRadius;
        topRightRadius = defaultRadius;
        bottomLeftRadius = defaultRadius;
        bottomRightRadius = defaultRadius;

        paddingLeft = 2;
        paddingTop = 2;
        paddingRight = 2;
        paddingBottom = 2;
    }

    @Override
    public void doFrame(int frameTimeMillis) {
        FlintUI ui = topView;
        if (ui != null && isFocused()) {
            if ((frameTimeMillis - cursorStartTime) >= CURSOR_DELAY) {
                cursorStatus = (cursorStatus != 1) ? 1 : 2;
                cursorStartTime = frameTimeMillis;
                invalidateVisual();
            }
            FlintUI.postFrameCallback(this);
        }
        else
            cursorStatus = 0;
    }

    @Override
    protected void onDraw(Graphics g) {
        super.onDraw(g);

        boolean focused = isFocused();

        if (focused && (borderColor >>> 24) > 0)
            g.drawRoundRect(focusedColor, x, y, actualWidth - 1, actualHeight - 1, topLeftRadius, topRightRadius, bottomRightRadius, bottomLeftRadius);

        if (text == null && !focused) return;

        int gClipX = g.getClipX();
        int gClipY = g.getClipY();
        int gClipW = g.getClipWidth();
        int gClipH = g.getClipHeight();

        int thk = getBorderThickness();
        int x1 = thk + paddingLeft;
        int x2 = actualWidth - thk - paddingRight;

        int clipX1 = paddingLeft > 0 ? x1 : thk;
        int clipX2 = paddingRight > 0 ? x2 : (actualWidth - thk);
        g.setClip(this.x + clipX1, this.y + thk, clipX2 - clipX1, actualHeight - (thk << 1), ClipMode.INTERSECT);

        int spaceW = x2 - x1;
        updateScroll(cursorX, spaceW);

        int x = x1 - scrollX + this.x;
        int y = (actualHeight - lineHeight) / 2 + paddingTop - paddingBottom + this.y;
        if (text != null)
            g.drawString(text, font, textColor, x, y);

        if (focused && cursorStatus == 1) {
            int cx = x + cursorX;
            g.drawLine(textColor, cx, y - 2, cx, y + lineHeight + 2);
        }

        g.setClip(gClipX, gClipY, gClipW, gClipH, ClipMode.REPLACE);
    }

    private void updateScroll(int cursorX, int spaceW) {
        int maxScroll = textWidth + 2 - spaceW;
        if (maxScroll < 0) maxScroll = 0;
        if (!isFocused()) {
            scrollX = maxScroll;
            return;
        }
        if (cursorX - scrollX >= spaceW) scrollX = cursorX - spaceW + 1;
        if (cursorX < scrollX) scrollX = cursorX;
        if (scrollX > maxScroll) scrollX = maxScroll;
        if (scrollX < 0) scrollX = 0;
    }

    @Override
    protected boolean isFocusable() {
        return true;
    }

    @Override
    protected void onFocusChanged(boolean focused) {
        shiftLeft = shiftRight = false;
        FlintUI ui = topView;
        if (ui != null) {
            if (focused) {
                ui.showKeyboard();
                cursorStartTime = cursorStatus == 0 ? FlintUI.postFrameCallback(this) : (int)System.currentTimeMillis();
                cursorStatus = 1;
            }
            else
                ui.hideKeyboard();
        }
        invalidateVisual();
    }

    @Override
    protected void onKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (keyCode) {
            case KeyEvent.KEYCODE_SHIFT_LEFT:
                shiftLeft = down;
                event.consumed();
                return;
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
                shiftRight = down;
                event.consumed();
                return;
        }
        if (!down) return;

        if (cursorStatus > 0) {
            if (cursorStatus != 1) {
                cursorStatus = 1;
                invalidateVisual();
            }
            cursorStartTime = (int)System.currentTimeMillis() + CURSOR_DELAY / 2;
        }

        int len = text != null ? text.length() : 0;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DEL:
                if (cursorPos > 0) {
                    cursorPos--;
                    editText(text.substring(0, cursorPos) + text.substring(cursorPos + 1));
                }
                event.consumed();
                return;
            case KeyEvent.KEYCODE_FORWARD_DEL:
                if (cursorPos < len)
                    editText(text.substring(0, cursorPos) + text.substring(cursorPos + 1));
                event.consumed();
                return;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (cursorPos > 0)
                    setCursor(cursorPos - 1);
                event.consumed();
                return;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (cursorPos < len)
                    setCursor(cursorPos + 1);
                event.consumed();
                return;
            case KeyEvent.KEYCODE_MOVE_HOME:
                setCursor(0);
                event.consumed();
                return;
            case KeyEvent.KEYCODE_MOVE_END:
                setCursor(len);
                event.consumed();
                return;
        }

        char c = toChar(keyCode, shiftLeft || shiftRight, FlintOS.isKeyLocked(KeyEvent.KEYCODE_CAPS_LOCK));
        if (c != 0) {
            if (len < maxLength) {
                String s = text != null ? text : "";
                cursorPos++;
                editText(s.substring(0, cursorPos - 1) + c + s.substring(cursorPos - 1));
            }
            event.consumed();
        }
    }

    private int getCursorOffset() {
        if (text == null || cursorPos == 0) return 0;
        if (cursorPos >= text.length()) return textWidth + 1;
        return font.measureWidth(text, 0, cursorPos) + 1;
    }

    private void setCursor(int pos) {
        if (cursorPos != pos) {
            cursorPos = pos;
            cursorX = getCursorOffset();
            invalidateVisual();
        }
    }

    private void editText(String newText) {
        this.text = newText;
        textWidth = (newText != null) ? font.measureWidth(newText) : 0;
        cursorX = getCursorOffset();
        if (width == View.WRAP_CONTENT || height == View.WRAP_CONTENT)
            invalidateLayout();
        else
            invalidateVisual();
        OnChangeListener listener = onTextChangeListener;
        if (listener != null)
            listener.onChange(this);
    }

    private static char toChar(int keyCode, boolean shift, boolean capsLock) {
        if (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z)
            return (char)(((shift != capsLock) ? 'A' : 'a') + (keyCode - KeyEvent.KEYCODE_A));
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            int d = keyCode - KeyEvent.KEYCODE_0;
            return shift ? SHIFT_DIGITS.charAt(d) : (char)('0' + d);
        }
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9)
            return (char)('0' + (keyCode - KeyEvent.KEYCODE_NUMPAD_0));
        return switch (keyCode) {
            case KeyEvent.KEYCODE_SPACE -> ' ';
            case KeyEvent.KEYCODE_COMMA -> shift ? '<' : ',';
            case KeyEvent.KEYCODE_PERIOD -> shift ? '>' : '.';
            case KeyEvent.KEYCODE_GRAVE -> shift ? '~' : '`';
            case KeyEvent.KEYCODE_MINUS -> shift ? '_' : '-';
            case KeyEvent.KEYCODE_EQUALS -> shift ? '+' : '=';
            case KeyEvent.KEYCODE_LEFT_BRACKET -> shift ? '{' : '[';
            case KeyEvent.KEYCODE_RIGHT_BRACKET -> shift ? '}' : ']';
            case KeyEvent.KEYCODE_BACKSLASH -> shift ? '|' : '\\';
            case KeyEvent.KEYCODE_SEMICOLON -> shift ? ':' : ';';
            case KeyEvent.KEYCODE_APOSTROPHE -> shift ? '"' : '\'';
            case KeyEvent.KEYCODE_SLASH -> shift ? '?' : '/';
            case KeyEvent.KEYCODE_AT -> '@';
            case KeyEvent.KEYCODE_PLUS -> '+';
            case KeyEvent.KEYCODE_STAR -> '*';
            case KeyEvent.KEYCODE_POUND -> '#';
            case KeyEvent.KEYCODE_NUMPAD_DIVIDE -> '/';
            case KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> '*';
            case KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> '-';
            case KeyEvent.KEYCODE_NUMPAD_ADD -> '+';
            case KeyEvent.KEYCODE_NUMPAD_DOT -> '.';
            case KeyEvent.KEYCODE_NUMPAD_COMMA -> ',';
            case KeyEvent.KEYCODE_NUMPAD_EQUALS -> '=';
            case KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN -> '(';
            case KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN -> ')';
            case KeyEvent.KEYCODE_YEN -> '¥';
            default -> (char)0;
        };
    }

    @Override
    protected void updateActualWidth(int availableW) {
        if (width == View.WRAP_CONTENT || (width == View.MATCH_PARENT && availableW < 0)) {
            int contentW = paddingLeft + paddingRight + (getBorderThickness() << 1);
            contentW += textWidth + 2;
            if (contentW < 0) contentW = 0;
            actualWidth = width >= 0 ? width : ((width == View.WRAP_CONTENT || availableW < 0) ? contentW : availableW);
        }
        else
            actualWidth = width >= 0 ? width : availableW;
    }

    @Override
    protected void updateActualHeight(int availableH) {
        if (height == View.WRAP_CONTENT || (height == View.MATCH_PARENT && availableH < 0)) {
            int contentH = paddingTop + paddingBottom + (getBorderThickness() << 1);
            contentH += lineHeight;
            if (contentH < 0) contentH = 0;
            actualHeight = height >= 0 ? height : ((height == View.WRAP_CONTENT || availableH < 0) ? contentH : availableH);
        }
        else
            actualHeight = height >= 0 ? height : availableH;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        if (text != null && text.length() > maxLength)
            text = text.substring(0, maxLength);
        cursorPos = (text != null) ? text.length() : 0;
        editText(text);
    }

    public int getMaxLength() {
        return maxLength;
    }

    public void setMaxLength(int length) {
        if (length < 0)
            throw new IllegalArgumentException("length cannot be negative");
        if (maxLength != length) {
            maxLength = length;
            if (text != null && text.length() > length)
                setText(text);
        }
    }

    public Font getFont() {
        return font;
    }

    public void setFont(Font font) {
        if (font == null)
            throw new NullPointerException("font cannot be null");
        this.font = font;
        lineHeight = font.measureHeight("");
        textWidth = (text != null) ? font.measureWidth(text) : 0;
        cursorX = getCursorOffset();
        if (width == View.WRAP_CONTENT || height == View.WRAP_CONTENT)
            invalidateLayout();
        else
            invalidateVisual();
    }

    public int getTextColor() {
        return textColor;
    }

    public void setTextColor(int color) {
        if (textColor != color) {
            textColor = color;
            invalidateVisual();
        }
    }

    public int getFocusedColor() {
        return focusedColor;
    }

    public void setFocusedColor(int color) {
        if (focusedColor != color) {
            focusedColor = color;
            if (isFocused())
                invalidateVisual();
        }
    }

    public Padding getPadding() {
        return new Padding(paddingLeft, paddingTop, paddingRight, paddingBottom);
    }

    public void setPadding(int padding) {
        setPadding(padding, padding, padding, padding);
    }

    public void setPadding(Padding padding) {
        setPadding(padding.left, padding.top, padding.right, padding.bottom);
    }

    public void setPadding(int left, int top, int right, int bottom) {
        paddingLeft = left;
        paddingTop = top;
        paddingRight = right;
        paddingBottom = bottom;
        invalidateLayout();
    }

    public void setOnTextChangeListener(OnChangeListener listener) {
        onTextChangeListener = listener;
    }
}
