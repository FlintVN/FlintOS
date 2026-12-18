package vn.flint.settings;

import flint.ui.FlintUI;
import flint.ui.HorizontalAlignment;
import flint.ui.ImageView;
import flint.ui.Orientation;
import flint.ui.ScrollView;
import flint.ui.SeekBar;
import flint.ui.StackView;
import flint.ui.TextView;
import flint.ui.VerticalAlignment;
import flint.ui.View;

public class MainUIDesign extends FlintUI {
    private static final int CARD_BG = 0xFF181818;
    private static final int ROW_PRESSED_BG = 0xFF2D2D2D;

    protected StackView rootStack;
    protected StackView pageHost;
    protected StackView mainPage;
    protected StackView menuView;

    protected ImageView backButton;
    protected TextView titleTextView;
    protected ClickableRow wifiRow;
    protected TextView wifiStatusText;
    protected SeekBar volumeBar;
    protected SeekBar brightnessBar;

    protected MainUIDesign() {
        rootStack = new StackView();
        rootStack.setOrientation(Orientation.NONE);
        rootStack.setWidth(View.MATCH_PARENT);
        rootStack.setHeight(View.MATCH_PARENT);

        pageHost = new StackView();
        pageHost.setOrientation(Orientation.NONE);
        pageHost.setWidth(View.MATCH_PARENT);
        pageHost.setHeight(View.MATCH_PARENT);

        mainPage = new StackView();
        mainPage.setOrientation(Orientation.VERTICAL);
        mainPage.setWidth(View.MATCH_PARENT);
        mainPage.setHeight(View.MATCH_PARENT);

        // Header bar
        StackView header = new StackView();
        header.setMargin(0, 0, 0, 2);
        header.setOrientation(Orientation.HORIZONTAL);
        header.setBackground(CARD_BG);
        header.setHeight(View.WRAP_CONTENT);

        backButton = new ImageView();
        backButton.setImage(loadImage("flint-app://res/icons/back.png"));
        backButton.setScaleType(ImageView.ScaleType.CENTER);
        backButton.setWidth(32);
        backButton.setHeight(40);
        header.addView(backButton);

        titleTextView = new TextView();
        titleTextView.setPadding(0, 15, 0, 0);
        titleTextView.setText("Setting");
        titleTextView.setHeight(40);
        header.addView(titleTextView);
        mainPage.addView(header);

        // Scrollable content
        ScrollView scroll = new ScrollView();
        scroll.setWidth(View.MATCH_PARENT);
        scroll.setHeight(View.MATCH_PARENT);

        StackView contentList = new StackView();
        contentList.setOrientation(Orientation.VERTICAL);
        contentList.setHeight(View.WRAP_CONTENT);

        ImageView logo = new ImageView();
        logo.setImage(loadImage("flint-app://res/icons/flintos.png"));
        logo.setHorizontalAlignment(HorizontalAlignment.CENTER);
        logo.setMargin(10);
        logo.setWidth(View.WRAP_CONTENT);
        logo.setHeight(View.WRAP_CONTENT);
        contentList.addView(logo);

        // Network card
        StackView netCard = new StackView();
        netCard.setMargin(5);
        netCard.setOrientation(Orientation.VERTICAL);
        netCard.setBackground(CARD_BG);
        netCard.setCornerRadius(10);
        netCard.setHeight(View.WRAP_CONTENT);

        wifiRow = new ClickableRow();
        wifiRow.setRowBackgrounds(0, ROW_PRESSED_BG);
        wifiRow.setCornerRadius(8);
        wifiRow.setMargin(4, 2, 4, 2);

        TextView wifiLabel = new TextView();
        wifiLabel.setHorizontalAlignment(HorizontalAlignment.LEFT);
        wifiLabel.setVerticalAlignment(VerticalAlignment.CENTER);
        wifiLabel.setMargin(6, 12, 6, 12);
        wifiLabel.setText("Wi-Fi");
        wifiRow.addView(wifiLabel);

        wifiStatusText = new TextView();
        wifiStatusText.setHorizontalAlignment(HorizontalAlignment.RIGHT);
        wifiStatusText.setVerticalAlignment(VerticalAlignment.CENTER);
        wifiStatusText.setMargin(6, 12, 6, 12);
        wifiStatusText.setText(">");
        wifiRow.addView(wifiStatusText);
        netCard.addView(wifiRow);

        netCard.addView(createStaticRow("Bluetooth"));
        contentList.addView(netCard);

        // Volume card
        StackView volumeCard = new StackView();
        volumeCard.setMargin(5);
        volumeCard.setOrientation(Orientation.VERTICAL);
        volumeCard.setBackground(CARD_BG);
        volumeCard.setCornerRadius(10);
        volumeCard.setHeight(View.WRAP_CONTENT);

        TextView volumeLabel = new TextView();
        volumeLabel.setHorizontalAlignment(HorizontalAlignment.LEFT);
        volumeLabel.setMargin(10);
        volumeLabel.setText("Volume");
        volumeCard.addView(volumeLabel);

        volumeBar = new SeekBar();
        volumeBar.setMargin(10, 0, 10, 10);
        volumeBar.setMax(95);
        volumeBar.setValue(50);
        volumeCard.addView(volumeBar);
        contentList.addView(volumeCard);

        // Display card
        StackView displayCard = new StackView();
        displayCard.setMargin(5);
        displayCard.setOrientation(Orientation.VERTICAL);
        displayCard.setBackground(CARD_BG);
        displayCard.setCornerRadius(10);
        displayCard.setHeight(View.WRAP_CONTENT);

        displayCard.addView(createStaticRow("Wallpaper"));

        TextView brightLabel = new TextView();
        brightLabel.setHorizontalAlignment(HorizontalAlignment.LEFT);
        brightLabel.setMargin(10);
        brightLabel.setText("Brightness");
        displayCard.addView(brightLabel);

        brightnessBar = new SeekBar();
        brightnessBar.setMargin(10, 0, 10, 10);
        brightnessBar.setMax(95);
        brightnessBar.setValue(50);
        displayCard.addView(brightnessBar);
        contentList.addView(displayCard);

        contentList.addView(createStandaloneCard("Apps", 5, 5, 5, 5));
        contentList.addView(createStandaloneCard("Developer Options", 5, 5, 5, 5));
        contentList.addView(createStandaloneCard("Info", 5, 5, 5, 10));

        scroll.setContent(contentList);
        mainPage.addView(scroll);

        pageHost.addView(mainPage);
        rootStack.addView(pageHost);

        // Overlay menu container
        menuView = new StackView();
        menuView.setOrientation(Orientation.NONE);
        menuView.setWidth(View.MATCH_PARENT);
        menuView.setHeight(View.MATCH_PARENT);
        menuView.setBackground(0x80000000);
        menuView.setVisible(false);
        rootStack.addView(menuView);

        setContent(rootStack);
    }

    private static StackView createStaticRow(String label) {
        StackView row = new StackView();
        row.setMargin(10, 14, 10, 14);
        row.setOrientation(Orientation.NONE);
        row.setHeight(View.WRAP_CONTENT);

        TextView left = new TextView();
        left.setHorizontalAlignment(HorizontalAlignment.LEFT);
        left.setVerticalAlignment(VerticalAlignment.CENTER);
        left.setText(label);
        row.addView(left);

        TextView right = new TextView();
        right.setHorizontalAlignment(HorizontalAlignment.RIGHT);
        right.setVerticalAlignment(VerticalAlignment.CENTER);
        right.setText(">");
        row.addView(right);

        return row;
    }

    private static StackView createStandaloneCard(String label, int mL, int mT, int mR, int mB) {
        StackView card = new StackView();
        card.setMargin(mL, mT, mR, mB);
        card.setOrientation(Orientation.NONE);
        card.setBackground(CARD_BG);
        card.setCornerRadius(10);
        card.setHeight(View.WRAP_CONTENT);

        TextView left = new TextView();
        left.setHorizontalAlignment(HorizontalAlignment.LEFT);
        left.setMargin(10, 14, 10, 14);
        left.setVerticalAlignment(VerticalAlignment.CENTER);
        left.setText(label);
        card.addView(left);

        TextView right = new TextView();
        right.setHorizontalAlignment(HorizontalAlignment.RIGHT);
        right.setMargin(10, 14, 10, 14);
        right.setVerticalAlignment(VerticalAlignment.CENTER);
        right.setText(">");
        card.addView(right);

        return card;
    }
}
