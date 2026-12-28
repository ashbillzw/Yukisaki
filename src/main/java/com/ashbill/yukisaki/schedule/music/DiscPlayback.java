package com.ashbill.yukisaki.schedule.music;

/** Listener state for a single train cue. All times are offsets into the track. */
final class DiscPlayback {
    enum Action { WAIT, OPEN, FOLLOW, MUTE, RELEASE, END }

    private final long duration;
    private final boolean synced;
    private long lastHeard;
    private long retryAt;
    private int retries;

    DiscPlayback(int seconds, boolean synced) {
        this.duration = seconds * 1000L;
        this.synced = synced;
    }

    Action update(long elapsed, boolean audible, boolean hasSound, boolean active) {
        if (elapsed >= duration + 2500) return Action.END;
        if (!audible) {
            if (!synced || elapsed >= duration) return Action.END;
            if (!hasSound) return Action.WAIT;
            return elapsed - lastHeard < DiscAudience.GRACE_MS ? Action.MUTE : Action.RELEASE;
        }
        lastHeard = elapsed;
        if (!hasSound) {
            if (elapsed >= duration) return Action.END;
            return elapsed < retryAt ? Action.WAIT : Action.OPEN;
        }
        if (active) return Action.FOLLOW;
        // The engine can release a starved channel without stopping the Java sound.
        // Never replay the tail, or keep reopening a broken URL every tick.
        long delay = retries == 0 ? 1000 : 3000;
        if (!synced || retries >= 2 || elapsed + delay + 1000 >= duration) return Action.END;
        retries++;
        retryAt = elapsed + delay;
        return Action.RELEASE;
    }
}
