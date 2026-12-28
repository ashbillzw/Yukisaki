package com.ashbill.yukisaki.schedule.music;

import com.ashbill.yukisaki.mixin.music.MaidSource;
import com.ashbill.yukisaki.mixin.music.SongMessage;
import com.github.tartaricacid.netmusic.compat.tlm.backpack.MusicPlayerBackpack;
import com.github.tartaricacid.netmusic.network.NetworkHandler;
import com.github.tartaricacid.netmusic.tileentity.TileEntityMusicPlayer;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Track only resolved Net Music disc cues. The upstream player still owns the playlist. */
public final class MusicBroadcast {
    record Source(ResourceLocation dimension, BlockPos block, int maidId) {}
    record Cue(Source source, String url, String original, String title, int seconds, long elapsed) {
        void write(FriendlyByteBuf buf) {
            buf.writeResourceLocation(source.dimension);
            buf.writeBoolean(source.block != null);
            if (source.block != null) buf.writeBlockPos(source.block);
            else buf.writeVarInt(source.maidId);
            buf.writeUtf(url).writeUtf(original).writeUtf(title).writeVarInt(seconds).writeVarLong(elapsed);
        }

        static Cue read(FriendlyByteBuf buf) {
            var dim = buf.readResourceLocation();
            Source key = buf.readBoolean() ? new Source(dim, buf.readBlockPos(), 0) : new Source(dim, null, buf.readVarInt());
            return new Cue(key, buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarLong());
        }
    }

    private static SimpleChannel channel;
    private static final Map<Source, MusicBroadcast> active = new HashMap<>();
    private final ServerLevel level;
    private final Source source;
    private final TileEntityMusicPlayer player;
    private final EntityMaid maid;
    private final Object backpack;
    private final SongMessage song;
    private final DiscAudience<ServerPlayer> audience;

    public static void register() {
        channel = NetworkRegistry.newSimpleChannel(new ResourceLocation("yukisaki", "music_sync"), () -> "1",
                NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1"));
        channel.messageBuilder(Cue.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Cue::write).decoder(Cue::read)
                .consumerMainThread((cue, ctx) -> MusicListener.receive(cue)).add();
        MinecraftForge.EVENT_BUS.addListener(MusicBroadcast::tick);
        MinecraftForge.EVENT_BUS.addListener(MusicBroadcast::changedDimension);
        MinecraftForge.EVENT_BUS.addListener(MusicBroadcast::logout);
        MinecraftForge.EVENT_BUS.addListener(MusicBroadcast::shutdown);
        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> MusicListener::register);
    }

    private MusicBroadcast(ServerLevel level, Source source, SongMessage song, long now) {
        this.level = level;
        this.source = source;
        this.song = song;
        this.player = source.block != null && level.hasChunkAt(source.block)
                && level.getBlockEntity(source.block) instanceof TileEntityMusicPlayer p ? p : null;
        this.maid = source.block == null && level.getEntity(source.maidId) instanceof EntityMaid m ? m : null;
        this.backpack = maid == null ? null : maid.getBackpackData();
        this.audience = new DiscAudience<>(now, song.yukisaki$getTimeSecond());
    }

    public static boolean route(ServerLevel level, BlockPos pos, Object message) {
        if (!(message instanceof SongMessage) && !(message instanceof MaidSource)) return false;
        var dimension = level.dimension().location();
        Source key = message instanceof MaidSource m ? new Source(dimension, null, m.yukisaki$getEntityId())
                : new Source(dimension, pos.immutable(), 0);
        MusicBroadcast old = active.remove(key);
        if (old != null) old.audience.clear(old::stop);
        // Stop packets, local files and unknown-length streams keep their upstream behavior.
        if (!(message instanceof SongMessage song) || !TrainDiscPacket.networkTrack(song.yukisaki$getUrl())
                || song.yukisaki$getTimeSecond() <= 0) return false;
        long now = TrainDiscPacket.clock(level.getServer());
        var track = new MusicBroadcast(level, key, song, now);
        if (!track.valid()) return false;
        active.put(key, track);
        track.notifyNearby(pos, now, true);
        return true;
    }

    private boolean valid() {
        if (player != null) return !player.isRemoved() && player.isPlay()
                && !player.getPlayerInv().getStackInSlot(0).isEmpty();
        return maid != null && maid.isAlive() && maid.level() == level
                && maid.getMaidBackpackType() instanceof MusicPlayerBackpack && maid.getBackpackData() == backpack;
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || active.isEmpty() || event.getServer().getTickCount() % 5 != 0) return;
        long now = TrainDiscPacket.clock(event.getServer());
        active.values().removeIf(track -> {
            if (!track.valid()) {
                track.audience.clear(track::stop);
                return true;
            }
            if (track.audience.finished(now)) return true;
            track.notifyNearby(track.maid == null ? track.source.block : track.maid.blockPosition(), now, false);
            track.audience.retire(now, track::stop);
            return false;
        });
    }

    private void notifyNearby(BlockPos pos, long now, boolean initial) {
        // Match NetworkHandler's chunk tracking and 96-block notification boundary.
        for (ServerPlayer listener : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(pos), false)) {
            if (listener.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) >= 96 * 96) continue;
            var connection = listener.connection.connection;
            if (connection.isMemoryConnection() || channel.isRemotePresent(connection))
                audience.nearby(listener, now, this::start);
            else if (initial)
                NetworkHandler.sendToClientPlayer(song, listener);
        }
    }

    private void start(ServerPlayer listener, long elapsed) {
        send(listener, new Cue(source, song.yukisaki$getUrl(), song.yukisaki$getRawUrl(),
                song.yukisaki$getSongName(), song.yukisaki$getTimeSecond(), elapsed));
    }

    private void stop(ServerPlayer listener) {
        send(listener, new Cue(source, "", "", "", 0, 0));
    }

    private static void send(ServerPlayer listener, Cue cue) {
        if (listener.connection.isAcceptingMessages())
            channel.send(PacketDistributor.PLAYER.with(() -> listener), cue);
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) { leave(event); }
    private static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) { leave(event); }
    private static void leave(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer listener) active.values().forEach(t -> t.audience.leave(listener));
    }
    private static void shutdown(ServerStoppedEvent event) { active.clear(); }
}
