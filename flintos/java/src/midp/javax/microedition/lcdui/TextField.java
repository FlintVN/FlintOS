package javax.microedition.lcdui;

public class TextField extends Item {
    public static final int ANY = 0;
    public static final int EMAILADDR = 1;
    public static final int NUMERIC = 2;
    public static final int PHONENUMBER = 3;
    public static final int URL = 4;
    public static final int DECIMAL = 5;

    public static final int PASSWORD = 0x10000;
    public static final int UNEDITABLE = 0x20000;
    public static final int SENSITIVE = 0x40000;
    public static final int NON_PREDICTIVE = 0x80000;
    public static final int INITIAL_CAPS_WORD = 0x100000;
    public static final int INITIAL_CAPS_SENTENCE = 0x200000;

    public static final int CONSTRAINT_MASK = 0xFFFF;

    private String text;
    private int maxSize;
    private int constraints;
    private int caret;
    private String initialInputMode;

    public TextField(String label, String text, int maxSize, int constraints) {
        super(label);
        if (maxSize <= 0)
            throw new IllegalArgumentException();
        checkConstraintsValue(constraints);
        if (text == null)
            text = "";
        if (text.length() > maxSize || !isValid(text, constraints))
            throw new IllegalArgumentException();
        this.text = text;
        this.maxSize = maxSize;
        this.constraints = constraints;
        this.caret = text.length();
    }

    public String getString() {
        return text;
    }

    public void setString(String s) {
        if (s == null)
            s = "";
        if (s.length() > maxSize || !isValid(s, constraints))
            throw new IllegalArgumentException();
        text = s;
        caret = s.length();
    }

    public int getChars(char[] data) {
        int len = text.length();
        if (data.length < len)
            throw new ArrayIndexOutOfBoundsException();
        text.getChars(0, len, data, 0);
        return len;
    }

    public void setChars(char[] data, int offset, int length) {
        if (data == null) {
            setString("");
            return;
        }
        if (offset < 0 || length < 0 || offset > data.length || length > data.length - offset)
            throw new ArrayIndexOutOfBoundsException();
        setString(new String(data, offset, length));
    }

    public void insert(String src, int position) {
        if (src == null)
            throw new NullPointerException();
        int len = text.length();
        if (position < 0)
            position = 0;
        else if (position > len)
            position = len;
        if (len + src.length() > maxSize)
            throw new IllegalArgumentException();
        String s = text.substring(0, position) + src + text.substring(position);
        if (!isValid(s, constraints))
            throw new IllegalArgumentException();
        text = s;
        if (caret >= position)
            caret += src.length();
    }

    public void insert(char[] data, int offset, int length, int position) {
        if (data == null)
            throw new NullPointerException();
        if (offset < 0 || length < 0 || offset > data.length || length > data.length - offset)
            throw new ArrayIndexOutOfBoundsException();
        insert(new String(data, offset, length), position);
    }

    public void delete(int offset, int length) {
        int len = text.length();
        if (offset < 0 || length < 0 || offset > len || length > len - offset)
            throw new StringIndexOutOfBoundsException();
        if (length == 0)
            return;
        String s = text.substring(0, offset) + text.substring(offset + length);
        if (!isValid(s, constraints))
            throw new IllegalArgumentException();
        text = s;
        if (caret > offset + length)
            caret -= length;
        else if (caret > offset)
            caret = offset;
    }

    public int getMaxSize() {
        return maxSize;
    }

    public int setMaxSize(int maxSize) {
        if (maxSize <= 0)
            throw new IllegalArgumentException();
        if (text.length() > maxSize) {
            String s = text.substring(0, maxSize);
            if (!isValid(s, constraints))
                throw new IllegalArgumentException();
            text = s;
            if (caret > maxSize)
                caret = maxSize;
        }
        this.maxSize = maxSize;
        return maxSize;
    }

    public int size() {
        return text.length();
    }

    public int getCaretPosition() {
        return caret;
    }

    public void setConstraints(int constraints) {
        checkConstraintsValue(constraints);
        this.constraints = constraints;
        if (!isValid(text, constraints)) {
            text = "";
            caret = 0;
        }
    }

    public int getConstraints() {
        return constraints;
    }

    public void setInitialInputMode(String characterSubset) {
        initialInputMode = characterSubset;
    }

    String getInitialInputMode() {
        return initialInputMode;
    }

    static void checkConstraintsValue(int constraints) {
        int mode = constraints & CONSTRAINT_MASK;
        if (mode < ANY || mode > DECIMAL)
            throw new IllegalArgumentException();
    }

    static boolean isValid(String s, int constraints) {
        int len = s.length();
        switch (constraints & CONSTRAINT_MASK) {
            case NUMERIC: {
                for (int i = 0; i < len; i++) {
                    char c = s.charAt(i);
                    if (c == '-' && i == 0)
                        continue;
                    if (c < '0' || c > '9')
                        return false;
                }
                return true;
            }
            case DECIMAL: {
                boolean dot = false;
                for (int i = 0; i < len; i++) {
                    char c = s.charAt(i);
                    if (c == '-' && i == 0)
                        continue;
                    if (c == '.') {
                        if (dot)
                            return false;
                        dot = true;
                        continue;
                    }
                    if (c < '0' || c > '9')
                        return false;
                }
                return true;
            }
            case PHONENUMBER: {
                for (int i = 0; i < len; i++) {
                    char c = s.charAt(i);
                    if ((c < '0' || c > '9') && "+*#pw -().".indexOf(c) < 0)
                        return false;
                }
                return true;
            }
            default:
                return true;
        }
    }
}
