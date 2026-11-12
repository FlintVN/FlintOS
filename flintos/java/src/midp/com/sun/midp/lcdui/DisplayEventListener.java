package com.sun.midp.lcdui;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import com.sun.midp.events.Event;
import com.sun.midp.events.EventTypes;
import com.sun.midp.events.EventQueue;
import com.sun.midp.events.EventListener;
import com.sun.midp.events.NativeEvent;

public class DisplayEventListener implements EventListener {
    private Display display;

    public DisplayEventListener(EventQueue eventQueue, Display display) {
        this.display = display;

        eventQueue.registerEventListener(EventTypes.KEY_EVENT, this);
        eventQueue.registerEventListener(EventTypes.PEN_EVENT, this);
        eventQueue.registerEventListener(EventTypes.FOREGROUND_NOTIFY_EVENT, this);
        eventQueue.registerEventListener(EventTypes.BACKGROUND_NOTIFY_EVENT, this);
    }

    public boolean preprocess(Event event, Event waitingEvent) {
        return true;
    }

    public void process(Event event) {
        NativeEvent nativeEvent = (NativeEvent)event;

        switch (event.getType()) {
            case EventTypes.KEY_EVENT: {
                int keyCode = toMidpKey(nativeEvent.getData(1));
                if (keyCode != 0)
                    display.handleKeyEvent(nativeEvent.getData(0), keyCode);
                break;
            }
            case EventTypes.PEN_EVENT:
                display.handlePointerEvent(nativeEvent.getData(0), nativeEvent.getData(1), nativeEvent.getData(2));
                break;
            case EventTypes.FOREGROUND_NOTIFY_EVENT:
                display.handleDisplayForegroundNotifyEvent();
                break;
            case EventTypes.BACKGROUND_NOTIFY_EVENT:
                display.handleDisplayBackgroundNotifyEvent();
                break;
        }
    }

    private static int toMidpKey(int key) {
        if (key >= 7 && key <= 16)              /* KEYCODE_0 .. KEYCODE_9 */
            return Canvas.KEY_NUM0 + (key - 7);
        switch (key) {
            case 17: return Canvas.KEY_STAR;
            case 18: return Canvas.KEY_POUND;
            /* D-pad follows the native KeyConverter mapping, so getGameAction() works */
            case 19: return Canvas.KEY_NUM2;    /* DPAD_UP */
            case 20: return Canvas.KEY_NUM8;    /* DPAD_DOWN */
            case 21: return Canvas.KEY_NUM4;    /* DPAD_LEFT */
            case 22: return Canvas.KEY_NUM6;    /* DPAD_RIGHT */
            case 23: return Canvas.KEY_NUM5;    /* DPAD_CENTER */
            default: return 0;
        }
    }
}
