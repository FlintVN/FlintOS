package javax.microedition.rms;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Arrays;
import java.util.Hashtable;
import java.util.Vector;
import com.sun.midp.midlet.MIDletSuite;

public class RecordStore {
    public static final int AUTHMODE_PRIVATE = 0;
    public static final int AUTHMODE_ANY = 1;

    private static final String RMS_ROOT = "/data/rms";
    private static final String FILE_EXT = ".rms";

    private static final int MAGIC = 0x464C5253;  /* "FLRS" */
    private static final int FORMAT_VERSION = 1;
    private static final int HEADER_SIZE = 26;
    private static final int SLOT_HEADER_SIZE = 12;
    private static final int MAX_NAME_LENGTH = 32;
    private static final long MAX_STORE_SIZE = 4L * 1024 * 1024;

    private static final Hashtable<String, RecordStore> openStores = new Hashtable<>();

    private static final class Slot {
        int id;
        long offset;
        int capacity;
        int length;

        Slot(int id, long offset, int capacity, int length) {
            this.id = id;
            this.offset = offset;
            this.capacity = capacity;
            this.length = length;
        }
    }

    private final String name;
    private final String path;
    private final boolean ownSuite;

    private int openCount;
    private int version;
    private int nextId;
    private long lastModified;
    private int authMode;
    private boolean writable;
    private long fileEnd;

    private final Hashtable<Integer, Slot> records = new Hashtable<>();
    private final Vector<Slot> freeSlots = new Vector<>();
    private final Vector<RecordListener> listeners = new Vector<>();

    private RecordStore(String name, String path, boolean ownSuite) {
        this.name = name;
        this.path = path;
        this.ownSuite = ownSuite;
    }

    public static RecordStore openRecordStore(String recordStoreName, boolean createIfNecessary) throws RecordStoreException, RecordStoreFullException, RecordStoreNotFoundException {
        return openRecordStore(recordStoreName, createIfNecessary, AUTHMODE_PRIVATE, false);
    }

    public static RecordStore openRecordStore(String recordStoreName, boolean createIfNecessary, int authmode, boolean writable) throws RecordStoreException, RecordStoreFullException, RecordStoreNotFoundException {
        checkName(recordStoreName);
        checkAuthMode(authmode);
        String dir = getSuiteDir(MIDletSuite.getVendor(), MIDletSuite.getName());
        return open(recordStoreName, dir, true, createIfNecessary, authmode, writable);
    }

    public static RecordStore openRecordStore(String recordStoreName, String vendorName, String suiteName) throws RecordStoreException, RecordStoreNotFoundException {
        if (vendorName == null || suiteName == null)
            throw new IllegalArgumentException("vendorName and suiteName must not be null");
        checkName(recordStoreName);
        if (vendorName.equals(MIDletSuite.getVendor()) && suiteName.equals(MIDletSuite.getName()))
            return openRecordStore(recordStoreName, false);
        return open(recordStoreName, getSuiteDir(vendorName, suiteName), false, false, AUTHMODE_PRIVATE, false);
    }

    public static void deleteRecordStore(String recordStoreName) throws RecordStoreException, RecordStoreNotFoundException {
        checkName(recordStoreName);
        String path = getStorePath(getSuiteDir(MIDletSuite.getVendor(), MIDletSuite.getName()), recordStoreName);
        synchronized (openStores) {
            if (openStores.get(path) != null)
                throw new RecordStoreException("Record store is open: " + recordStoreName);
            File file = new File(path);
            if (!file.isFile())
                throw new RecordStoreNotFoundException(recordStoreName);
            if (!file.delete())
                throw new RecordStoreException("Cannot delete record store: " + recordStoreName);
        }
    }

    public static String[] listRecordStores() {
        String[] files = new File(getSuiteDir(MIDletSuite.getVendor(), MIDletSuite.getName())).list();
        if (files == null)
            return null;

        String[] names = new String[files.length];
        int count = 0;
        for (String file : files) {
            if (file.length() > FILE_EXT.length() && file.toLowerCase().endsWith(FILE_EXT)) {
                String n = hexDecode(file.substring(0, file.length() - FILE_EXT.length()));
                if (n != null)
                    names[count++] = n;
            }
        }
        if (count == 0)
            return null;
        return (count == names.length) ? names : Arrays.copyOf(names, count);
    }

    private static RecordStore open(String name, String dir, boolean ownSuite, boolean create, int authmode, boolean writable) throws RecordStoreException {
        String path = getStorePath(dir, name);
        synchronized (openStores) {
            RecordStore rs = openStores.get(path);
            if (rs == null) {
                File file = new File(path);
                rs = new RecordStore(name, path, ownSuite);
                if (file.isFile())
                    rs.load();
                else if (!create)
                    throw new RecordStoreNotFoundException(name);
                else
                    rs.create(dir, authmode, writable);
            }
            if (!ownSuite && rs.authMode != AUTHMODE_ANY)
                throw new SecurityException("Access to record store denied: " + name);
            if (rs.openCount == 0)
                openStores.put(path, rs);
            rs.openCount++;
            return rs;
        }
    }

    public void closeRecordStore() throws RecordStoreNotOpenException, RecordStoreException {
        synchronized (openStores) {
            synchronized (this) {
                checkOpen();
                if (--openCount > 0)
                    return;
                openStores.remove(path);
                listeners.removeAllElements();
                records.clear();
                freeSlots.removeAllElements();
            }
        }
    }

    public void setMode(int authmode, boolean writable) throws RecordStoreException {
        checkAuthMode(authmode);
        synchronized (this) {
            checkOpen();
            if (!ownSuite)
                throw new SecurityException("Only the owning MIDlet suite can change the mode");
            this.authMode = authmode;
            this.writable = writable;
            try (RandomAccessFile f = openFile()) {
                writeHeader(f);
            }
            catch (IOException e) {
                throw toRecordStoreException(e);
            }
        }
    }

    public String getName() throws RecordStoreNotOpenException {
        checkOpen();
        return name;
    }

    public synchronized int getVersion() throws RecordStoreNotOpenException {
        checkOpen();
        return version;
    }

    public synchronized int getNumRecords() throws RecordStoreNotOpenException {
        checkOpen();
        return records.size();
    }

    public synchronized int getSize() throws RecordStoreNotOpenException {
        checkOpen();
        return (int)fileEnd;
    }

    public synchronized int getSizeAvailable() throws RecordStoreNotOpenException {
        checkOpen();
        long avail = MAX_STORE_SIZE - fileEnd - SLOT_HEADER_SIZE;
        return (avail > 0) ? (int)avail : 0;
    }

    public synchronized long getLastModified() throws RecordStoreNotOpenException {
        checkOpen();
        return lastModified;
    }

    public synchronized int getNextRecordID() throws RecordStoreNotOpenException, RecordStoreException {
        checkOpen();
        return nextId;
    }

    public void addRecordListener(RecordListener listener) {
        synchronized (this) {
            if (openCount <= 0)
                return;
        }
        if (listener != null && !listeners.contains(listener))
            listeners.addElement(listener);
    }

    public void removeRecordListener(RecordListener listener) {
        listeners.removeElement(listener);
    }

    public RecordEnumeration enumerateRecords(RecordFilter filter, RecordComparator comparator, boolean keepUpdated) throws RecordStoreNotOpenException {
        checkOpen();
        return new RecordEnumerationImpl(this, filter, comparator, keepUpdated);
    }

    public int addRecord(byte[] data, int offset, int numBytes) throws RecordStoreNotOpenException, RecordStoreException, RecordStoreFullException {
        checkData(data, offset, numBytes);
        int id;
        synchronized (this) {
            checkOpen();
            checkWritable();
            id = nextId;
            try (RandomAccessFile f = openFile()) {
                Slot slot = allocSlot(numBytes);
                slot.id = id;
                slot.length = numBytes;
                writeSlot(f, slot, data, offset);
                records.put(id, slot);
                nextId = id + 1;
                touch(f);
            }
            catch (IOException e) {
                throw toRecordStoreException(e);
            }
        }
        notifyListeners(0, id);
        return id;
    }

    public void deleteRecord(int recordId) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        synchronized (this) {
            checkOpen();
            checkWritable();
            Slot slot = getSlot(recordId);
            try (RandomAccessFile f = openFile()) {
                f.seek(slot.offset);
                f.writeInt(0);
                records.remove(recordId);
                slot.id = 0;
                slot.length = 0;
                freeSlots.addElement(slot);
                touch(f);
            }
            catch (IOException e) {
                throw toRecordStoreException(e);
            }
        }
        notifyListeners(2, recordId);
    }

    public void setRecord(int recordId, byte[] newData, int offset, int numBytes) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException, RecordStoreFullException {
        checkData(newData, offset, numBytes);
        synchronized (this) {
            checkOpen();
            checkWritable();
            Slot slot = getSlot(recordId);
            try (RandomAccessFile f = openFile()) {
                if (numBytes <= slot.capacity) {
                    /* Fits into the current slot, rewrite in place */
                    slot.length = numBytes;
                    writeSlot(f, slot, newData, offset);
                }
                else {
                    /* Move record to a bigger slot, then release the old one */
                    Slot newSlot = allocSlot(numBytes);
                    newSlot.id = recordId;
                    newSlot.length = numBytes;
                    writeSlot(f, newSlot, newData, offset);
                    f.seek(slot.offset);
                    f.writeInt(0);
                    slot.id = 0;
                    slot.length = 0;
                    freeSlots.addElement(slot);
                    records.put(recordId, newSlot);
                }
                touch(f);
            }
            catch (IOException e) {
                throw toRecordStoreException(e);
            }
        }
        notifyListeners(1, recordId);
    }

    public synchronized int getRecordSize(int recordId) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        checkOpen();
        return getSlot(recordId).length;
    }

    public synchronized byte[] getRecord(int recordId) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        checkOpen();
        Slot slot = getSlot(recordId);
        if (slot.length == 0)
            return null;
        byte[] data = new byte[slot.length];
        readSlotData(slot, data, 0);
        return data;
    }

    public synchronized int getRecord(int recordId, byte[] buffer, int offset) throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        checkOpen();
        Slot slot = getSlot(recordId);
        if (buffer == null)
            throw new NullPointerException();
        if (offset < 0 || offset + slot.length > buffer.length)
            throw new ArrayIndexOutOfBoundsException();
        if (slot.length > 0)
            readSlotData(slot, buffer, offset);
        return slot.length;
    }

    synchronized int[] getRecordIds() {
        int[] ids = new int[records.size()];
        int i = 0;
        for (Integer id : records.keySet())
            ids[i++] = id;
        Arrays.sort(ids);
        return ids;
    }

    boolean isOpen() {
        return openCount > 0;
    }

    private void create(String dir, int authmode, boolean writable) throws RecordStoreException {
        /* mkdirs() returns false if the directory already exists */
        File d = new File(dir);
        if (!d.mkdirs() && !d.isDirectory())
            throw new RecordStoreException("Cannot create directory: " + dir);
        this.version = 0;
        this.nextId = 1;
        this.lastModified = System.currentTimeMillis();
        this.authMode = authmode;
        this.writable = writable;
        this.fileEnd = HEADER_SIZE;
        try (RandomAccessFile f = new RandomAccessFile(path, "rw")) {
            f.setLength(0);
            writeHeader(f);
        }
        catch (IOException e) {
            new File(path).delete();
            throw toRecordStoreException(e);
        }
    }

    private void load() throws RecordStoreException {
        boolean truncate = false;
        try (RandomAccessFile f = new RandomAccessFile(path, "r")) {
            long len = f.length();
            if (len < HEADER_SIZE)
                throw new RecordStoreException("Corrupted record store: " + name);
            if (f.readInt() != MAGIC || f.readInt() != FORMAT_VERSION)
                throw new RecordStoreException("Unsupported record store format: " + name);
            version = f.readInt();
            nextId = f.readInt();
            lastModified = f.readLong();
            authMode = f.readByte();
            writable = f.readByte() != 0;
            if (authMode != AUTHMODE_ANY)
                authMode = AUTHMODE_PRIVATE;

            long pos = HEADER_SIZE;
            while (pos + SLOT_HEADER_SIZE <= len) {
                f.seek(pos);
                int id = f.readInt();
                int capacity = f.readInt();
                int length = f.readInt();
                if (capacity < 0 || length < 0 || length > capacity || pos + SLOT_HEADER_SIZE + capacity > len)
                    break;  /* Broken tail (e.g. interrupted write) */

                Slot slot = new Slot(id, pos, capacity, length);
                if (id > 0) {
                    Slot old = records.put(id, slot);
                    if (old != null) {
                        old.id = 0;
                        old.length = 0;
                        freeSlots.addElement(old);
                    }
                    if (id >= nextId)
                        nextId = id + 1;
                }
                else {
                    slot.id = 0;
                    slot.length = 0;
                    freeSlots.addElement(slot);
                }
                pos += SLOT_HEADER_SIZE + capacity;
            }
            fileEnd = pos;
            truncate = (pos != len);
        }
        catch (IOException e) {
            throw toRecordStoreException(e);
        }

        if (truncate) {
            try (RandomAccessFile f = new RandomAccessFile(path, "rw")) {
                f.setLength(fileEnd);
            }
            catch (IOException e) {

            }
        }
    }

    private RandomAccessFile openFile() throws IOException {
        return new RandomAccessFile(path, "rw");
    }

    private void writeHeader(RandomAccessFile f) throws IOException {
        byte[] buf = new byte[HEADER_SIZE];
        putInt(buf, 0, MAGIC);
        putInt(buf, 4, FORMAT_VERSION);
        putInt(buf, 8, version);
        putInt(buf, 12, nextId);
        putInt(buf, 16, (int)(lastModified >>> 32));
        putInt(buf, 20, (int)lastModified);
        buf[24] = (byte)authMode;
        buf[25] = (byte)(writable ? 1 : 0);
        f.seek(0);
        f.write(buf, 0, HEADER_SIZE);
    }

    private void touch(RandomAccessFile f) throws IOException {
        version++;
        lastModified = System.currentTimeMillis();
        writeHeader(f);
    }

    private Slot allocSlot(int size) throws RecordStoreFullException {
        Slot best = null;
        int bestIdx = -1;
        for (int i = 0; i < freeSlots.size(); i++) {
            Slot s = freeSlots.elementAt(i);
            if (s.capacity >= size && (best == null || s.capacity < best.capacity)) {
                best = s;
                bestIdx = i;
                if (s.capacity == size)
                    break;
            }
        }
        if (best != null) {
            freeSlots.removeElementAt(bestIdx);
            return best;
        }

        long end = fileEnd + SLOT_HEADER_SIZE + size;
        if (end > MAX_STORE_SIZE)
            throw new RecordStoreFullException("Record store is full: " + name);
        Slot slot = new Slot(0, fileEnd, size, 0);
        fileEnd = end;
        return slot;
    }

    private static void writeSlot(RandomAccessFile f, Slot slot, byte[] data, int offset) throws IOException {
        byte[] buf = new byte[SLOT_HEADER_SIZE + slot.length];
        putInt(buf, 0, slot.id);
        putInt(buf, 4, slot.capacity);
        putInt(buf, 8, slot.length);
        if (slot.length > 0)
            System.arraycopy(data, offset, buf, SLOT_HEADER_SIZE, slot.length);
        f.seek(slot.offset);
        f.write(buf, 0, buf.length);
        long slotEnd = slot.offset + SLOT_HEADER_SIZE + slot.capacity;
        if (f.length() < slotEnd)
            f.setLength(slotEnd);
    }

    private void readSlotData(Slot slot, byte[] buffer, int offset) throws RecordStoreException {
        try (RandomAccessFile f = new RandomAccessFile(path, "r")) {
            f.seek(slot.offset + SLOT_HEADER_SIZE);
            f.readFully(buffer, offset, slot.length);
        }
        catch (IOException e) {
            throw toRecordStoreException(e);
        }
    }

    private static void putInt(byte[] buf, int off, int v) {
        buf[off] = (byte)(v >>> 24);
        buf[off + 1] = (byte)(v >>> 16);
        buf[off + 2] = (byte)(v >>> 8);
        buf[off + 3] = (byte)v;
    }

    private void checkOpen() throws RecordStoreNotOpenException {
        if (openCount <= 0)
            throw new RecordStoreNotOpenException(name);
    }

    private void checkWritable() {
        if (!ownSuite && !writable)
            throw new SecurityException("Record store is read-only: " + name);
    }

    private Slot getSlot(int recordId) throws InvalidRecordIDException {
        Slot slot = records.get(recordId);
        if (slot == null)
            throw new InvalidRecordIDException("Invalid record id: " + recordId);
        return slot;
    }

    private static void checkData(byte[] data, int offset, int numBytes) {
        if (numBytes < 0)
            throw new ArrayIndexOutOfBoundsException();
        if (data == null) {
            if (numBytes > 0)
                throw new NullPointerException();
            return;
        }
        if (offset < 0 || offset + numBytes > data.length)
            throw new ArrayIndexOutOfBoundsException();
    }

    private static void checkName(String name) {
        if (name == null)
            throw new NullPointerException();
        if (name.length() < 1 || name.length() > MAX_NAME_LENGTH)
            throw new IllegalArgumentException("Invalid record store name: " + name);
    }

    private static void checkAuthMode(int authmode) {
        if (authmode != AUTHMODE_PRIVATE && authmode != AUTHMODE_ANY)
            throw new IllegalArgumentException("Invalid authmode: " + authmode);
    }

    private static RecordStoreException toRecordStoreException(IOException e) {
        String msg = e.getMessage();
        return new RecordStoreException((msg != null) ? msg : e.toString());
    }

    private void notifyListeners(int type, int recordId) {
        Object[] list;
        synchronized (listeners) {
            if (listeners.isEmpty())
                return;
            list = listeners.toArray();
        }
        for (Object o : list) {
            RecordListener l = (RecordListener)o;
            switch (type) {
                case 0 -> l.recordAdded(this, recordId);
                case 1 -> l.recordChanged(this, recordId);
                default -> l.recordDeleted(this, recordId);
            }
        }
    }

    private static String getSuiteDir(String vendor, String suite) {
        return RMS_ROOT + "/" + toHex8(vendor.hashCode()) + toHex8(suite.hashCode());
    }

    private static String getStorePath(String dir, String name) {
        return dir + "/" + hexEncode(name) + FILE_EXT;
    }

    private static String toHex8(int v) {
        String s = Integer.toHexString(v);
        return "00000000".substring(s.length()) + s;
    }

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static String hexEncode(String s) {
        byte[] bytes = s.getBytes();
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            chars[i * 2] = HEX[(bytes[i] >> 4) & 0x0F];
            chars[i * 2 + 1] = HEX[bytes[i] & 0x0F];
        }
        return new String(chars);
    }

    private static String hexDecode(String s) {
        if ((s.length() & 1) != 0)
            return null;
        byte[] bytes = new byte[s.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            int hi = Character.digit(s.charAt(i * 2), 16);
            int lo = Character.digit(s.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0)
                return null;
            bytes[i] = (byte)((hi << 4) | lo);
        }
        return new String(bytes);
    }
}
