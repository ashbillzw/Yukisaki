package com.ashbill.yukisaki.schedule.music;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** One resolved track. A listener is notified only on entry, departure or replacement. */
final class DiscAudience<P> {
    static final int GRACE_MS = 10_000;
    static final int TAIL_MS = 2500;
    private final Map<P, Long> heard = new HashMap<>();
    private final long started;
    private final long duration;
    private boolean counted;

    DiscAudience(long started, int seconds) {
        this.started = started;
        this.duration = seconds * 1000L;
    }

    boolean finished(long now) {
        return now - started >= duration;
    }

    boolean tailFinished(long now) {
        return now - started >= duration + TAIL_MS;
    }

    void countOnce(Runnable recordPlay) {
        if (counted) return;
        counted = true;
        recordPlay.run();
    }

    void nearby(P listener, long now, BiConsumer<P, Long> start) {
        if (!finished(now) && heard.put(listener, now) == null)
            start.accept(listener, now - started);
    }

    void retire(long now, Consumer<P> stop) {
        heard.entrySet().removeIf(entry -> {
            if (now - entry.getValue() <= GRACE_MS) return false;
            stop.accept(entry.getKey());
            return true;
        });
    }

    void leave(P listener) {
        heard.remove(listener);
    }

    void clear(Consumer<P> stop) {
        heard.keySet().forEach(stop);
        heard.clear();
    }
}
