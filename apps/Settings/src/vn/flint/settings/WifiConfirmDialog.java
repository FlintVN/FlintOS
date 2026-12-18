package vn.flint.settings;

import flint.media.Display;
import flint.ui.Button;
import flint.ui.HorizontalAlignment;
import flint.ui.OnClickListener;
import flint.ui.Orientation;
import flint.ui.StackView;
import flint.ui.TextView;
import flint.ui.Theme;
import flint.ui.VerticalAlignment;
import flint.ui.View;

public class WifiConfirmDialog extends StackView {
    private static final int DESIGN_WIDTH = 440;

    public interface Listener {
        void onConfirm();
        void onCancel();
    }

    public WifiConfirmDialog(String title, String message, String confirmText, String cancelText,
                             int confirmBg, int confirmPressedBg, final Listener listener) {
        // Designed for 800x480; shrink to fit narrower screens.
        int dlgW = Math.min(DESIGN_WIDTH, Display.getPrimaryWidth() - 16);
        int btnW = 120 * dlgW / DESIGN_WIDTH;
        setWidth(dlgW);
        setHeight(View.WRAP_CONTENT);
        setOrientation(Orientation.VERTICAL);
        setCornerRadius(10);
        setBackground(0xFF1E1E1E);
        int borderCol = Theme.getProperty("borderColor");
        setBorderColor(borderCol);

        TextView titleView = new TextView();
        titleView.setText(title);
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setMargin(16, 14, 16, 6);
        titleView.setHorizontalAlignment(HorizontalAlignment.LEFT);
        addView(titleView);

        if (message != null && message.length() > 0) {
            String[] lines = splitLines(message);
            for (int i = 0; i < lines.length; i++) {
                TextView lineView = new TextView();
                lineView.setText(lines[i]);
                lineView.setTextColor(0xFFBBBBBB);
                lineView.setMargin(16, 2, 16, 2);
                lineView.setHorizontalAlignment(HorizontalAlignment.LEFT);
                addView(lineView);
            }
        }

        StackView btnRow = new StackView();
        btnRow.setOrientation(Orientation.HORIZONTAL);
        btnRow.setHeight(View.WRAP_CONTENT);
        btnRow.setMargin(12, 14, 12, 12);

        StackView leftWrap = new StackView();
        leftWrap.setOrientation(Orientation.NONE);
        leftWrap.setHeight(View.WRAP_CONTENT);
        if (cancelText != null) {
            Button cancelBtn = new Button();
            cancelBtn.setText(cancelText);
            cancelBtn.setWidth(btnW);
            cancelBtn.setHeight(34);
            cancelBtn.setBackground(0xFF2C2C2C);
            cancelBtn.setPressedBackground(0xFF3E3E3E);
            cancelBtn.setHorizontalAlignment(HorizontalAlignment.CENTER);
            cancelBtn.setVerticalAlignment(VerticalAlignment.CENTER);
            cancelBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) {
                        listener.onCancel();
                    }
                }
            });
            leftWrap.addView(cancelBtn);
        }
        btnRow.addView(leftWrap);

        StackView rightWrap = new StackView();
        rightWrap.setOrientation(Orientation.NONE);
        rightWrap.setHeight(View.WRAP_CONTENT);
        Button okBtn = new Button();
        okBtn.setText(confirmText);
        okBtn.setWidth(btnW);
        okBtn.setHeight(34);
        if (confirmBg != 0) {
            okBtn.setBackground(confirmBg);
        }
        if (confirmPressedBg != 0) {
            okBtn.setPressedBackground(confirmPressedBg);
        }
        okBtn.setHorizontalAlignment(HorizontalAlignment.CENTER);
        okBtn.setVerticalAlignment(VerticalAlignment.CENTER);
        okBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onConfirm();
                }
            }
        });
        rightWrap.addView(okBtn);
        btnRow.addView(rightWrap);

        addView(btnRow);
    }

    private static String[] splitLines(String s) {
        int count = 1;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') {
                count++;
            }
        }
        String[] result = new String[count];
        int idx = 0;
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') {
                result[idx++] = s.substring(start, i);
                start = i + 1;
            }
        }
        result[idx] = s.substring(start);
        return result;
    }
}
