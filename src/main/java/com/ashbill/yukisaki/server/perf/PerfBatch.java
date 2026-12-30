package com.ashbill.yukisaki.server.perf;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.io.IOException;

final class PerfBatch {
    interface Sampler {
        boolean start(int seconds);
        boolean active();
        Result latest();
    }

    record Result(long id, long ticks, long elapsedMillis, Object snapshot) {}
    private final Path directory;
    private final int rounds, seconds;
    private final Sampler sampler;
    private final String version;
    private int round;
    private long previous;
    private CompletableFuture<Void> writer;
    private boolean cancelled;

    PerfBatch(Path root, String version, Sampler sampler, int rounds, int seconds) {
        directory = root.resolve(System.currentTimeMillis() + "-" + UUID.randomUUID());
        this.version = version;
        this.sampler = sampler;
        this.rounds = rounds;
        this.seconds = seconds;
    }

    String summary() {
        return directory + " round=" + round + "/" + rounds;
    }

    String status() {
        return summary() + (writer == null ? " sampling" : " saving");
    }

    void begin(TickHistory history) {
        if (sampler == null) {
            save(history, null);
            return;
        }
        if (sampler.active()) throw new IllegalStateException("ServerWarashi busy");
        previous = sampler.latest().id();
        startRound();
    }

    private void startRound() {
        if (!sampler.start(seconds)) throw new IllegalStateException("ServerWarashi busy");
        round++;
    }

    private void save(TickHistory history, Object snapshot) {
        var export = new PerfFiles.Export(1, version, System.currentTimeMillis(), round, rounds, seconds,
                history.snapshot(), snapshot);
        Path file = directory.resolve(round == 0 ? "history.json.gz" : "round-" + round + ".json.gz");
        writer = CompletableFuture.runAsync(() -> {
            try {
                PerfFiles.write(file, export);
            } catch (IOException ex) {
                throw new CompletionException(ex);
            }
        });
    }

    // Never stop a player's sampler. Cancel only the remaining iterations of this batch.
    void cancelRemaining() {
        cancelled = true;
    }

    boolean finished(TickHistory history) {
        if (writer != null) {
            if (!writer.isDone()) return false;
            writer.join();
            if (cancelled || round == rounds) return true;
            if (sampler.active() || sampler.latest().id() != previous)
                throw new IllegalStateException("Another ServerWarashi session intervened");
            writer = null;
            startRound();
        } else if (!sampler.active()) {
            var result = sampler.latest();
            if (result.ticks() == 0 || result.id() == previous)
                throw new IllegalStateException("Missing or stale ServerWarashi report");
            previous = result.id();
            if (result.elapsedMillis() + 100 < seconds * 1000L) cancelled = true;
            save(history, result.snapshot());
        }
        return false;
    }

    void flush() {
        if (writer != null) writer.join();
    }
}
