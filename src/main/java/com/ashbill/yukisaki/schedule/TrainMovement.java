package com.ashbill.yukisaki.schedule;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Per-train movement evidence. Only a confirmed crossing survives a reload. */
public final class TrainMovement {
    private static final String KEY = "yukisaki:last_moved";
    private long lastMoved = -1;
    private long lastSample = -1;
    private double net, rounding;

    public void sample(long tick, double requested, double actual) {
        if (tick < 0 || tick == lastSample) return;
        if (tick != lastSample + 1) net = rounding = 0;
        lastSample = tick;
        if (lastMoved > tick) lastMoved = -1;

        // A stopped train can still adjust its couplers. Never clip actual travel to
        // requested travel: unequal requests would bias a symmetric return trip.
        if (requested == 0 || actual == 0 || !Double.isFinite(requested) || !Double.isFinite(actual)) return;

        // Compensated addition keeps e.g. ten 0.1-block ticks from falling short.
        double step = actual - rounding;
        double sum = net + step;
        rounding = (sum - net) - step;
        net = sum;
        if (Math.abs(net) >= 1) {
            lastMoved = tick;
            net = rounding = 0;
        }
    }

    public void write(CompoundTag tag) {
        if (lastMoved >= 0) tag.putLong(KEY, lastMoved);
    }

    public void read(CompoundTag tag) {
        lastMoved = tag.contains(KEY, Tag.TAG_LONG) ? tag.getLong(KEY) : -1;
        lastSample = -1;
        net = rounding = 0;
    }
}
