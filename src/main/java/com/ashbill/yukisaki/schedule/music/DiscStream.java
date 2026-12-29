package com.ashbill.yukisaki.schedule.music;

import com.github.tartaricacid.netmusic.client.api.AudioStreamHandlerManager;
import com.github.tartaricacid.netmusic.config.GeneralConfig;
import com.github.tartaricacid.netmusic.util.BigMegaphoneUtil;
import java.io.EOFException;
import java.io.IOException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import org.apache.commons.io.IOUtils;

/** Late join for finite tracks. Skip decoded frames, never guess a compressed byte offset. */
final class DiscStream implements AudioStream {
    private final AudioInputStream pcm;
    private final int blockSize;
    private final ArrayBlockingQueue<ByteBuffer> ready = new ArrayBlockingQueue<>(6);
    private final AtomicBoolean filling = new AtomicBoolean();
    private volatile boolean done;
    private volatile IOException failure;

    // SoundEngine allocates a channel before getStream, but only attaches successful results.
    // An empty stream lets OpenAL leave INITIAL and release the channel without playing audio.
    static final AudioStream END = new AudioStream() {
        private final AudioFormat format = new AudioFormat(44100, 16, 1, true, false);
        @Override public AudioFormat getFormat() { return format; }
        @Override public ByteBuffer read(int size) { return null; }
        @Override public void close() {}
    };

    static CompletableFuture<AudioStream> play(AbstractTickableSoundInstance instance, Runnable stop,
            URL url, LongSupplier elapsed, BooleanSupplier cancelled, Supplier<CompletableFuture<AudioStream>> original) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        boolean join = elapsed.getAsLong() > 100 && !BigMegaphoneUtil.isValidStreamUrl(url.toString());
        CompletableFuture<AudioStream> input = join
                ? CompletableFuture.supplyAsync(() -> open(url, GeneralConfig.ENABLE_STEREO.get() ? 1 : 2,
                        elapsed, cancelled), Util.ioPool()) : original.get();
        return deliver(input, () -> cancelled.getAsBoolean() || instance.isStopped() || mc.level != level
                || !mc.getSoundManager().isActive(instance), stop, mc);
    }

    static CompletableFuture<AudioStream> deliver(CompletableFuture<AudioStream> input,
            BooleanSupplier cancelled, Runnable stop, Executor executor) {
        var channel = new CompletableFuture<AudioStream>();
        input.whenCompleteAsync((audio, error) -> {
            if (error == null && audio != null && !cancelled.getAsBoolean() && channel.complete(audio)) return;
            channel.complete(END);
            stop.run();
            IOUtils.closeQuietly(audio);
        }, executor);
        return channel;
    }

    static DiscStream open(URL url, int channels, LongSupplier position, BooleanSupplier cancelled) {
        AudioInputStream stream = null;
        try {
            if (cancelled.getAsBoolean()) throw new CancellationException();
            stream = AudioStreamHandlerManager.handle(url);
            // Same two conversion stages and channel policy as NetMusicAudioStream.
            AudioFormat source = stream.getFormat();
            float rate = source.getSampleRate();
            int bits = source.getSampleSizeInBits() < 0 ? 16 : source.getSampleSizeInBits();
            stream = AudioSystem.getAudioInputStream(new AudioFormat(rate, bits, source.getChannels(), true, false), stream);
            stream = AudioSystem.getAudioInputStream(new AudioFormat(rate, 16, channels, true, false), stream);
            return new DiscStream(stream, position, cancelled);
        } catch (Exception e) {
            IOUtils.closeQuietly(stream);
            throw new CompletionException(e);
        }
    }

    DiscStream(AudioInputStream pcm, LongSupplier position, BooleanSupplier cancelled) throws IOException {
        this.pcm = pcm;
        AudioFormat format = pcm.getFormat();
        int frame = format.getFrameSize();
        double rate = format.getFrameRate();
        if (frame <= 0 || frame > 4 || !(rate >= 1 && rate <= 384000)) throw new IOException("Invalid disc format");
        blockSize = (int) rate * frame;
        // Keep a short lead. Recheck the clock after buffering, including on slow connections.
        byte[] scratch = new byte[blockSize];
        long skipped = 0;
        while (true) {
            if (cancelled.getAsBoolean()) throw new CancellationException();
            long remaining = (long) (position.getAsLong() * rate / 1000) * frame - skipped;
            if (remaining <= 0 && (ready.size() >= 5 || done)) break;
            if (ready.isEmpty() && remaining >= blockSize && !done) {
                int read = pcm.readNBytes(scratch, 0, blockSize);
                if (read < blockSize) throw new EOFException("Disc ended before join");
                skipped += read;
            } else if (remaining > 0 && !ready.isEmpty()) {
                ByteBuffer head = ready.element();
                int bytes = (int) Math.min(remaining, head.remaining());
                head.position(head.position() + bytes);
                skipped += bytes;
                if (!head.hasRemaining()) ready.remove();
            } else if (done) {
                throw new EOFException("Disc ended before join");
            } else {
                readBlock(scratch);
            }
        }
        if (ready.isEmpty()) throw new EOFException("Disc already ended");
    }

    private void readBlock(byte[] buffer) throws IOException {
        int count = pcm.readNBytes(buffer, 0, buffer.length);
        if (count > 0 && !done) ready.add(ByteBuffer.allocateDirect(count).put(buffer, 0, count).flip());
        if (count < buffer.length) done = true;
    }

    @Override public AudioFormat getFormat() { return pcm.getFormat(); }

    @Override
    public ByteBuffer read(int size) throws IOException {
        if (failure != null) throw failure;
        ByteBuffer head = ready.peek();
        if (head != null) {
            if (head.remaining() <= size) ready.poll();
            else {
                var part = head.slice(head.position(), size);
                head.position(head.position() + size);
                head = part;
            }
        }
        if (!done && filling.compareAndSet(false, true)) {
            Util.ioPool().execute(() -> {
                try {
                    byte[] buffer = new byte[blockSize];
                    while (!done && ready.remainingCapacity() > 0) readBlock(buffer);
                } catch (IOException | RuntimeException e) {
                    failure = new IOException("Disc stream interrupted", e);
                    done = true;
                } finally {
                    filling.set(false);
                }
            });
        }
        return head;
    }

    @Override
    public void close() throws IOException {
        done = true;
        ready.clear();
        pcm.close();
    }
}
