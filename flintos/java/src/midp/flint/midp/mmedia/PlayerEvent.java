package flint.midp.mmedia;

import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;

import flint.midp.events.Event;
import flint.midp.events.EventListener;
import flint.midp.events.EventQueue;
import flint.midp.events.EventTypes;

final class PlayerEvent extends Event implements EventListener {
    private static volatile PlayerEvent listener;

    private final Player player;
    private final PlayerListener[] listeners;
    private final String event;
    private final Object data;

    private PlayerEvent() {
        super(0);
        this.player = null;
        this.listeners = null;
        this.event = null;
        this.data = null;
    }

    private PlayerEvent(Player player, PlayerListener[] listeners, String event, Object data) {
        super(EventTypes.MMAPI_EVENT);
        this.player = player;
        this.listeners = listeners;
        this.event = event;
        this.data = data;
    }

    static void post(Player player, PlayerListener[] listeners, String event, Object data) {
        if (listeners == null || listeners.length == 0)
            return;
        EventQueue eq = EventQueue.getEventQueue();
        if (listener == null) {
            synchronized (PlayerEvent.class) {
                if (listener == null) {
                    PlayerEvent l = new PlayerEvent();
                    eq.registerEventListener(EventTypes.MMAPI_EVENT, l);
                    listener = l;
                }
            }
        }
        eq.post(new PlayerEvent(player, listeners, event, data));
    }

    public boolean preprocess(Event event, Event waitingEvent) {
        return true;
    }

    public void process(Event event) {
        PlayerEvent pe = (PlayerEvent)event;
        for (int i = 0; i < pe.listeners.length; i++) {
            try {
                pe.listeners[i].playerUpdate(pe.player, pe.event, pe.data);
            }
            catch (Throwable t) {
                if (!(t instanceof OutOfMemoryError))
                    t.printStackTrace();
            }
        }
    }
}
