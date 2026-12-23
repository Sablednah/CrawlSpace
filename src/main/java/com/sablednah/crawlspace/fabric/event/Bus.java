package com.sablednah.crawlspace.fabric.event;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** One event's listeners, in the order they were added. As on NeoForge, nobody after the one who cancels hears of it. */
public final class Bus<E extends Event> {

    private final List<Consumer<E>> listeners = new ArrayList<>();

    /** Only while the mod is loading. */
    public void addListener(Consumer<E> listener) {
        listeners.add(listener);
    }

    public E post(E event) {
        for (Consumer<E> listener : listeners) {
            listener.accept(event);
            if (event.isCanceled()) {
                break;
            }
        }
        return event;
    }
}
