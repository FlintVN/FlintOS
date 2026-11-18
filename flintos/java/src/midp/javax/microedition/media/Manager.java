package javax.microedition.media;

import java.io.InputStream;
import java.io.IOException;
import java.io.FileInputStream;
import java.io.PushbackInputStream;
import flint.midp.mmedia.WavPlayer;
import flint.midp.mmedia.MidiPlayer;
import flint.midp.midlet.MIDletSuite;

public final class Manager {
    public final static String TONE_DEVICE_LOCATOR = "device://tone";
    public final static String MIDI_DEVICE_LOCATOR = "device://midi";
    // private final static String RADIO_CAPTURE_LOCATOR = "capture://radio";
    private final static String PL_ERR = "Cannot create a Player for: ";
    private final static String REDIRECTED_MSG = " with exception message: ";

    private Manager() {

    }

    public static String[] getSupportedContentTypes(String protocol) {
        return new String[] { "audio/x-wav", "audio/midi" };
    }

    public static String[] getSupportedProtocols(String content_type) {
        return new String[0];
    }

    public static Player createPlayer(String locator) throws IOException, MediaException {
        if (locator == null)
            throw new IllegalArgumentException();

        String loc = locator.trim();
        String lower = loc.toLowerCase();

        if (lower.equals(MIDI_DEVICE_LOCATOR))
            return new MidiPlayer();

        PushbackInputStream is;
        if (lower.startsWith("file://"))
            is = new PushbackInputStream(new FileInputStream(loc.substring(7)), 12);
        else if (lower.startsWith("resource:"))
            is = new PushbackInputStream(MIDletSuite.getResourceAsStream(loc.substring(9)), 12);
        else
            throw new MediaException("Cannot create Player");

        byte[] magic = new byte[12];
        int n = 0;
        while (n < magic.length) {
            int r = is.read(magic, n, magic.length - n);
            if (r <= 0)
                break;
            n += r;
        }
        if (n > 0)
            is.unread(magic, 0, n);

        return createPlayer(is, guessContentType(magic, n));
    }

    public static Player createPlayer(InputStream stream, String type) throws IOException, MediaException {
        if (stream == null)
            throw new IllegalArgumentException();

        if (type == null)
            throw new MediaException(PL_ERR + "NULL content-type");

        switch (type.toLowerCase()) {
            case "audio/x-wav":
                return new WavPlayer(stream);
            case "audio/midi":
            case "audio/mid":
            case "audio/x-midi":
            case "audio/sp-midi":
                return new MidiPlayer(stream);
            default:
                throw new MediaException(PL_ERR + type);
        }
    }

    public static void playTone(int note, int duration, int volume) throws MediaException {
        if (note < 0 || note > 127 || duration <= 0)
            throw new IllegalArgumentException("bad param");
    }

    private static String guessContentType(byte[] magic, int len) throws IOException {
        if (checkTag(magic, len, 0, "RIFF")) {
            if (checkTag(magic, len, 8, "RMID"))
                return "audio/midi";
            return "audio/x-wav";
        }
        if (checkTag(magic, len, 0, "MThd"))
            return "audio/midi";
        return null;
    }

    private static boolean checkTag(byte[] b, int len, int off, String tag) {
        if (off + 4 > len)
            return false;
        for (int i = 0; i < 4; i++) {
            if (b[off + i] != (byte)tag.charAt(i))
                return false;
        }
        return true;
    }
}
