package com.ashbill.yukisaki.server.perf;

import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class TickHistory {
    record Window(long endMillis, long elapsedMillis, int ticks, double meanMs, double maxMs,
                  int over50, int over100, int over250, int players, long heapBytes, long gcCount, long gcMillis) {}

    private final ArrayDeque<Window> history = new ArrayDeque<>(360);
    private final List<java.lang.management.GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
    private long start, total, max, gcCount, gcTime;
    private int ticks, over50, over100, over250;

    TickHistory(long now) {
        start = now;
        gcCount = collections();
        gcTime = collectionTime();
    }

    private long collections() {
        long n = 0;
        for (var bean : collectors) n += Math.max(0, bean.getCollectionCount());
        return n;
    }

    private long collectionTime() {
        long n = 0;
        for (var bean : collectors) n += Math.max(0, bean.getCollectionTime());
        return n;
    }

    void tick(long now, long nanos, int players) {
        total += nanos;
        ticks++;
        max = Math.max(max, nanos);
        if (nanos > 50_000_000) over50++;
        if (nanos > 100_000_000) over100++;
        if (nanos > 250_000_000) over250++;
        if (now - start < 5_000_000_000L) return;
        if (history.size() == 360) history.removeFirst();
        Runtime runtime = Runtime.getRuntime();
        long count = collections(), time = collectionTime();
        history.addLast(new Window(System.currentTimeMillis(), TimeUnit.NANOSECONDS.toMillis(now - start),
                ticks, total / (ticks * 1e6), max / 1e6, over50, over100, over250, players,
                runtime.totalMemory() - runtime.freeMemory(), count - gcCount, time - gcTime));
        start = now;
        gcCount = count;
        gcTime = time;
        total = max = ticks = over50 = over100 = over250 = 0;
    }

    List<Window> snapshot() {
        return List.copyOf(history);
    }
}
