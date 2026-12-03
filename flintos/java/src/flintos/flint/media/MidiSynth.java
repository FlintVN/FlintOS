package flint.media;

public final class MidiSynth implements AutoCloseable {
    private long handle = -1;
    private final int sampleRate;

    public MidiSynth(int sampleRate) {
        if (sampleRate <= 0)
            throw new IllegalArgumentException("Invalid sample rate: " + sampleRate);
        this.sampleRate = sampleRate;
        this.handle = init(sampleRate);
    }

    public int getSampleRate() {
        return sampleRate;
    }

    private static native long init(int sampleRate);

    public synchronized native void send(int msg);

    public void send(int status, int data1, int data2) {
        send((status & 0xFF) | ((data1 & 0x7F) << 8) | ((data2 & 0x7F) << 16));
    }

    public synchronized native int render(byte[] b, int off, int len);

    public synchronized native void reset();

    public synchronized native void setPitch(int milliSemitones);

    private native void close0();

    @Override
    public synchronized void close() {
        close0();
    }
}
