package com.ashbill.yukisaki.server.perf;

import com.google.gson.JsonParser;
import com.moepus.serverwarashi.common.modules.performance.analyze.TicketPerfRuntime;
import com.moepus.serverwarashi.common.modules.performance.report.PerfReportData;
import com.moepus.serverwarashi.common.modules.performance.report.PerfWorldHotspotIndex;
import com.moepus.serverwarashi.common.modules.performance.sampling.TickDetailKind;
import java.lang.management.ManagementFactory;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.GZIPInputStream;
import net.minecraft.resources.ResourceLocation;

public class PerfTest {
    static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    static final class Fake implements PerfBatch.Sampler {
        int starts;
        boolean active;
        public boolean start(int seconds) {
            check(seconds == 30 && !active);
            starts++;
            return active = true;
        }
        public boolean active() { return active; }
        public PerfBatch.Result latest() {
            String dim = "minecraft:overworld";
            var metric = new PerfReportData.Metric(1.2, 3, 50);
            var chunk = new PerfReportData.ChunkEntry(dim, -125, 128, 2, 3, List.of(), List.of(), metric);
            var report = new PerfReportData(starts, 53, 30000, 1700000000000L, 550, 29000, 1000,
                    PerfReportData.SamplingMetadata.notStarted(), 4, 8, 0, 0, List.of(chunk),
                    List.of(), List.of(), List.of());
            var entry = new PerfWorldHotspotIndex.Entry(PerfWorldHotspotIndex.Key.blockEntity(-1999, 67, 2058),
                    dim, -1999, 67, 2058, TickDetailKind.BLOCK, new ResourceLocation("create","brass_funnel"), 1, 10, 256);
            var snapshot = new TicketPerfRuntime.DeliverySnapshot(report,
                    new PerfWorldHotspotIndex(1, starts, 550, 1000000, List.of(entry)));
            return new PerfBatch.Result(starts, 550, 30000, snapshot);
        }
    }

    static void fill(TickHistory history, int windows) {
        for (long i = 1; i <= windows * 100L; i++)
            history.tick(i * 50_000_000, i % 100 == 0 ? 300_000_000 : 40_000_000, 3);
    }

    public static void main(String[] args) throws Exception {
        fill(new TickHistory(0), 500);
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().getId();
        long before = bean.getThreadAllocatedBytes(thread);
        var h = new TickHistory(0);
        long t = System.nanoTime();
        fill(h, 360);
        long elapsed = System.nanoTime() - t;
        long bytes = bean.getThreadAllocatedBytes(thread) - before;
        System.out.println("36000 simulated ticks including 360 heap/GC reads: ns=" + elapsed + ", allocated bytes=" + bytes);
        var first = h.snapshot().get(0);
        check(first.ticks() == 100 && first.over50() == 1 && first.over100() == 1 && first.over250() == 1);
        check(first.maxMs() == 300 && first.meanMs() == 42.6);
        h.tick(1805_000_000_000L, 50_000_000, 0);
        check(h.snapshot().size() == 360 && h.snapshot().get(0) != first && h.snapshot().get(359).over50() == 0);

        var root = Files.createTempDirectory(Path.of("build"), "perf-test-");
        var fake = new Fake();
        var batch = new PerfBatch(root, "2.1.1.3", fake, 3, 30);
        batch.begin(h);
        check(!batch.finished(h));
        try {
            new PerfBatch(root, "test", fake, 1, 30).begin(h);
            throw new AssertionError();
        } catch (IllegalStateException expected) { check(fake.starts == 1); }
        for (int i = 1; i <= 3; i++) {
            fake.active = false;
            check(!batch.finished(h));
            batch.flush();
            check(batch.finished(h) == (i == 3));
        }
        try (var files = Files.walk(root)) {
            var paths = files.filter(Files::isRegularFile).toList();
            check(paths.size() == 3);
            for (Path path : paths) {
                try (var in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(path)))) {
                    var export = JsonParser.parseReader(in).getAsJsonObject();
                    var snap = export.getAsJsonObject("snapshot");
                    check(snap.getAsJsonObject("report").get("reportId").getAsInt() == export.get("round").getAsInt());
                    check(export.getAsJsonArray("history").size() == 360);
                    check(snap.getAsJsonObject("hotspots").getAsJsonArray("entries").get(0).getAsJsonObject()
                            .get("detailId").getAsString().equals("create:brass_funnel"));
                }
            }
        }
        System.out.println("Fixture: " + root);
        var stale = new PerfBatch(root, "test", fake, 2, 30);
        stale.begin(h);
        fake.starts--;
        fake.active = false;
        try {
            stale.finished(h);
            throw new AssertionError();
        } catch (IllegalStateException expected) { check(expected.getMessage().contains("stale")); }
        var cancel = new PerfBatch(root, "test", fake, 3, 30);
        cancel.begin(h);
        cancel.cancelRemaining();
        check(fake.active && !cancel.finished(h));
        fake.active = false;
        check(!cancel.finished(h));
        cancel.flush();
        check(cancel.finished(h));
        var history = new PerfBatch(root, "absent", null, 0, 0);
        history.begin(h);
        history.flush();
        check(history.finished(h));
    }
}
