package com.ashbill.yukisaki.server.perf;

import com.moepus.serverwarashi.common.modules.performance.analyze.TicketPerfRuntime;
import net.minecraft.server.MinecraftServer;

// Loaded only on dedicated servers with the matching optional dependency.
record WarashiSampler(MinecraftServer server) implements PerfBatch.Sampler {
    public boolean start(int seconds) {
        return TicketPerfRuntime.start(server, seconds, null).started();
    }

    public boolean active() {
        return TicketPerfRuntime.isProfiling();
    }

    public PerfBatch.Result latest() {
        var snapshot = TicketPerfRuntime.currentDeliverySnapshot();
        var report = snapshot.report();
        return new PerfBatch.Result(report.reportId(), report.tickCount(), report.elapsedMillis(), snapshot);
    }
}
