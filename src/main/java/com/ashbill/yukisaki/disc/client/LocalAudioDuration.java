package com.ashbill.yukisaki.disc.client;

import com.github.tartaricacid.netmusic.soundlibs.javazoom.jl.decoder.Bitstream;
import com.github.tartaricacid.netmusic.soundlibs.javazoom.jl.decoder.Header;
import com.github.tartaricacid.netmusic.soundlibs.net.sourceforge.jaad.adts.ADTSDemultiplexer;
import me.lib720.caprica.vlcj.media.MediaParsedStatus;
import me.lib720.caprica.vlcj.media.ParseFlag;
import me.srrapero720.watermedia.api.player.PlayerAPI;

import java.io.BufferedInputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;

public final class LocalAudioDuration {
    static final int MAX_BYTES = 32 * 1024 * 1024;

    public static String preview(Path path) {
        try {
            var file = Files.readAttributes(path, BasicFileAttributes.class);
            if (!file.isRegularFile() || file.size() <= 0 || file.size() > MAX_BYTES) return "";
            String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
            double seconds = name.endsWith(".mp3") || name.endsWith(".aac")
                    ? frameDuration(path, name.endsWith(".aac")) : mediaDuration(path);
            return seconds > 0 ? Integer.toString((int) Math.ceil(seconds)) : "";
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError unavailable) {
            // The preview is optional, including on clients without WaterMedia.
        }
        return "";
    }

    private static double mediaDuration(Path path) throws Exception {
        if (!PlayerAPI.isReady()) return 0;
        var url = URI.create(path.toUri().toASCIIString()).toURL();
        var media = PlayerAPI.getFactorySoundOnly().media().newMedia(url);
        try {
            var parser = media.parsing();
            if (!parser.parse(1500, ParseFlag.PARSE_LOCAL)) return 0;
            for (int i = 0; i < 80 && parser.status() == null; i++) Thread.sleep(20);
            if (parser.status() != MediaParsedStatus.DONE || media.info().audioTracks().isEmpty()) return 0;
            return media.info().duration() / 1000d;
        } finally {
            media.release();
        }
    }

    // VLC reports no length for raw AAC and can estimate MP3 from the wrong bitrate.
    private static double frameDuration(Path path, boolean aac) throws Exception {
        try (var in = new BufferedInputStream(Files.newInputStream(path))) {
            if (aac) {
                var stream = new ADTSDemultiplexer(in);
                int frames = 0;
                while (in.available() > 0) {
                    stream.skipNextFrame();
                    frames++;
                }
                return frames * 1024d / stream.getSampleFrequency();
            }
            var stream = new Bitstream(in);
            var h = stream.readFrame();
            if (h == null || h.layer() != 3) return 0;
            int rate = h.frequency();
            int samples = h.version() == Header.MPEG1 ? 1152 : 576;
            int frames = 1;
            stream.closeFrame();
            while (stream.readFrame() != null) {
                frames++;
                stream.closeFrame();
            }
            return frames * (double) samples / rate;
        }
    }
}
