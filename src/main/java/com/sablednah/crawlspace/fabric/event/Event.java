package com.sablednah.crawlspace.fabric.event;

/**
 * FABRIC LINES ONLY. The base of this package's events.
 *
 * <p>These classes are named and shaped like NeoForge's, holding only what CrawlSpace's handlers read, so a
 * handler's body is the same source on every loader and a feature ports with {@code scripts/port26/fixfabric.py}.
 * They are fired by {@link com.sablednah.crawlspace.fabric.FabricEvents}, from Fabric API's callbacks where there
 * is one at the same moment and from a mixin where there is not.</p>
 */
public abstract class Event {

    private boolean canceled;

    public boolean isCanceled() {
        return canceled;
    }

    public void setCanceled(boolean canceled) {
        this.canceled = canceled;
    }
}
