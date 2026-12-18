package javax.microedition.rms;

final class RecordEnumerationImpl implements RecordEnumeration, RecordListener {
    private RecordStore store;
    private final RecordFilter filter;
    private final RecordComparator comparator;
    private boolean keepUpdated;

    private int[] ids = new int[0];
    private int index = -1;

    RecordEnumerationImpl(RecordStore store, RecordFilter filter, RecordComparator comparator, boolean keepUpdated) {
        this.store = store;
        this.filter = filter;
        this.comparator = comparator;
        build();
        keepUpdated(keepUpdated);
    }

    public synchronized int numRecords() {
        checkDestroyed();
        return ids.length;
    }

    public byte[] nextRecord() throws InvalidRecordIDException, RecordStoreNotOpenException, RecordStoreException {
        checkStoreOpen();
        return store.getRecord(nextRecordId());
    }

    public synchronized int nextRecordId() throws InvalidRecordIDException {
        checkDestroyed();
        if (!hasNextElement())
            throw new InvalidRecordIDException();
        return ids[++index];
    }

    public byte[] previousRecord() throws InvalidRecordIDException, RecordStoreNotOpenException, RecordStoreException {
        checkStoreOpen();
        return store.getRecord(previousRecordId());
    }

    public synchronized int previousRecordId() throws InvalidRecordIDException {
        checkDestroyed();
        if (!hasPreviousElement())
            throw new InvalidRecordIDException();
        index = (index < 0) ? ids.length - 1 : index - 1;
        return ids[index];
    }

    public synchronized boolean hasNextElement() {
        checkDestroyed();
        if (!store.isOpen())
            return false;
        return index + 1 < ids.length;
    }

    public synchronized boolean hasPreviousElement() {
        checkDestroyed();
        if (!store.isOpen())
            return false;
        return (index < 0) ? ids.length > 0 : index > 0;
    }

    public synchronized void reset() {
        checkDestroyed();
        index = -1;
    }

    public synchronized void rebuild() {
        checkDestroyed();
        build();
    }

    public synchronized void keepUpdated(boolean keepUpdated) {
        checkDestroyed();
        if (keepUpdated == this.keepUpdated)
            return;
        this.keepUpdated = keepUpdated;
        if (keepUpdated) {
            store.addRecordListener(this);
            build();
        }
        else
            store.removeRecordListener(this);
    }

    public synchronized boolean isKeptUpdated() {
        checkDestroyed();
        return keepUpdated;
    }

    public synchronized void destroy() {
        checkDestroyed();
        if (keepUpdated)
            store.removeRecordListener(this);
        keepUpdated = false;
        ids = null;
        store = null;
    }

    public synchronized void recordAdded(RecordStore recordStore, int recordId) {
        if (store != null && keepUpdated)
            build();
    }

    public synchronized void recordChanged(RecordStore recordStore, int recordId) {
        if (store != null && keepUpdated)
            build();
    }

    public synchronized void recordDeleted(RecordStore recordStore, int recordId) {
        if (store != null && keepUpdated)
            build();
    }

    private void build() {
        int currentId = (ids != null && index >= 0 && index < ids.length) ? ids[index] : 0;
        int[] all = store.getRecordIds();

        if (filter == null && comparator == null)
            ids = all;
        else {
            int count = 0;
            if (comparator != null) {
                byte[][] selData = new byte[all.length][];
                for (int id : all) {
                    byte[] data;
                    try {
                        data = store.getRecord(id);
                    }
                    catch (RecordStoreException e) {
                        continue;
                    }
                    if (filter != null && !filter.matches(data))
                        continue;
                    all[count] = id;
                    selData[count] = data;
                    count++;
                }

                for (int i = 1; i < count; i++) {
                    int id = all[i];
                    byte[] data = selData[i];
                    int j = i - 1;
                    while (j >= 0 && comparator.compare(selData[j], data) == RecordComparator.FOLLOWS) {
                        all[j + 1] = all[j];
                        selData[j + 1] = selData[j];
                        j--;
                    }
                    all[j + 1] = id;
                    selData[j + 1] = data;
                }
            }
            else {
                for (int id : all) {
                    byte[] data;
                    try {
                        data = store.getRecord(id);
                    }
                    catch (RecordStoreException e) {
                        continue;
                    }
                    if (!filter.matches(data))
                        continue;
                    all[count++] = id;
                }
            }

            if (count == all.length)
                ids = all;
            else {
                ids = new int[count];
                System.arraycopy(all, 0, ids, 0, count);
            }
        }

        if (index >= 0) {
            int newIndex = -1;
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == currentId) {
                    newIndex = i;
                    break;
                }
            }
            if (newIndex < 0)
                newIndex = Math.min(index, ids.length) - 1;
            index = newIndex;
        }
    }

    private void checkDestroyed() {
        if (store == null)
            throw new IllegalStateException("RecordEnumeration has been destroyed");
    }

    private void checkStoreOpen() throws RecordStoreNotOpenException {
        checkDestroyed();
        if (!store.isOpen())
            throw new RecordStoreNotOpenException();
    }
}
