package com.ashbill.yukisaki.schedule.music;

/** One listener and one cue. Keep the server clock running even while waiting for a source. */
final class DiscPlayback {
    enum Action { WAIT, OPEN, FOLLOW, MUTE, RELEASE, END }

    private final long duration;
    private final boolean synced;
    // Net Music clears the block about 2450 ms after the advertised end. Leave room for
    // the last audio buffer and a client tick, even on a one-second announcement.
    private static final long START_WINDOW_MS = 2000;
    private volatile boolean initial;
    private long lastHeard;
    private long retryAt;
    private int retries;

    DiscPlayback(int seconds, boolean synced, long reported) {
        this.duration = seconds * 1000L;
        this.synced = synced;
        initial = reported == 0;
    }

    // An unknown position is not evidence that the listener was out of range.
    void missedStart() {
        initial = false;
    }

    long position(long elapsed) {
        return initial && elapsed <= START_WINDOW_MS ? 0 : elapsed;
    }

    boolean expired(long elapsed) {
        return position(elapsed) >= duration;
    }

    Action update(long elapsed, boolean audible, boolean hasSound, boolean active) {
        if (elapsed >= duration + DiscAudience.TAIL_MS) return Action.END;
        if (!audible) {
            if (hasSound) initial = false;
            if ((!synced && !initial) || expired(elapsed)) return Action.END;
            if (!hasSound) return Action.WAIT;
            return elapsed - lastHeard < DiscAudience.GRACE_MS ? Action.MUTE : Action.RELEASE;
        }
        lastHeard = elapsed;
        if (!hasSound) {
            if (expired(elapsed)) return Action.END;
            return elapsed < retryAt ? Action.WAIT : Action.OPEN;
        }
        if (active) return Action.FOLLOW;
        initial = false;
        // The engine can release a starved channel without stopping the Java sound.
        // Never replay the tail, or keep reopening a broken URL every tick.
        long delay = retries == 0 ? 1000 : 3000;
        if (!synced || retries >= 2 || elapsed + delay + 1000 >= duration) return Action.END;
        retries++;
        retryAt = elapsed + delay;
        return Action.RELEASE;
    }
}
