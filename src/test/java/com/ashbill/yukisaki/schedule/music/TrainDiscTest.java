package com.ashbill.yukisaki.schedule.music;

import static com.ashbill.yukisaki.schedule.music.DiscPlayback.Action.*;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.AudioStream;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import io.netty.buffer.Unpooled;

public final class TrainDiscTest {
    public static void main(String[] args) throws Exception {
        try {
            check();
        } finally {
            Util.shutdownExecutors();
        }
    }

    private static void check() throws Exception {
        checkSources();
        checkIntro();
        checkStreamRelease();
        var events = new ArrayList<String>();
        BiConsumer<String, Long> play = (who, ms) -> events.add(who + "+" + ms);
        var song = new DiscAudience<String>(1000, 60);
        song.nearby("a", 1000, play);
        song.nearby("a", 1000, play); // another carriage
        song.retire(10_000, events::add);
        song.nearby("a", 10_000, play); // no restart after nine seconds away
        song.nearby("b", 12_000, play);
        song.retire(20_001, events::add);
        song.nearby("a", 24_500, play);
        song.leave("b");
        song.nearby("b", 30_000, play);
        song.leave("a");
        song.clear(events::add);
        song.clear(events::add);
        song.nearby("c", 61_000, play);
        if (!events.equals(List.of("a+0", "b+11000", "a", "a+23500", "b+29000", "b")))
            throw new AssertionError(events);
        if (!song.finished(61_000) || song.finished(60_999)) throw new AssertionError();

        var listener = new DiscPlayback(60, true, 2000);
        expect(WAIT, listener.update(2000, false, false, false)); // carriage not loaded yet
        expect(OPEN, listener.update(3000, true, false, false));
        expect(MUTE, listener.update(4000, false, true, true));
        expect(FOLLOW, listener.update(8000, true, true, true));
        expect(RELEASE, listener.update(18000, false, true, true));
        expect(OPEN, listener.update(20000, true, false, false));
        expect(FOLLOW, listener.update(21000, true, true, true));
        expect(RELEASE, listener.update(22000, true, true, false)); // starved while stationary
        expect(WAIT, listener.update(22999, true, false, false));
        expect(OPEN, listener.update(23000, true, false, false));
        expect(MUTE, listener.update(24000, false, true, false));
        expect(RELEASE, listener.update(25000, true, true, false)); // lost channel while away
        expect(WAIT, listener.update(27999, true, false, false));
        expect(OPEN, listener.update(28000, true, false, false));
        expect(END, listener.update(32000, true, true, false));
        expect(END, new DiscPlayback(10, true, 0).update(9100, true, true, false));
        expect(END, new DiscPlayback(10, true, 0).update(10000, true, false, false));
        expect(END, new DiscPlayback(10, false, 0).update(500, false, true, true));

        // The decoded samples carry frame indices. Include time spent opening and buffering.
        var clock = new AtomicInteger();
        try (var audio = new DiscStream(pcm(), () -> clock.incrementAndGet() < 5 ? 25_000 : 30_125, () -> false)) {
            int expected = 30_125;
            for (int i = 0; i < 5; i++) {
                var bytes = audio.read(1000);
                while (bytes.hasRemaining()) {
                    if (bytes.getShort() != (short) expected++) throw new AssertionError("frame " + (expected - 1));
                }
            }
            if (expected != 32_500) throw new AssertionError(expected);
        }
        try (var audio = new DiscStream(pcm(), () -> 39_900, () -> false)) {
            if (audio.read(2000).remaining() != 200 || audio.read(2000) != null) throw new AssertionError();
        }
        try {
            new DiscStream(pcm(), () -> 42_000, () -> false);
            throw new AssertionError("expired track restarted");
        } catch (EOFException expected) {}
        try {
            new DiscStream(pcm(), () -> 5000, () -> true);
            throw new AssertionError("late decode not cancelled");
        } catch (CancellationException expected) {}
        System.out.println("Disc snapshots, audiences, re-entry, bounded recovery, seek, buffering, EOF and cancellation passed");
    }

    private static void checkIntro() throws Exception {
        var audience = new DiscAudience<String>(100, 1);
        var stopped = new ArrayList<String>();
        audience.nearby("first", 100, (who, time) -> {});
        audience.nearby("late", 1100, (who, time) -> { throw new AssertionError("late start"); });
        if (!audience.finished(1100) || audience.tailFinished(1500) || !audience.tailFinished(3600))
            throw new AssertionError("tail window");
        audience.clear(stopped::add);
        if (!stopped.equals(List.of("first"))) throw new AssertionError("missed stop");

        // A one-second announcement can finish at the server before the first local buffer arrives.
        for (int ready : new int[]{0, 150, 250, 1100}) {
            var listener = new DiscPlayback(1, true, 0);
            expect(WAIT, listener.update(0, false, false, false));
            expect(OPEN, listener.update(ready, true, false, false));
            var clock = new AtomicInteger(ready);
            byte[] markers = new byte[1730];
            markers[0] = 17;
            markers[1729] = 61;
            var pcm = new AudioInputStream(new ByteArrayInputStream(markers),
                    new AudioFormat(1000, 16, 1, true, false), 865);
            try (var clip = new DiscStream(pcm, () -> listener.position(clock.getAndSet(ready + 750)),
                    () -> listener.expired(clock.get()))) {
                var first = clip.read(1000);
                var last = clip.read(1000);
                if (first.get(0) != 17 || last.remaining() != 730 || last.get(last.limit() - 1) != 61
                        || clip.read(1000) != null) throw new AssertionError("truncated announcement");
            }
            expect(FOLLOW, listener.update(ready + 1615, true, true, true));
            expect(END, listener.update(ready + 1615, true, true, false));
        }
        var late = new DiscPlayback(10, true, 50);
        var away = new DiscPlayback(10, true, 0);
        away.missedStart();
        if (late.position(50) != 50 || away.position(250) != 250) throw new AssertionError("late join");
        var retry = new DiscPlayback(10, true, 0);
        expect(RELEASE, retry.update(300, true, true, false));
        if (retry.position(1300) != 1300) throw new AssertionError("restart on retry");
        expect(END, new DiscPlayback(1, true, 0).update(2100, true, false, false));
    }

    private static void checkStreamRelease() throws Exception {
        var stops = new AtomicInteger();
        for (int i = 0; i < 3; i++) {
            var failed = DiscStream.deliver(CompletableFuture.failedFuture(new java.io.IOException("404")),
                    () -> false, stops::incrementAndGet, Runnable::run);
            if (failed.join() != DiscStream.END || failed.join().read(1024) != null) throw new AssertionError();
        }
        if (stops.get() != 3) throw new AssertionError("failed attempts still live");

        var request = new CompletableFuture<AudioStream>();
        var cancelled = DiscStream.deliver(request, () -> false, stops::incrementAndGet, Runnable::run);
        cancelled.complete(DiscStream.END); // Eject before the decoder returns.
        var late = new DiscStream(pcm(), () -> 0, () -> false);
        request.complete(late);
        if (cancelled.join() != DiscStream.END || late.read(1024) != null) throw new AssertionError("late audio");

        try (var normal = new DiscStream(pcm(), () -> 0, () -> false)) {
            var channel = DiscStream.deliver(CompletableFuture.completedFuture(normal),
                    () -> false, stops::incrementAndGet, Runnable::run);
            if (channel.join() != normal || stops.get() != 4) throw new AssertionError("new playback lost");
        }
    }

    private static void checkSources() {
        var dim = new ResourceLocation("minecraft", "overworld");
        var block = new MusicBroadcast.Source(dim, new BlockPos(-5, 72, 808), 0);
        var maid = new MusicBroadcast.Source(dim, null, 177);
        for (var key : List.of(block, maid)) {
            var start = new MusicBroadcast.Cue(key, "https://example.invalid/track", "original", "录音", 240, 84_325);
            var stop = new MusicBroadcast.Cue(key, "", "", "", 0, 0);
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                start.write(buf);
                stop.write(buf);
                if (!start.equals(MusicBroadcast.Cue.read(buf)) || !stop.equals(MusicBroadcast.Cue.read(buf))
                        || buf.isReadable()) throw new AssertionError("cue framing: " + key);
            } finally {
                buf.release();
            }

            var out = new ArrayList<String>();
            var old = new DiscAudience<String>(0, 240);
            old.nearby("a", 0, (p, t) -> out.add("first"));
            old.retire(11_000, p -> out.add("retired"));
            old.clear(p -> out.add("late stop"));
            var next = new DiscAudience<String>(15_000, 180);
            next.nearby("b", 15_000, (p, t) -> out.add(p + t));
            next.nearby("a", 28_000, (p, t) -> out.add(p + t));
            next.nearby("a", 29_000, (p, t) -> out.add("duplicate"));
            next.leave("b");
            next.clear(p -> out.add("stop " + p));
            if (!out.equals(List.of("first", "retired", "b0", "a13000", "stop a"))) throw new AssertionError(out);
        }
    }

    private static void expect(DiscPlayback.Action expected, DiscPlayback.Action actual) {
        if (expected != actual) throw new AssertionError(expected + " vs " + actual);
    }

    private static AudioInputStream pcm() {
        var bytes = ByteBuffer.allocate(80_000);
        for (int i = 0; i < 40_000; i++) bytes.putShort((short) i);
        return new AudioInputStream(new ByteArrayInputStream(bytes.array()),
                new AudioFormat(1000, 16, 1, true, true), 40_000);
    }
}
