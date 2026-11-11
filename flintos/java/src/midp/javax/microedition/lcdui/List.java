package javax.microedition.lcdui;

public class List extends Screen implements Choice {
    public static final Command SELECT_COMMAND = new Command("", Command.SCREEN, 0);

    private final int listType;
    private String[] strings;
    private Image[] images;
    private Font[] fonts;
    private boolean[] selected;
    private int numElements;
    private int fitPolicy = TEXT_WRAP_DEFAULT;
    private Command selectCommand = SELECT_COMMAND;

    public List(String title, int listType) {
        this(title, listType, new String[0], null);
    }

    public List(String title, int listType, String[] stringElements, Image[] imageElements) {
        super(title);
        if (listType != IMPLICIT && listType != EXCLUSIVE && listType != MULTIPLE)
            throw new IllegalArgumentException();
        if (stringElements == null)
            throw new NullPointerException();
        if (imageElements != null && imageElements.length != stringElements.length)
            throw new IllegalArgumentException();
        for (int i = 0; i < stringElements.length; i++) {
            if (stringElements[i] == null)
                throw new NullPointerException();
        }

        this.listType = listType;
        int cap = stringElements.length < 4 ? 4 : stringElements.length;
        strings = new String[cap];
        images = new Image[cap];
        fonts = new Font[cap];
        selected = new boolean[cap];

        numElements = stringElements.length;
        System.arraycopy(stringElements, 0, strings, 0, numElements);
        if (imageElements != null)
            System.arraycopy(imageElements, 0, images, 0, numElements);
        if (numElements > 0 && listType != MULTIPLE)
            selected[0] = true;
    }

    public int size() {
        return numElements;
    }

    public String getString(int elementNum) {
        checkIndex(elementNum);
        return strings[elementNum];
    }

    public Image getImage(int elementNum) {
        checkIndex(elementNum);
        return images[elementNum];
    }

    public int append(String stringPart, Image imagePart) {
        synchronized (Display.LCDUILock) {
            int index = numElements;
            insertImpl(index, stringPart, imagePart);
            return index;
        }
    }

    public void insert(int elementNum, String stringPart, Image imagePart) {
        synchronized (Display.LCDUILock) {
            if (elementNum < 0 || elementNum > numElements)
                throw new IndexOutOfBoundsException();
            insertImpl(elementNum, stringPart, imagePart);
        }
    }

    public void delete(int elementNum) {
        synchronized (Display.LCDUILock) {
            checkIndex(elementNum);
            boolean wasSelected = selected[elementNum];
            int tail = numElements - elementNum - 1;
            if (tail > 0) {
                System.arraycopy(strings, elementNum + 1, strings, elementNum, tail);
                System.arraycopy(images, elementNum + 1, images, elementNum, tail);
                System.arraycopy(fonts, elementNum + 1, fonts, elementNum, tail);
                System.arraycopy(selected, elementNum + 1, selected, elementNum, tail);
            }
            numElements--;
            strings[numElements] = null;
            images[numElements] = null;
            fonts[numElements] = null;
            selected[numElements] = false;

            /* IMPLICIT/EXCLUSIVE lists always keep exactly one element selected */
            if (wasSelected && listType != MULTIPLE && numElements > 0)
                selected[elementNum < numElements ? elementNum : numElements - 1] = true;
        }
    }

    public void deleteAll() {
        synchronized (Display.LCDUILock) {
            for (int i = 0; i < numElements; i++) {
                strings[i] = null;
                images[i] = null;
                fonts[i] = null;
                selected[i] = false;
            }
            numElements = 0;
        }
    }

    public void set(int elementNum, String stringPart, Image imagePart) {
        if (stringPart == null)
            throw new NullPointerException();
        synchronized (Display.LCDUILock) {
            checkIndex(elementNum);
            strings[elementNum] = stringPart;
            images[elementNum] = imagePart;
        }
    }

    public boolean isSelected(int elementNum) {
        checkIndex(elementNum);
        return selected[elementNum];
    }

    public int getSelectedIndex() {
        if (listType == MULTIPLE)
            return -1;
        for (int i = 0; i < numElements; i++) {
            if (selected[i])
                return i;
        }
        return -1;
    }

    public int getSelectedFlags(boolean[] selectedArray_return) {
        if (selectedArray_return == null)
            throw new NullPointerException();
        if (selectedArray_return.length < numElements)
            throw new IllegalArgumentException();
        int count = 0;
        for (int i = 0; i < numElements; i++) {
            selectedArray_return[i] = selected[i];
            if (selected[i])
                count++;
        }
        for (int i = numElements; i < selectedArray_return.length; i++)
            selectedArray_return[i] = false;
        return count;
    }

    public void setSelectedIndex(int elementNum, boolean selected) {
        synchronized (Display.LCDUILock) {
            checkIndex(elementNum);
            if (listType == MULTIPLE) {
                this.selected[elementNum] = selected;
            }
            else if (selected) {
                /* Deselecting is ignored for IMPLICIT/EXCLUSIVE lists */
                for (int i = 0; i < numElements; i++)
                    this.selected[i] = (i == elementNum);
            }
        }
    }

    public void setSelectedFlags(boolean[] selectedArray) {
        if (selectedArray == null)
            throw new NullPointerException();
        if (selectedArray.length < numElements)
            throw new IllegalArgumentException();
        synchronized (Display.LCDUILock) {
            if (numElements == 0)
                return;
            if (listType == MULTIPLE) {
                System.arraycopy(selectedArray, 0, selected, 0, numElements);
            }
            else {
                /* Select the first true element, or element 0 if none is true */
                int sel = 0;
                for (int i = 0; i < numElements; i++) {
                    if (selectedArray[i]) {
                        sel = i;
                        break;
                    }
                }
                for (int i = 0; i < numElements; i++)
                    selected[i] = (i == sel);
            }
        }
    }

    public void setFitPolicy(int fitPolicy) {
        if (fitPolicy < TEXT_WRAP_DEFAULT || fitPolicy > TEXT_WRAP_OFF)
            throw new IllegalArgumentException();
        this.fitPolicy = fitPolicy;
    }

    public int getFitPolicy() {
        return fitPolicy;
    }

    public void setFont(int elementNum, Font font) {
        checkIndex(elementNum);
        fonts[elementNum] = font;
    }

    public Font getFont(int elementNum) {
        checkIndex(elementNum);
        Font f = fonts[elementNum];
        return f != null ? f : Font.getDefaultFont();
    }

    public void setSelectCommand(Command command) {
        if (listType != IMPLICIT)
            return;
        synchronized (Display.LCDUILock) {
            if (command == null) {
                selectCommand = null;
            }
            else {
                if (command != SELECT_COMMAND)
                    addCommandImpl(command);
                selectCommand = command;
            }
        }
    }

    public void removeCommand(Command cmd) {
        synchronized (Display.LCDUILock) {
            if (cmd != null && cmd == selectCommand)
                selectCommand = null;
            removeCommandImpl(cmd);
        }
    }

    Command getSelectCommand() {
        return selectCommand;
    }

    int getListType() {
        return listType;
    }

    private void insertImpl(int elementNum, String stringPart, Image imagePart) {
        if (stringPart == null)
            throw new NullPointerException();
        ensureCapacity(numElements + 1);
        int tail = numElements - elementNum;
        if (tail > 0) {
            System.arraycopy(strings, elementNum, strings, elementNum + 1, tail);
            System.arraycopy(images, elementNum, images, elementNum + 1, tail);
            System.arraycopy(fonts, elementNum, fonts, elementNum + 1, tail);
            System.arraycopy(selected, elementNum, selected, elementNum + 1, tail);
        }
        strings[elementNum] = stringPart;
        images[elementNum] = imagePart;
        fonts[elementNum] = null;
        selected[elementNum] = false;
        numElements++;

        /* The first element added to an IMPLICIT/EXCLUSIVE list becomes selected */
        if (numElements == 1 && listType != MULTIPLE)
            selected[0] = true;
    }

    private void ensureCapacity(int cap) {
        if (cap <= strings.length)
            return;
        int newCap = strings.length * 2;
        if (newCap < cap)
            newCap = cap;
        String[] s = new String[newCap];
        Image[] im = new Image[newCap];
        Font[] f = new Font[newCap];
        boolean[] sel = new boolean[newCap];
        System.arraycopy(strings, 0, s, 0, numElements);
        System.arraycopy(images, 0, im, 0, numElements);
        System.arraycopy(fonts, 0, f, 0, numElements);
        System.arraycopy(selected, 0, sel, 0, numElements);
        strings = s;
        images = im;
        fonts = f;
        selected = sel;
    }

    private void checkIndex(int elementNum) {
        if (elementNum < 0 || elementNum >= numElements)
            throw new IndexOutOfBoundsException();
    }
}
