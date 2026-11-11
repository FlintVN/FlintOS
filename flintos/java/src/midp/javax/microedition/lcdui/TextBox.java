package javax.microedition.lcdui;

public class TextBox extends Screen {
    private final TextField textField;

    public TextBox(String title, String text, int maxSize, int constraints) {
        super(title);
        textField = new TextField(null, text, maxSize, constraints);
    }

    public String getString() {
        return textField.getString();
    }

    public void setString(String text) {
        textField.setString(text);
    }

    public int getChars(char[] data) {
        return textField.getChars(data);
    }

    public void setChars(char[] data, int offset, int length) {
        textField.setChars(data, offset, length);
    }

    public void insert(String src, int position) {
        textField.insert(src, position);
    }

    public void insert(char[] data, int offset, int length, int position) {
        textField.insert(data, offset, length, position);
    }

    public void delete(int offset, int length) {
        textField.delete(offset, length);
    }

    public int getMaxSize() {
        return textField.getMaxSize();
    }

    public int setMaxSize(int maxSize) {
        return textField.setMaxSize(maxSize);
    }

    public int size() {
        return textField.size();
    }

    public int getCaretPosition() {
        return textField.getCaretPosition();
    }

    public void setConstraints(int constraints) {
        textField.setConstraints(constraints);
    }

    public int getConstraints() {
        return textField.getConstraints();
    }

    public void setInitialInputMode(String characterSubset) {
        textField.setInitialInputMode(characterSubset);
    }
}
