package com.ashbill.yukisaki.schedule.music;

import com.ashbill.yukisaki.mixin.music.SoundClock;
import com.github.tartaricacid.netmusic.NetMusic;
import com.github.tartaricacid.netmusic.api.lyric.LyricParser;
import com.github.tartaricacid.netmusic.api.lyric.LyricRecord;
import com.github.tartaricacid.netmusic.client.audio.NetMusicSound;
import com.github.tartaricacid.netmusic.compat.tlm.backpack.MusicPlayerBackpack;
import com.github.tartaricacid.netmusic.compat.tlm.client.audio.MaidNetMusicSound;
import com.github.tartaricacid.netmusic.config.GeneralConfig;
import com.github.tartaricacid.netmusic.tileentity.TileEntityMusicPlayer;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import static com.ashbill.yukisaki.schedule.music.MusicBroadcast.*;

final class MusicListener {
    private static final Map<Source, MusicListener> listeners = new HashMap<>();
    private static final Pattern LYRIC_ID = Pattern.compile("\\?id=(\\d+)\\.mp3$");
    private final ClientLevel level;
    private final Cue cue;
    private final URL url;
    private final long start;
    private final DiscPlayback playback;
    private volatile AbstractTickableSoundInstance sound;
    private volatile long elapsed;
    private CompletableFuture<AudioStream> opening;
    private long checkAt;
    private boolean announced;
    private CompletableFuture<LyricRecord> lyrics;
    private TileEntityMusicPlayer block;
    private EntityMaid maid;

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(MusicListener::tick);
    }

    static void receive(Cue cue) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(cue.source().dimension())) return;
        MusicListener previous = listeners.remove(cue.source());
        if (previous != null) previous.close();
        if (!TrainDiscPacket.networkTrack(cue.url()) || cue.elapsed() < 0 || cue.elapsed() >= cue.seconds() * 1000L) return;
        try {
            var listener = new MusicListener(mc, cue, URI.create(cue.url()).toURL());
            listeners.put(cue.source(), listener);
            listener.update(mc);
        } catch (IOException malformed) {
            // Never treat an invalid or local URL as a new playback.
        }
    }

    private MusicListener(Minecraft mc, Cue cue, URL url) {
        this.level = mc.level;
        this.cue = cue;
        this.url = url;
        this.start = clock(mc) - cue.elapsed();
        this.playback = new DiscPlayback(cue.seconds(), true, cue.elapsed());
    }

    private long clock(Minecraft mc) {
        return mc.isLocalServer() ? level.getGameTime() * 50L : Util.getMillis();
    }

    private static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || listeners.isEmpty()) return;
        var mc = Minecraft.getInstance();
        listeners.values().removeIf(listener -> {
            if (listener.update(mc)) return false;
            listener.close();
            return true;
        });
    }

    private boolean update(Minecraft mc) {
        if (level != mc.level) return false;
        elapsed = Math.max(elapsed, clock(mc) - start);
        if (elapsed < checkAt) return true;
        checkAt = elapsed + (sound == null ? 250 : 1000);
        // A cue can arrive before the block update or entity spawn.
        Vec3 position = locate();
        Vec3 source = position == null && cue.source().block() != null ? Vec3.atCenterOf(cue.source().block()) : position;
        boolean enabled = mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0
                && mc.options.getSoundSourceVolume(SoundSource.RECORDS) > 0;
        boolean located = source != null && mc.cameraEntity != null;
        boolean near = located && mc.cameraEntity.getEyePosition().distanceToSqr(source) <= 64 * 64;
        if (!enabled || (located && !near)) playback.missedStart();
        boolean audible = enabled && near && position != null;
        boolean active = sound != null && !sound.isStopped() && mc.getSoundManager().isActive(sound);
        switch (playback.update(elapsed, audible, sound != null, active)) {
            case END -> { return false; }
            case RELEASE -> close();
            case OPEN -> open(mc);
            // Original positional sounds already attenuate to silence outside 64 blocks.
            case MUTE, WAIT, FOLLOW -> {}
        }
        return true;
    }

    private Vec3 locate() {
        Source key = cue.source();
        if (key.block() != null) {
            if (!(level.getBlockEntity(key.block()) instanceof TileEntityMusicPlayer p) || !p.isPlay()) return null;
            block = p;
            return Vec3.atCenterOf(key.block());
        }
        if (!(level.getEntity(key.maidId()) instanceof EntityMaid m)
                || !m.isAlive() || !(m.getMaidBackpackType() instanceof MusicPlayerBackpack)) return null;
        maid = m;
        return m.position();
    }

    private void open(Minecraft mc) {
        if (block != null) {
            if (lyrics == null) lyrics = loadLyrics();
            if (!lyrics.isDone()) return;
            sound = new NetMusicSound(cue.source().block(), url, cue.seconds(), lyrics.getNow(null)) {
                @Override public void tick() {
                    // Upstream emits notes before checking the block and the playback flag.
                    if (block.isRemoved() || !block.isPlay()) {
                        stop();
                        return;
                    }
                    if (playing(this)) super.tick();
                }

                @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound s, boolean loop) {
                    return stream(this, this::stop, () -> super.getStream(buffers, s, loop));
                }
            };
        } else {
            sound = new MaidNetMusicSound(maid, url, cue.seconds()) {
                @Override public void tick() {
                    if (playing(this)) super.tick();
                }

                @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound s, boolean loop) {
                    return stream(this, this::stop, () -> super.getStream(buffers, s, loop));
                }
            };
        }
        mc.getSoundManager().play(sound);
        if (!announced) mc.gui.setNowPlaying(Component.literal(cue.title()));
        announced = true;
    }

    // Preserve the block player's optional upstream lyrics; maid bubbles are handled on the server.
    private CompletableFuture<LyricRecord> loadLyrics() {
        var id = LYRIC_ID.matcher(cue.original());
        if (!GeneralConfig.ENABLE_PLAYER_LYRICS.get() || !cue.original().startsWith("https://music.163.com/") || !id.find())
            return CompletableFuture.completedFuture(null);
        return CompletableFuture.supplyAsync(() -> {
            try {
                return LyricParser.parseLyric(NetMusic.NET_EASE_WEB_API.lyric(Long.parseLong(id.group(1))), cue.title());
            } catch (IOException | RuntimeException missing) {
                return null;
            }
        }, Util.ioPool()).completeOnTimeout(null, 2, java.util.concurrent.TimeUnit.SECONDS);
    }

    private boolean playing(AbstractTickableSoundInstance instance) {
        return sound == instance && !instance.isStopped() && opening != null
                && opening.getNow(DiscStream.END) != DiscStream.END;
    }

    private CompletableFuture<AudioStream> stream(AbstractTickableSoundInstance instance, Runnable stop,
                                                   Supplier<CompletableFuture<AudioStream>> original) {
        opening = DiscStream.play(instance, stop, url, () -> playback.position(elapsed),
                () -> instance != sound || playback.expired(elapsed), original);
        if (instance instanceof SoundClock clock)
            opening.thenAccept(audio -> {
                if (audio != DiscStream.END) clock.yukisaki$setElapsedTicks((int) (playback.position(elapsed) / 50));
            });
        return opening;
    }

    private void close() {
        var old = sound;
        sound = null;
        if (opening != null) {
            opening.complete(DiscStream.END);
            opening = null;
        }
        if (old != null) Minecraft.getInstance().getSoundManager().stop(old);
        if (block != null) block.lyricRecord = null;
    }
}
