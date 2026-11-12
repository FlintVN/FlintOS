package com.sun.midp.events;

public class NativeEvent extends Event {
    flint.system.NativeEvent systemEvent;

    NativeEvent() {
        super(0);
        systemEvent = new flint.system.NativeEvent();
    }

    public int getData(int index) {
        return systemEvent.getData(index);
    }
}
