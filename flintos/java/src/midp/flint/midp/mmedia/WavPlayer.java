package flint.midp.mmedia;

import java.io.IOException;
import java.io.InputStream;

import javax.microedition.media.Control;
import javax.microedition.media.MediaException;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;
import javax.microedition.media.control.VolumeControl;

import flint.media.AudioFormat;
import flint.media.AudioTrack;

public final class WavPlayer implements Player, VolumeControl, Runnable {
    private static final String CONTENT_TYPE = "audio/x-wav";

    private static final int WAVE_FORMAT_PCM = 0x0001;
    private static final int WAVE_FORMAT_EXTENSIBLE = 0xFFFE;

    private final Object lock = new Object();

    private InputStream stream;
    private boolean rewindable;
    private int state = UNREALIZED;

    private int channels;
    private int sampleRate;
    private int bitsPerSample;
    private int blockAlign;
    private int dataLen = -1;

    private AudioTrack track;
    private Thread thread;
    private boolean running;
    private boolean endOfMedia;
    private int mediaPos;
    private int seekPos = -1;
    private int loopCount = 1;
    private int loopsLeft;

    private int level = 100;
    private boolean muted;

    private PlayerListener[] listeners;
    private int listenerCount;

    public WavPlayer(InputStream stream) {
        if (stream == null)
            throw new IllegalArgumentException();
        this.stream = stream;
    }

    public void realize() throws MediaException {
        synchronized (lock) {
            checkClosed();
            if (state != UNREALIZED)
                return;
            if (stream == null)
                throw new MediaException("Stream is not available");
            try {
                parseHeader(stream);
                rewindable = stream.markSupported();
                if (rewindable)
                    stream.mark(Integer.MAX_VALUE);
            }
            catch (IOException e) {
                closeStream();
                throw new MediaException("Failed to read WAV data: " + e.getMessage());
            }
            catch (MediaException e) {
                closeStream();
                throw e;
            }
            state = REALIZED;
        }
    }

    public void prefetch() throws MediaException {
        synchronized (lock) {
            checkClosed();
            if (state >= PREFETCHED)
                return;
            if (state == UNREALIZED)
                realize();
            int encoding = (bitsPerSample == 8) ? AudioFormat.ENCODING_PCM_8BIT : AudioFormat.ENCODING_PCM_16BIT;
            track = new AudioTrack(sampleRate, encoding, channels);
            track.setVolume(muted ? 0 : level);
            state = PREFETCHED;
        }
    }

    public void start() throws MediaException {
        synchronized (lock) {
            checkClosed();
            if (state == STARTED)
                return;

            waitForThread();
            checkClosed();
            if (state < PREFETCHED)
                prefetch();

            if (endOfMedia) {
                if (seekPos < 0) {
                    if (!rewindable)
                        throw new MediaException("Cannot restart, the stream is not rewindable");
                    seekPos = 0;
                }
                endOfMedia = false;
            }
            if (loopsLeft == 0)
                loopsLeft = loopCount;

            track.open();
            running = true;
            state = STARTED;
            thread = new Thread(this, null, 512);
            thread.setDaemon(true);
            thread.start();

            postEvent(PlayerListener.STARTED, Long.valueOf(currentTime()));
        }
    }

    public void stop() throws MediaException {
        synchronized (lock) {
            checkClosed();
            if (state != STARTED)
                return;
            state = PREFETCHED;
            waitForThread();
            if (state == STARTED)
                state = PREFETCHED;
            postEvent(PlayerListener.STOPPED, Long.valueOf(currentTime()));
        }
    }

    public void deallocate() {
        synchronized (lock) {
            checkClosed();
            if (state == STARTED) {
                try {
                    stop();
                }
                catch (MediaException e) {

                }
            }
            if (state == PREFETCHED) {
                track = null;
                state = REALIZED;
            }
        }
    }

    public void close() {
        synchronized (lock) {
            if (state == CLOSED)
                return;
            waitForThread();
            closeStream();
            track = null;
            state = CLOSED;
            postEvent(PlayerListener.CLOSED, null);
            listeners = null;
            listenerCount = 0;
        }
    }

    public long setMediaTime(long now) throws MediaException {
        synchronized (lock) {
            checkClosed();
            checkRealized();
            if (now < 0)
                now = 0;

            long frames = (now / 1000000L) * sampleRate + (now % 1000000L) * sampleRate / 1000000L;
            long pos = frames * blockAlign;
            if (pos < 0 || pos > Integer.MAX_VALUE)
                pos = (Integer.MAX_VALUE / blockAlign) * blockAlign;
            if (dataLen >= 0 && pos > dataLen)
                pos = dataLen;

            if (pos < mediaPos && !rewindable)
                throw new MediaException("Seeking backward is not supported for this stream");

            seekPos = (int)pos;
            endOfMedia = false;
            return toTime(seekPos);
        }
    }

    public long getMediaTime() {
        synchronized (lock) {
            checkClosed();
            if (state == UNREALIZED)
                return TIME_UNKNOWN;
            return currentTime();
        }
    }

    public long getDuration() {
        synchronized (lock) {
            checkClosed();
            if (state == UNREALIZED || dataLen < 0)
                return TIME_UNKNOWN;
            return toTime(dataLen);
        }
    }

    public int getState() {
        return state;
    }

    public String getContentType() {
        synchronized (lock) {
            checkClosed();
            checkRealized();
            return CONTENT_TYPE;
        }
    }

    public void setLoopCount(int count) {
        synchronized (lock) {
            checkClosed();
            if (state == STARTED)
                throw new IllegalStateException("Player is started");
            if (count == 0 || count < -1)
                throw new IllegalArgumentException("Invalid loop count: " + count);
            loopCount = count;
            loopsLeft = count;
        }
    }

    public void addPlayerListener(PlayerListener playerListener) {
        synchronized (lock) {
            checkClosed();
            if (playerListener == null)
                return;
            PlayerListener[] l = listeners;
            for (int i = 0; i < listenerCount; i++) {
                if (l[i] == playerListener)
                    return;
            }
            if (l == null) {
                l = new PlayerListener[4];
                listeners = l;
            }
            else if (listenerCount == l.length) {
                l = new PlayerListener[listenerCount + 4];
                System.arraycopy(listeners, 0, l, 0, listenerCount);
                listeners = l;
            }
            l[listenerCount++] = playerListener;
        }
    }

    public void removePlayerListener(PlayerListener playerListener) {
        synchronized (lock) {
            checkClosed();
            if (playerListener == null)
                return;
            PlayerListener[] l = listeners;
            for (int i = 0; i < listenerCount; i++) {
                if (l[i] == playerListener) {
                    listenerCount--;
                    if (i < listenerCount)
                        System.arraycopy(l, i + 1, l, i, listenerCount - i);
                    l[listenerCount] = null;
                    return;
                }
            }
        }
    }

    private void postEvent(String event, Object eventData) {
        if (listenerCount == 0)
            return;
        PlayerListener[] l = new PlayerListener[listenerCount];
        System.arraycopy(listeners, 0, l, 0, listenerCount);
        PlayerEvent.post(this, l, event, eventData);
    }

    public Control[] getControls() {
        synchronized (lock) {
            checkClosed();
            checkRealized();
            return new Control[] { this };
        }
    }

    public Control getControl(String controlType) {
        if (controlType == null)
            throw new IllegalArgumentException();
        synchronized (lock) {
            checkClosed();
            checkRealized();
            if (controlType.equals("VolumeControl") || controlType.equals("javax.microedition.media.control.VolumeControl"))
                return this;
            return null;
        }
    }

    public void setMute(boolean mute) {
        synchronized (lock) {
            if (muted == mute)
                return;
            muted = mute;
            applyVolume();
            postEvent(PlayerListener.VOLUME_CHANGED, this);
        }
    }

    public boolean isMuted() {
        return muted;
    }

    public int setLevel(int newLevel) {
        if (newLevel < 0)
            newLevel = 0;
        else if (newLevel > 100)
            newLevel = 100;
        synchronized (lock) {
            if (level != newLevel) {
                level = newLevel;
                applyVolume();
                postEvent(PlayerListener.VOLUME_CHANGED, this);
            }
            return level;
        }
    }

    public int getLevel() {
        return level;
    }

    private void applyVolume() {
        if (track != null)
            track.setVolume(muted ? 0 : level);
    }

    public void run() {
        AudioTrack track = this.track;
        try {
            playLoop(track);
        }
        catch (Throwable e) {
            synchronized (lock) {
                running = false;
                if (state == STARTED)
                    state = PREFETCHED;
                postEvent(PlayerListener.ERROR, e.toString());
            }
        }
        finally {
            track.close();
            synchronized (lock) {
                thread = null;
                lock.notifyAll();
            }
        }
    }

    private void playLoop(AudioTrack t) throws IOException {
        final byte[] buf = new byte[(1024 / blockAlign) * blockAlign];

        while (true) {
            int seek;
            int want;
            synchronized (lock) {
                if (!running)
                    return;
                seek = seekPos;
                seekPos = -1;
            }

            if (seek >= 0)
                doSeek(seek);

            synchronized (lock) {
                want = buf.length;
                if (dataLen >= 0 && want > dataLen - mediaPos)
                    want = dataLen - mediaPos;
            }

            int n = (want > 0) ? readFully(stream, buf, 0, want) : 0;
            n -= n % blockAlign;
            if (n <= 0) {
                synchronized (lock) {
                    if (dataLen < 0)
                        dataLen = mediaPos;
                    postEvent(PlayerListener.END_OF_MEDIA, Long.valueOf(toTime(mediaPos)));
                    if (loopsLeft > 0)
                        loopsLeft--;
                    if (running && loopsLeft != 0 && rewindable) {
                        if (seekPos < 0)
                            seekPos = 0;
                        continue;
                    }
                    loopsLeft = 0;
                    endOfMedia = true;
                    running = false;
                    if (state == STARTED)
                        state = PREFETCHED;
                }
                return;
            }

            synchronized (lock) {
                mediaPos += n;
            }

            t.write(buf, 0, n);
        }
    }

    private void doSeek(int pos) throws IOException {
        if (pos < mediaPos) {
            if (!rewindable)
                return;
            stream.reset();
            synchronized (lock) {
                mediaPos = 0;
            }
        }
        int skipped = skipData(stream, pos - mediaPos);
        synchronized (lock) {
            mediaPos += skipped;
        }
    }

    private void waitForThread() {
        while (thread != null) {
            running = false;
            try {
                lock.wait();
            }
            catch (InterruptedException e) {

            }
        }
    }

    private void checkClosed() {
        if (state == CLOSED)
            throw new IllegalStateException("Player is closed");
    }

    private void checkRealized() {
        if (state == UNREALIZED)
            throw new IllegalStateException("Player is unrealized");
    }

    private void closeStream() {
        if (stream != null) {
            try {
                stream.close();
            }
            catch (IOException e) {

            }
            stream = null;
        }
    }

    private long currentTime() {
        return toTime((seekPos >= 0) ? seekPos : mediaPos);
    }

    private long toTime(int pos) {
        if (sampleRate <= 0 || blockAlign <= 0)
            return TIME_UNKNOWN;
        long frames = pos / blockAlign;
        return (frames / sampleRate) * 1000000L + (frames % sampleRate) * 1000000L / sampleRate;
    }

    private void parseHeader(InputStream in) throws IOException, MediaException {
        byte[] hdr = new byte[12];
        if (readFully(in, hdr, 0, 12) != 12 || !checkTag(hdr, 0, "RIFF") || !checkTag(hdr, 8, "WAVE"))
            throw new MediaException("Not a WAV file");

        boolean hasFmt = false;
        byte[] chunk = new byte[8];
        while (true) {
            if (readFully(in, chunk, 0, 8) != 8)
                throw new MediaException("WAV data chunk not found");
            long size = readU32(chunk, 4);

            if (checkTag(chunk, 0, "fmt ")) {
                if (size < 16 || size > 64)
                    throw new MediaException("Invalid WAV fmt chunk");
                byte[] fmt = new byte[(int)size];
                if (readFully(in, fmt, 0, fmt.length) != fmt.length)
                    throw new IOException("Unexpected end of stream");
                if ((size & 1) != 0)
                    skipFully(in, 1);

                int format = readU16(fmt, 0);
                if (format == WAVE_FORMAT_EXTENSIBLE && size >= 26)
                    format = readU16(fmt, 24);
                channels = readU16(fmt, 2);
                sampleRate = (int)readU32(fmt, 4);
                bitsPerSample = readU16(fmt, 14);

                if (format != WAVE_FORMAT_PCM)
                    throw new MediaException("Unsupported WAV encoding: 0x" + Integer.toHexString(format));
                if (bitsPerSample != 8 && bitsPerSample != 16)
                    throw new MediaException("Unsupported WAV bits per sample: " + bitsPerSample);
                if (channels < 1 || channels > 2)
                    throw new MediaException("Unsupported WAV channels: " + channels);
                if (sampleRate <= 0)
                    throw new MediaException("Invalid WAV sample rate");
                blockAlign = channels * (bitsPerSample >> 3);
                hasFmt = true;
            }
            else if (checkTag(chunk, 0, "data")) {
                if (!hasFmt)
                    throw new MediaException("WAV fmt chunk missing");
                if (size > 0 && size < 0x7FFFFFFFL)
                    dataLen = (int)(size - (size % blockAlign));
                else
                    dataLen = -1;
                return;
            }
            else
                skipFully(in, size + (size & 1));
        }
    }

    private static boolean checkTag(byte[] b, int off, String tag) {
        for (int i = 0; i < 4; i++) {
            if (b[off + i] != (byte)tag.charAt(i))
                return false;
        }
        return true;
    }

    private static int readU16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long readU32(byte[] b, int off) {
        return ((long)readU16(b, off)) | (((long)readU16(b, off + 2)) << 16);
    }

    private static int readFully(InputStream in, byte[] b, int off, int len) throws IOException {
        int n = 0;
        while (n < len) {
            int r = in.read(b, off + n, len - n);
            if (r < 0)
                break;
            n += r;
        }
        return n;
    }

    private static int skipData(InputStream in, int n) throws IOException {
        int skipped = 0;
        while (skipped < n) {
            long s = in.skip(n - skipped);
            if (s <= 0) {
                if (in.read() < 0)
                    break;
                s = 1;
            }
            skipped += (int)s;
        }
        return skipped;
    }

    private static void skipFully(InputStream in, long n) throws IOException {
        while (n > 0) {
            long s = in.skip(n);
            if (s <= 0) {
                if (in.read() < 0)
                    throw new IOException("Unexpected end of stream");
                s = 1;
            }
            n -= s;
        }
    }
}
