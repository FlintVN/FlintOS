package flint.media;

public class AudioTrack implements AutoCloseable {
    private int pos = -1;

    private int sampleRate;
    private int audioFormat;
    private int channels;
    private int volume;

    private byte[] buff;
    private int bufPos;

    private int srcPos;
    private int srcAcc;

    private static native int getFrameSize();

    public AudioTrack(int sampleRate, int audioFormat, int channels) {
        this.sampleRate = sampleRate;
        this.audioFormat = audioFormat;
        this.channels = channels;
        this.volume = 100;
        this.buff = new byte[getFrameSize()];
    }

    public int getSampleRate() {
        return sampleRate;
    }

    public int getChannels() {
        return channels;
    }

    public int getVolume() {
        return volume;
    }

    public void setVolume(int vol) {
        if (vol < 0)
            this.volume = 0;
        else if (vol > 100)
            this.volume = 100;
        else
            this.volume = vol;
    }

    public void open() {
        if (pos >= 0)
            throw new IllegalStateException("AudioTrack has been opened");
        pos = open0();
    }

    private native int open0();

    public native void write(byte[] b);

    public native void write(byte[] b, int off, int len);

    public void close() {
        this.pos = -1;
        this.bufPos = 0;
        this.srcPos = 0;
        this.srcAcc = 0;
    }
}
