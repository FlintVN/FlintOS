package flint.midp.mmedia;

import java.io.IOException;
import java.io.InputStream;

import javax.microedition.media.Control;
import javax.microedition.media.MediaException;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;
import javax.microedition.media.control.MIDIControl;
import javax.microedition.media.control.PitchControl;
import javax.microedition.media.control.TempoControl;
import javax.microedition.media.control.VolumeControl;

import flint.media.AudioFormat;
import flint.media.AudioTrack;
import flint.media.MidiSynth;

public final class MidiPlayer implements Player, VolumeControl, MIDIControl, TempoControl, PitchControl, Runnable {
    private static final String CONTENT_TYPE = "audio/midi";
    private static final String CONTROL_PACKAGE = "javax.microedition.media.control.";

    private static final int SAMPLE_RATE = 22050;
    private static final int BUF_SAMPLES = 512;
    private static final int TAIL_SAMPLES = SAMPLE_RATE;
    private static final int GRANULE = 16;

    private static final int NORMAL_RATE = 100000;
    private static final int MIN_RATE = 10000;
    private static final int MAX_RATE = 400000;
    private static final int MIN_TEMPO = 10000;
    private static final int MAX_TEMPO = 300000;
    private static final int DEFAULT_TEMPO = 120000;
    private static final int MIN_PITCH = -24000;
    private static final int MAX_PITCH = 24000;

    private static final int MODE_SCAN = 0;
    private static final int MODE_SEEK = 1;
    private static final int MODE_PLAY = 2;

    private static final long END = Long.MAX_VALUE;

    private final Object lock = new Object();
    private final boolean device;

    private InputStream stream;
    private int state = UNREALIZED;

    private byte[] data;
    private int division;
    private long smpteRate;
    private int trkCount;
    private int[] trkStart;
    private int[] trkEnd;
    private long durationUs;
    private int initTempo = 500000;

    private int[] trkPos;
    private int[] trkStatus;
    private long[] trkTick;
    private long anchorTick;
    private long anchorUs;
    private int tempo = 500000;
    private boolean seqFresh = true;

    private final byte[] chProgram = new byte[16];
    private final byte[] chBankMsb = new byte[16];
    private final byte[] chBankLsb = new byte[16];
    private final byte[] chVolume = new byte[16];

    private MidiSynth synth;
    private AudioTrack track;
    private Thread thread;
    private boolean running;
    private boolean endOfMedia;
    private boolean wake;
    private long songSample;
    private long songAcc;
    private long seekUs = -1;
    private int pendingTempo = -1;
    private int rate = NORMAL_RATE;
    private int pitch;
    private int loopCount = 1;
    private int loopsLeft;

    private int level = 100;
    private boolean muted;

    private PlayerListener[] listeners;
    private int listenerCount;

    public MidiPlayer(InputStream stream) {
        if (stream == null)
            throw new IllegalArgumentException();
        this.stream = stream;
        this.device = false;
    }

    public MidiPlayer() {
        this.device = true;
    }

    public void realize() throws MediaException {
        synchronized (lock) {
            checkClosed();
            if (state != UNREALIZED)
                return;
            if (device) {
                state = REALIZED;
                return;
            }
            if (stream == null)
                throw new MediaException("Stream is not available");
            try {
                data = readAll(stream);
                parseHeader();
                scanDuration();
            }
            catch (IOException e) {
                data = null;
                throw new MediaException("Failed to read MIDI data: " + e.getMessage());
            }
            catch (MediaException e) {
                data = null;
                throw e;
            }
            finally {
                closeStream();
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
            synth = new MidiSynth(SAMPLE_RATE);
            if (pitch != 0)
                synth.setPitch(pitch);
            resetChannelState();
            track = new AudioTrack(SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, 1);
            track.setVolume(muted ? 0 : level);
            if (device) {
                wake = false;
                running = true;
                startThread();
            }
            else if (seekUs < 0 && !endOfMedia && (!seqFresh || songSample != 0)) {
                seekUs = currentTime();
            }
            state = PREFETCHED;
        }
    }

    public void start() throws MediaException {
        synchronized (lock) {
            checkClosed();
            if (state == STARTED)
                return;

            if (device) {
                if (state < PREFETCHED)
                    prefetch();
                state = STARTED;
                postEvent(PlayerListener.STARTED, Long.valueOf(TIME_UNKNOWN));
                return;
            }

            waitForThread();
            checkClosed();
            if (state < PREFETCHED)
                prefetch();

            if (endOfMedia) {
                if (seekUs < 0)
                    seekUs = 0;
                endOfMedia = false;
            }
            if (loopsLeft == 0)
                loopsLeft = loopCount;

            track.open();
            running = true;
            state = STARTED;
            startThread();

            postEvent(PlayerListener.STARTED, Long.valueOf(currentTime()));
        }
    }

    public void stop() throws MediaException {
        synchronized (lock) {
            checkClosed();
            if (state != STARTED)
                return;
            state = PREFETCHED;
            if (!device) {
                waitForThread();
                if (state == STARTED)
                    state = PREFETCHED;
            }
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
                waitForThread();
                releaseSynth();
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
            releaseSynth();
            trkStart = null;
            trkEnd = null;
            trkPos = null;
            trkStatus = null;
            trkTick = null;
            track = null;
            data = null;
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
            if (device)
                return 0;
            if (now < 0)
                now = 0;
            if (now > durationUs)
                now = durationUs;
            seekUs = now;
            endOfMedia = false;
            return now;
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
            if (state == UNREALIZED || device)
                return TIME_UNKNOWN;
            return durationUs;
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
            String name = controlType.startsWith(CONTROL_PACKAGE) ? controlType.substring(CONTROL_PACKAGE.length()) : controlType;
            switch (name) {
                case "VolumeControl":
                case "MIDIControl":
                case "PitchControl":
                    return this;
                case "TempoControl":
                case "RateControl":
                    return device ? null : this;
                default:
                    return null;
            }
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

    public boolean isBankQuerySupported() {
        return false;
    }

    public int[] getProgram(int channel) throws MediaException {
        checkChannel(channel);
        synchronized (lock) {
            checkMidi();
            return new int[] { ((chBankMsb[channel] & 0x7F) << 7) | (chBankLsb[channel] & 0x7F), chProgram[channel] & 0x7F };
        }
    }

    public int getChannelVolume(int channel) {
        checkChannel(channel);
        synchronized (lock) {
            checkMidi();
            return chVolume[channel];
        }
    }

    public void setProgram(int channel, int bank, int program) {
        checkChannel(channel);
        if (bank < -1 || bank > 16383)
            throw new IllegalArgumentException("Invalid bank: " + bank);
        if (program < 0 || program > 127)
            throw new IllegalArgumentException("Invalid program: " + program);
        synchronized (lock) {
            MidiSynth s = checkMidi();
            if (bank >= 0) {
                liveSend(s, 0xB0 | channel, 0, bank >> 7);
                liveSend(s, 0xB0 | channel, 32, bank & 0x7F);
            }
            liveSend(s, 0xC0 | channel, program, 0);
        }
    }

    public void setChannelVolume(int channel, int volume) {
        checkChannel(channel);
        if (volume < 0 || volume > 127)
            throw new IllegalArgumentException("Invalid volume: " + volume);
        synchronized (lock) {
            liveSend(checkMidi(), 0xB0 | channel, 7, volume);
        }
    }

    public int[] getBankList(boolean custom) throws MediaException {
        synchronized (lock) {
            checkMidi();
        }
        throw new MediaException("Bank query is not supported");
    }

    public int[] getProgramList(int bank) throws MediaException {
        synchronized (lock) {
            checkMidi();
        }
        throw new MediaException("Bank query is not supported");
    }

    public String getProgramName(int bank, int prog) throws MediaException {
        synchronized (lock) {
            checkMidi();
        }
        throw new MediaException("Bank query is not supported");
    }

    public String getKeyName(int bank, int prog, int key) throws MediaException {
        synchronized (lock) {
            checkMidi();
        }
        throw new MediaException("Bank query is not supported");
    }

    public void shortMidiEvent(int type, int data1, int data2) {
        if (type < 0x80 || type > 0xFF || type == 0xF0 || type == 0xF7)
            throw new IllegalArgumentException("Invalid MIDI event type: " + type);
        if (data1 < 0 || data1 > 127 || data2 < 0 || data2 > 127)
            throw new IllegalArgumentException("Invalid MIDI event data");
        synchronized (lock) {
            liveSend(checkMidi(), type, data1, data2);
        }
    }

    public int longMidiEvent(byte[] data, int offset, int length) {
        if (data == null || offset < 0 || length < 0 || offset > data.length - length)
            throw new IllegalArgumentException();
        synchronized (lock) {
            MidiSynth s = checkMidi();
            int p = offset;
            int end = offset + length;
            int runningStatus = 0;
            while (p < end) {
                int b = data[p] & 0xFF;
                if (b == 0xF0) {
                    int q = p + 1;
                    while (q < end && (data[q] & 0xFF) != 0xF7)
                        q++;
                    if (q - p == 5 && data[p + 1] == 0x7E && data[p + 3] == 0x09 && data[p + 4] == 0x01)
                        liveSend(s, 0xFF, 0, 0);
                    p = (q < end) ? q + 1 : end;
                    runningStatus = 0;
                    continue;
                }
                if (b >= 0xF8) {
                    if (b == 0xFF)
                        liveSend(s, 0xFF, 0, 0);
                    p++;
                    continue;
                }
                int status;
                if (b >= 0xF1) {
                    p += (b == 0xF2) ? 3 : ((b == 0xF1 || b == 0xF3) ? 2 : 1);
                    runningStatus = 0;
                    continue;
                }
                if (b >= 0x80) {
                    status = b;
                    runningStatus = b;
                    p++;
                }
                else if (runningStatus != 0)
                    status = runningStatus;
                else {
                    p++;
                    continue;
                }
                int type = status & 0xF0;
                int len = (type == 0xC0 || type == 0xD0) ? 1 : 2;
                if (p + len > end)
                    break;
                int d1 = data[p] & 0x7F;
                int d2 = (len > 1) ? (data[p + 1] & 0x7F) : 0;
                p += len;
                liveSend(s, status, d1, d2);
            }
            return length;
        }
    }

    private MidiSynth checkMidi() {
        checkClosed();
        if (state < PREFETCHED || synth == null)
            throw new IllegalStateException("Player is not prefetched");
        return synth;
    }

    private static void checkChannel(int channel) {
        if (channel < 0 || channel > 15)
            throw new IllegalArgumentException("Invalid channel: " + channel);
    }

    private void liveSend(MidiSynth s, int status, int data1, int data2) {
        sendMsg(s, status | (data1 << 8) | (data2 << 16));
        if (device) {
            wake = true;
            lock.notifyAll();
        }
    }

    private void sendMsg(MidiSynth s, int msg) {
        int status = msg & 0xFF;
        int ch = status & 0x0F;
        switch (status & 0xF0) {
            case 0xB0: {
                int ctrl = (msg >> 8) & 0x7F;
                byte val = (byte)((msg >> 16) & 0x7F);
                if (ctrl == 0)
                    chBankMsb[ch] = val;
                else if (ctrl == 32)
                    chBankLsb[ch] = val;
                else if (ctrl == 7)
                    chVolume[ch] = val;
                break;
            }
            case 0xC0:
                chProgram[ch] = (byte)((msg >> 8) & 0x7F);
                break;
            case 0xF0:
                if (status == 0xFF)
                    resetChannelState();
                break;
            default:
                break;
        }
        s.send(msg);
    }

    private void resetChannelState() {
        for (int i = 0; i < 16; i++) {
            chProgram[i] = 0;
            chBankMsb[i] = 0;
            chBankLsb[i] = 0;
            chVolume[i] = 100;
        }
    }

    private void resetSynth(MidiSynth s) {
        s.reset();
        resetChannelState();
    }

    public int setRate(int millirate) {
        if (millirate < MIN_RATE)
            millirate = MIN_RATE;
        else if (millirate > MAX_RATE)
            millirate = MAX_RATE;
        synchronized (lock) {
            rate = millirate;
        }
        return millirate;
    }

    public int getRate() {
        return rate;
    }

    public int getMaxRate() {
        return MAX_RATE;
    }

    public int getMinRate() {
        return MIN_RATE;
    }

    public int setTempo(int millitempo) {
        if (millitempo < MIN_TEMPO)
            millitempo = MIN_TEMPO;
        else if (millitempo > MAX_TEMPO)
            millitempo = MAX_TEMPO;
        synchronized (lock) {
            checkClosed();
            pendingTempo = (int)(60000000000L / millitempo);
        }
        return millitempo;
    }

    public int getTempo() {
        synchronized (lock) {
            int t = (pendingTempo > 0) ? pendingTempo : (seqFresh ? initTempo : tempo);
            if (device || division == 0 || t <= 0)
                return DEFAULT_TEMPO;
            return (int)((60000000000L + t / 2) / t);
        }
    }

    private void applyTempo(int newTempo) {
        if (division == 0 || newTempo <= 0)
            return;
        long nowUs = songSample * 1000000L / SAMPLE_RATE;
        long elapsed = (nowUs - anchorUs) * division;
        if (elapsed < 0)
            elapsed = 0;
        long ticks = elapsed / tempo;
        long rem = elapsed % tempo;
        anchorTick += ticks;
        anchorUs = nowUs - rem * newTempo / ((long)tempo * division);
        tempo = newTempo;
    }

    public int setPitch(int millisemitones) {
        if (millisemitones < MIN_PITCH)
            millisemitones = MIN_PITCH;
        else if (millisemitones > MAX_PITCH)
            millisemitones = MAX_PITCH;
        synchronized (lock) {
            pitch = millisemitones;
            if (synth != null)
                synth.setPitch(millisemitones);
        }
        return millisemitones;
    }

    public int getPitch() {
        return pitch;
    }

    public int getMaxPitch() {
        return MAX_PITCH;
    }

    public int getMinPitch() {
        return MIN_PITCH;
    }

    private void startThread() {
        thread = new Thread(this, null, 512);
        thread.setDaemon(true);
        thread.start();
    }

    public void run() {
        MidiSynth synth = this.synth;
        AudioTrack track = this.track;
        try {
            if (device)
                deviceLoop(synth, track);
            else
                playLoop(synth, track);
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

    private void deviceLoop(MidiSynth s, AudioTrack t) {
        final byte[] buf = new byte[BUF_SAMPLES * 2];

        while (true) {
            synchronized (lock) {
                while (running && !wake) {
                    try {
                        lock.wait();
                    }
                    catch (InterruptedException e) {
                    }
                }
                if (!running)
                    return;
                wake = false;
            }

            t.open();
            try {
                while (true) {
                    int active = s.render(buf, 0, buf.length);
                    t.write(buf, 0, buf.length);
                    synchronized (lock) {
                        if (!running)
                            return;
                        if (active == 0 && !wake)
                            break;
                        wake = false;
                    }
                }
            }
            finally {
                t.close();
            }
        }
    }

    private void playLoop(MidiSynth s, AudioTrack t) {
        final byte[] buf = new byte[BUF_SAMPLES * 2];
        boolean restart = false;
        int tr = -1;
        long evSample = -1;
        boolean evValid = false;

        while (true) {
            long seek;
            int newTempo;
            int r;
            synchronized (lock) {
                if (!running)
                    return;
                seek = seekUs;
                seekUs = -1;
                newTempo = pendingTempo;
                pendingTempo = -1;
                r = rate;
            }

            if (seek >= 0) {
                doSeek(s, seek);
                evValid = false;
            }
            else if (restart) {
                rewind(s);
                evValid = false;
            }
            restart = false;

            if (!evValid || (tr >= 0 && evSample <= songSample + GRANULE)) {
                while (true) {
                    if (!evValid) {
                        tr = nextTrack();
                        if (tr < 0)
                            break;
                        evSample = usToSample(tickToUs(trkTick[tr]));
                        evValid = true;
                    }
                    if (evSample > songSample + GRANULE)
                        break;
                    processEvent(tr, MODE_PLAY, s);
                    evValid = false;
                }
            }

            if (newTempo > 0) {
                applyTempo(newTempo);
                evValid = false;
                continue;
            }

            if (tr < 0) {
                boolean lastLoop;
                synchronized (lock) {
                    lastLoop = (loopsLeft == 1);
                }
                if (lastLoop)
                    renderTail(s, t, buf);

                synchronized (lock) {
                    postEvent(PlayerListener.END_OF_MEDIA, Long.valueOf(durationUs));
                    if (loopsLeft > 0)
                        loopsLeft--;
                    if (running && loopsLeft != 0) {
                        restart = true;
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

            long n = (r == NORMAL_RATE) ? (evSample - songSample) : (((evSample - songSample) * NORMAL_RATE + r - 1) / r);
            if (n > BUF_SAMPLES)
                n = BUF_SAMPLES;
            else if (n < 1)
                n = 1;
            int len = (int)n * 2;

            s.render(buf, 0, len);
            synchronized (lock) {
                if (r == NORMAL_RATE && songAcc == 0)
                    songSample += n;
                else {
                    songAcc += n * r;
                    songSample += songAcc / NORMAL_RATE;
                    songAcc %= NORMAL_RATE;
                }
            }
            t.write(buf, 0, len);
        }
    }

    private void renderTail(MidiSynth s, AudioTrack t, byte[] buf) {
        int rendered = 0;
        while (rendered < TAIL_SAMPLES) {
            synchronized (lock) {
                if (!running || seekUs >= 0)
                    return;
            }
            int active = s.render(buf, 0, buf.length);
            t.write(buf, 0, buf.length);
            rendered += buf.length >> 1;
            if (active == 0)
                return;
        }
    }

    private void doSeek(MidiSynth s, long us) {
        resetSynth(s);
        seqReset();
        int tr;
        while ((tr = nextTrack()) >= 0 && tickToUs(trkTick[tr]) < us)
            processEvent(tr, MODE_SEEK, s);
        synchronized (lock) {
            songSample = usToSample(us);
            songAcc = 0;
        }
    }

    private void rewind(MidiSynth s) {
        for (int ch = 0; ch < 16; ch++)
            sendMsg(s, 0xB0 | ch | (123 << 8));
        seqReset();
        synchronized (lock) {
            songSample = 0;
            songAcc = 0;
        }
    }

    private void waitForThread() {
        while (thread != null) {
            running = false;
            lock.notifyAll();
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

    private void releaseSynth() {
        if (synth != null) {
            synth.close();
            synth = null;
        }
    }

    private long currentTime() {
        if (device)
            return TIME_UNKNOWN;
        if (seekUs >= 0)
            return seekUs;
        long us = songSample * 1000000L / SAMPLE_RATE;
        return (us > durationUs) ? durationUs : us;
    }

    private static long usToSample(long us) {
        return (us * SAMPLE_RATE + 999999L) / 1000000L;
    }

    private long tickToUs(long tick) {
        if (division == 0)
            return tick * 100000000L / smpteRate;
        return anchorUs + (tick - anchorTick) * tempo / division;
    }

    private void parseHeader() throws MediaException {
        byte[] d = data;
        int base = 0;
        int limit = d.length;

        if (d.length >= 12 && checkTag(d, 0, "RIFF") && checkTag(d, 8, "RMID")) {
            long p = 12;
            base = -1;
            while (p + 8 <= d.length) {
                int pos = (int)p;
                long size = readU32LE(d, pos + 4);
                if (checkTag(d, pos, "data")) {
                    base = pos + 8;
                    long e = base + size;
                    limit = (e > d.length) ? d.length : (int)e;
                    break;
                }
                p += 8 + size + (size & 1);
            }
            if (base < 0)
                throw new MediaException("RMID data chunk not found");
        }

        if (limit - base < 14 || !checkTag(d, base, "MThd"))
            throw new MediaException("Not a MIDI file");
        long hdrLen = readU32(d, base + 4);
        if (hdrLen < 6 || hdrLen > limit - base - 8)
            throw new MediaException("Invalid MIDI header");
        int ntrks = readU16(d, base + 10);
        int div = (short)readU16(d, base + 12);

        if (div > 0) {
            division = div;
        }
        else if (div < 0) {
            int fps = -(div >> 8);
            int tpf = div & 0xFF;
            long fps100 = (fps == 29) ? 2997 : fps * 100L;
            if (fps100 <= 0 || tpf == 0)
                throw new MediaException("Invalid MIDI time division");
            division = 0;
            smpteRate = fps100 * tpf;
        }
        else
            throw new MediaException("Invalid MIDI time division");

        if (ntrks <= 0)
            throw new MediaException("MIDI file has no track");

        int[] start = new int[ntrks];
        int[] end = new int[ntrks];
        int count = 0;
        long p = base + 8 + hdrLen;
        while (count < ntrks && p + 8 <= limit) {
            int pos = (int)p;
            long size = readU32(d, pos + 4);
            long s = p + 8;
            long e = s + size;
            if (e > limit)
                e = limit;
            if (checkTag(d, pos, "MTrk")) {
                start[count] = (int)s;
                end[count] = (int)e;
                count++;
            }
            p = s + size;
        }
        if (count == 0)
            throw new MediaException("MIDI track chunk not found");

        trkCount = count;
        trkStart = start;
        trkEnd = end;
        trkPos = new int[count];
        trkStatus = new int[count];
        trkTick = new long[count];
    }

    private void scanDuration() {
        seqReset();
        long lastTick = 0;
        int tr;
        while ((tr = nextTrack()) >= 0) {
            lastTick = trkTick[tr];
            processEvent(tr, MODE_SCAN, null);
            if (lastTick == 0)
                initTempo = tempo;
        }
        durationUs = tickToUs(lastTick);
        seqReset();
    }

    private void seqReset() {
        for (int i = 0; i < trkCount; i++) {
            trkPos[i] = trkStart[i];
            trkStatus[i] = 0;
            trkTick[i] = 0;
            readDelta(i);
        }
        anchorTick = 0;
        anchorUs = 0;
        tempo = 500000;
        seqFresh = true;
    }

    private int nextTrack() {
        int best = -1;
        long bestTick = END;
        for (int i = 0; i < trkCount; i++) {
            if (trkTick[i] < bestTick) {
                bestTick = trkTick[i];
                best = i;
            }
        }
        return best;
    }

    private void endTrack(int t) {
        trkPos[t] = trkEnd[t];
        trkTick[t] = END;
    }

    private void readDelta(int t) {
        int v = readVarLen(t);
        if (v < 0)
            endTrack(t);
        else
            trkTick[t] += v;
    }

    private int readVarLen(int t) {
        byte[] d = data;
        int p = trkPos[t];
        int end = trkEnd[t];
        int v = 0;
        for (int i = 0; i < 4; i++) {
            if (p >= end)
                return -1;
            int b = d[p++] & 0xFF;
            v = (v << 7) | (b & 0x7F);
            if ((b & 0x80) == 0) {
                trkPos[t] = p;
                return v;
            }
        }
        return -1;
    }

    private void processEvent(int t, int mode, MidiSynth s) {
        byte[] d = data;
        int p = trkPos[t];
        int end = trkEnd[t];
        long tick = trkTick[t];
        if (mode != MODE_SCAN)
            seqFresh = false;
        if (p >= end) {
            endTrack(t);
            return;
        }

        int status = d[p] & 0xFF;
        if (status >= 0x80)
            p++;
        else {
            status = trkStatus[t];
            if (status == 0) {
                endTrack(t);
                return;
            }
        }

        if (status < 0xF0) {
            trkStatus[t] = status;
            int type = status & 0xF0;
            int len = (type == 0xC0 || type == 0xD0) ? 1 : 2;
            if (p + len > end) {
                endTrack(t);
                return;
            }
            int d1 = d[p] & 0x7F;
            int d2 = (len > 1) ? (d[p + 1] & 0x7F) : 0;
            p += len;
            if (mode == MODE_PLAY || (mode == MODE_SEEK && type != 0x80 && type != 0x90))
                sendMsg(s, status | (d1 << 8) | (d2 << 16));
        }
        else if (status == 0xF0 || status == 0xF7) {
            trkStatus[t] = 0;
            trkPos[t] = p;
            int len = readVarLen(t);
            p = trkPos[t];
            if (len < 0 || len > end - p) {
                endTrack(t);
                return;
            }
            p += len;
        }
        else if (status == 0xFF) {
            trkStatus[t] = 0;
            if (p >= end) {
                endTrack(t);
                return;
            }
            int type = d[p++] & 0xFF;
            trkPos[t] = p;
            int len = readVarLen(t);
            p = trkPos[t];
            if (len < 0 || len > end - p) {
                endTrack(t);
                return;
            }
            if (type == 0x2F) {
                endTrack(t);
                return;
            }
            if (type == 0x51 && len >= 3) {
                int newTempo = ((d[p] & 0xFF) << 16) | ((d[p + 1] & 0xFF) << 8) | (d[p + 2] & 0xFF);
                if (division != 0) {
                    anchorUs = tickToUs(tick);
                    anchorTick = tick;
                }
                tempo = (newTempo > 0) ? newTempo : 500000;
            }
            p += len;
        }
        else {
            endTrack(t);
            return;
        }

        trkPos[t] = p;
        readDelta(t);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        int initLen = in.available();
        if (initLen <= 16)
            initLen = 2048;
        byte[] buf = new byte[initLen];
        int n = 0;
        while (true) {
            if (n == buf.length) {
                byte[] b = new byte[buf.length + Math.max(2048, buf.length >> 1)];
                System.arraycopy(buf, 0, b, 0, n);
                buf = b;
            }
            int r = in.read(buf, n, buf.length - n);
            if (r < 0)
                break;
            n += r;
        }
        if (n == buf.length)
            return buf;
        byte[] out = new byte[n];
        System.arraycopy(buf, 0, out, 0, n);
        return out;
    }

    private static boolean checkTag(byte[] b, int off, String tag) {
        for (int i = 0; i < 4; i++) {
            if (b[off + i] != (byte)tag.charAt(i))
                return false;
        }
        return true;
    }

    private static int readU16(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    private static long readU32(byte[] b, int off) {
        return (((long)readU16(b, off)) << 16) | readU16(b, off + 2);
    }

    private static long readU32LE(byte[] b, int off) {
        return (b[off] & 0xFFL) | ((b[off + 1] & 0xFFL) << 8) | ((b[off + 2] & 0xFFL) << 16) | ((b[off + 3] & 0xFFL) << 24);
    }
}
