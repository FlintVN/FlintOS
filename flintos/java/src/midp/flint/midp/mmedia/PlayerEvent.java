package flint.midp.mmedia;

import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;

final class PlayerEvent implements Runnable {
    private static final class Item {
        Player player;
        PlayerListener[] listeners;
        String event;
        Object data;
        Item next;
    }

    private static PlayerEvent instance;

    private final Object lock = new Object();
    private Item head;
    private Item tail;

    private PlayerEvent() {

    }

    static void post(Player player, PlayerListener[] listeners, String event, Object data) {
        if (listeners == null || listeners.length == 0)
            return;
        PlayerEvent d = instance;
        if (d == null) {
            synchronized (PlayerEvent.class) {
                if (instance == null) {
                    instance = new PlayerEvent();
                    Thread t = new Thread(instance, null, 1024);
                    t.setDaemon(true);
                    t.start();
                }
                d = instance;
            }
        }
        Item item = new Item();
        item.player = player;
        item.listeners = listeners;
        item.event = event;
        item.data = data;
        synchronized (d.lock) {
            if (d.tail != null)
                d.tail.next = item;
            else
                d.head = item;
            d.tail = item;
            d.lock.notifyAll();
        }
    }

    public void run() {
        for (;;) {
            Item item;
            synchronized (lock) {
                while (head == null) {
                    try {
                        lock.wait();
                    }
                    catch (InterruptedException e) {

                    }
                }
                item = head;
                head = item.next;
                if (head == null)
                    tail = null;
            }
            for (int i = 0; i < item.listeners.length; i++) {
                try {
                    item.listeners[i].playerUpdate(item.player, item.event, item.data);
                }
                catch (Throwable t) {
                    if (!(t instanceof OutOfMemoryError))
                        t.printStackTrace();
                }
            }
        }
    }
}
