package flint.ui;

import flint.drawing.Size;
import flint.drawing.Font;
import flint.drawing.ClipMode;
import flint.drawing.Graphics;

public class EditText extends PanelView {
    private String text;
    private Font font;
    private int textColor;
    private int focusedColor;
    private int textWidth;
    private int lineHeight;
    private int maxLength;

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
    protected void onDraw(Graphics g) {
        super.onDraw(g);

        boolean focused = isFocused();

        if (focused && (borderColor >>> 24) > 0)
            g.drawRoundRect(focusedColor, x, y, actualWidth - 1, actualHeight - 1, topLeftRadius, topRightRadius, bottomRightRadius, bottomLeftRadius);

        if (text == null) return;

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
        int x = ((textWidth > spaceW) ? (spaceW - textWidth) : 0) + x1 + this.x;
        int y = (actualHeight - lineHeight) / 2 + paddingTop - paddingBottom + this.y;
        g.drawString(text, font, textColor, x, y);

        g.setClip(gClipX, gClipY, gClipW, gClipH, ClipMode.REPLACE);
    }

    @Override
    protected boolean isFocusable() {
        return true;
    }

    @Override
    protected void onFocusChanged(boolean focused) {
        invalidateVisual();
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
        this.text = text;
        if (text != null) {
            textWidth = font.measureWidth(text);
            lineHeight = font.measureHeight(text);
        }
        else
            textWidth = lineHeight = 0;
        if (width == View.WRAP_CONTENT || height == View.WRAP_CONTENT)
            invalidateLayout();
        else
            invalidateVisual();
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
