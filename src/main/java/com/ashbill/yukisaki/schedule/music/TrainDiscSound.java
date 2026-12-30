package com.ashbill.yukisaki.schedule.music;

import com.ashbill.yukisaki.compat.vvvf.TrainSoundPoint;
import com.github.tartaricacid.netmusic.client.audio.NetMusicSound;
import com.simibubi.create.CreateClient;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

final class TrainDiscSound extends NetMusicSound {
    private static final Map<UUID, Session> sessions = new HashMap<>();
    private final Session session;
    private volatile boolean cancelled;
    private CompletableFuture<AudioStream> opening;

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(TrainDiscSound::clientTick);
    }

    static void stop(UUID trainId) {
        var old = sessions.remove(trainId);
        if (old != null) old.close();
    }

    static void play(TrainDiscPacket packet, long elapsed, boolean synced) {
        stop(packet.trainId());
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        try {
            var session = new Session(packet, mc, elapsed, synced, URI.create(packet.url()).toURL());
            sessions.put(packet.trainId(), session);
            if (!session.update(mc)) stop(packet.trainId());
        } catch (MalformedURLException invalid) {
            // Do not retry a malformed cue.
        }
    }

    private static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || sessions.isEmpty()) return;
        var mc = Minecraft.getInstance();
        sessions.values().removeIf(session -> {
            if (session.update(mc)) return false;
            session.close();
            return true;
        });
    }

    // Retain the cue even when the carriage has not arrived on this client yet.
    private static final class Session {
        final TrainDiscPacket song;
        final ClientLevel level;
        final URL url;
        final DiscPlayback playback;
        final long start;
        volatile long elapsed;
        TrainDiscSound sound;
        boolean announced;

        Session(TrainDiscPacket song, Minecraft mc, long elapsed, boolean synced, URL url) {
            this.song = song;
            this.level = mc.level;
            this.url = url;
            this.playback = new DiscPlayback(song.seconds(), synced, elapsed);
            this.start = clock(mc) - elapsed;
        }

        private long clock(Minecraft mc) {
            return mc.isLocalServer() ? level.getGameTime() * 50L : Util.getMillis();
        }

        boolean update(Minecraft mc) {
            if (mc.level != level) return false;
            elapsed = Math.max(elapsed, clock(mc) - start);
            var train = CreateClient.RAILWAYS.trains.get(song.trainId());
            var point = train == null || train.invalid ? null : TrainSoundPoint.get(train);
            boolean enabled = mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0
                    && mc.options.getSoundSourceVolume(SoundSource.RECORDS) > 0;
            boolean near = point != null && point.distance() <= TrainDiscPacket.RANGE;
            if (!enabled || (point != null && !near)) playback.missedStart();
            boolean audible = enabled && near;
            var manager = mc.getSoundManager();
            boolean active = sound != null && !sound.isStopped() && manager.isActive(sound);
            switch (playback.update(elapsed, audible, sound != null, active)) {
                case END -> { return false; }
                case WAIT -> {}
                case MUTE -> sound.volume = 0;
                case RELEASE -> close();
                case FOLLOW -> sound.moveTo(point);
                case OPEN -> {
                    sound = new TrainDiscSound(this, point);
                    manager.play(sound);
                    if (!announced) mc.gui.setNowPlaying(Component.literal(song.name()));
                    announced = true;
                }
            }
            return true;
        }

        void close() {
            if (sound != null) {
                sound.cancelled = true;
                sound.stop();
                if (sound.opening != null) sound.opening.complete(DiscStream.END);
                Minecraft.getInstance().getSoundManager().stop(sound);
                sound = null;
            }
        }
    }

    private TrainDiscSound(Session session, TrainSoundPoint source) {
        super(BlockPos.containing(source.location()), session.url, session.song.seconds(), null);
        this.session = session;
        moveTo(source);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean loop) {
        opening = DiscStream.play(this, this::stop, session.url, () -> session.playback.position(session.elapsed),
                () -> cancelled || session.playback.expired(session.elapsed),
                () -> super.getStream(buffers, sound, loop));
        return opening;
    }

    // The session follows the nearest carriage each client tick. Never run the block player's tick.
    @Override public void tick() {}

    private void moveTo(TrainSoundPoint source) {
        volume = 4;
        x = source.location().x;
        y = source.location().y;
        z = source.location().z;
    }
}
