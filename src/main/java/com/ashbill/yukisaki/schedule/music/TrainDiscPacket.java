package com.ashbill.yukisaki.schedule.music;

import com.github.tartaricacid.netmusic.api.resolver.MusicPlayResolverManager;
import com.github.tartaricacid.netmusic.item.ItemMusicCD.SongInfo;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import java.net.URI;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraftforge.server.ServerLifecycleHooks;

public record TrainDiscPacket(UUID trainId, String url, String name, int seconds) {
    static final int RANGE = 64; // NetMusicSound's volume of 4 with a 16-block attenuation radius.
    private static SimpleChannel channel, sync;
    private record Cue(int tick, String url) {}
    private static final Map<Train, Cue> latest = new WeakHashMap<>();
    private record Broadcast(TrainDiscPacket song, DiscAudience<ServerPlayer> audience) {}
    private static final Map<Train, Broadcast> active = new HashMap<>();

    public static void register() {
        channel = NetworkRegistry.newSimpleChannel(new ResourceLocation("yukisaki", "train_disc"), () -> "1",
                NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1"));
        channel.messageBuilder(TrainDiscPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TrainDiscPacket::write)
                .decoder(TrainDiscPacket::read)
                .consumerMainThread((packet, ctx) -> packet.receive(0, false)).add();
        // Keep the original packet byte-for-byte for older clients and servers.
        sync = NetworkRegistry.newSimpleChannel(new ResourceLocation("yukisaki", "train_disc_sync"), () -> "1",
                NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1"));
        sync.messageBuilder(Snapshot.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> { msg.song.write(buf); buf.writeVarLong(msg.elapsed); })
                .decoder(buf -> new Snapshot(read(buf), buf.readVarLong()))
                .consumerMainThread((msg, ctx) -> msg.song.receive(msg.elapsed, true)).add();
        MinecraftForge.EVENT_BUS.addListener(TrainDiscPacket::serverTick);
        MinecraftForge.EVENT_BUS.addListener(TrainDiscPacket::shutdown);
        MinecraftForge.EVENT_BUS.addListener(TrainDiscPacket::changedDimension);
        MinecraftForge.EVENT_BUS.addListener(TrainDiscPacket::logout);
        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> TrainDiscSound::register);
    }

    private record Snapshot(TrainDiscPacket song, long elapsed) {}

    private static TrainDiscPacket read(FriendlyByteBuf buf) {
        return new TrainDiscPacket(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readVarInt());
    }

    private void receive(long elapsed, boolean synced) {
        if (url.isEmpty()) TrainDiscSound.stop(trainId);
        else if (networkTrack(url) && elapsed >= 0 && elapsed < seconds * 1000L)
            TrainDiscSound.play(this, elapsed, synced);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeUUID(trainId).writeUtf(url).writeUtf(name).writeVarInt(seconds);
    }

    // The block player's local-file support must not let a shared timetable open a rider's files.
    static boolean networkTrack(String url) {
        if (url == null || url.length() > 32767) return false;
        try {
            URI uri = URI.create(url);
            return uri.getHost() != null && ("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    public static void request(Train train, SongInfo song) {
        if (!networkTrack(song.songUrl)) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        var schedule = train.runtime.getSchedule();
        Cue cue = new Cue(server.getTickCount(), song.songUrl);
        if (cue.equals(latest.get(train))) return;
        latest.put(train, cue);
        // Use the same resolver chain as the block player. A later cue supersedes a slow resolver.
        MusicPlayResolverManager.resolve(song).thenAcceptAsync(resolved -> {
            if (latest.get(train) != cue || resolved == null || !networkTrack(resolved.songUrl)
                    || resolved.songName == null || resolved.songName.length() > 32767 || train.invalid
                    || Create.RAILWAYS.trains.get(train.id) != train || train.runtime.getSchedule() != schedule) return;
            var songPacket = new TrainDiscPacket(train.id, resolved.songUrl, resolved.songName, resolved.songTime);
            long now = clock(server);
            stopAudience(train);
            if (songPacket.seconds <= 0) return;
            var audience = new DiscAudience<ServerPlayer>(now, songPacket.seconds);
            active.put(train, new Broadcast(songPacket, audience));
            songPacket.send(train, audience, now, true);
        }, server);
    }

    public static void stop(Train train) {
        // Also invalidate any resolver still in flight. An empty URL is reserved for stop.
        stopAudience(train);
        if (latest.remove(train) != null) silence(train).send(train, null, 0, true);
    }

    private static TrainDiscPacket silence(Train train) {
        return new TrainDiscPacket(train.id, "", "", 0);
    }

    private static void stopAudience(Train train) {
        var old = active.remove(train);
        if (old != null) old.audience.clear(silence(train)::stopFor);
    }

    private void stopFor(ServerPlayer player) {
        sendSnapshot(player, 0);
    }

    private void sendSnapshot(ServerPlayer player, long elapsed) {
        if (player.connection.isAcceptingMessages())
            sync.send(PacketDistributor.PLAYER.with(() -> player), new Snapshot(this, elapsed));
    }

    // Audio runs in real time even under low TPS. Integrated games pause with their world.
    static long clock(MinecraftServer server) {
        return server.isDedicatedServer() ? Util.getMillis() : server.getTickCount() * 50L;
    }

    private static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || active.isEmpty() || event.getServer().getTickCount() % 5 != 0) return;
        long now = clock(event.getServer());
        active.entrySet().removeIf(entry -> {
            Train train = entry.getKey();
            Broadcast broadcast = entry.getValue();
            if (train.invalid || Create.RAILWAYS.trains.get(train.id) != train) {
                broadcast.audience.clear(silence(train)::stopFor);
                return true;
            }
            // No late joins after the nominal end. Keep stop recipients while local buffers drain.
            if (broadcast.audience.finished(now)) return broadcast.audience.tailFinished(now);
            broadcast.song.send(train, broadcast.audience, now, false);
            broadcast.audience.retire(now, silence(train)::stopFor);
            return false;
        });
    }

    private static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) active.values().forEach(b -> b.audience.leave(p));
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) active.values().forEach(b -> b.audience.leave(p));
    }

    private static void shutdown(ServerStoppedEvent event) {
        latest.clear();
        active.clear();
    }

    private void send(Train train, DiscAudience<ServerPlayer> audience, long now, boolean initial) {
        var sent = new HashSet<ServerPlayer>();
        for (var carriage : train.carriages) {
            carriage.forEachPresentEntity(entity -> {
                if (!(entity.level() instanceof ServerLevel level)) return;
                var bounds = entity.getBoundingBox().inflate(RANGE);
                for (var player : level.players()) {
                    if (!bounds.contains(player.position()) || sent.contains(player)) continue;
                    var connection = player.connection.connection;
                    if (connection.isMemoryConnection() || sync.isRemotePresent(connection)) {
                        if (audience != null) audience.nearby(player, now, this::sendSnapshot);
                    } else if (initial && channel.isRemotePresent(connection)) {
                        channel.send(PacketDistributor.PLAYER.with(() -> player), this);
                    } else continue;
                    sent.add(player);
                }
            });
        }
        if (audience != null && !sent.isEmpty())
            audience.countOnce(() -> com.ashbill.yukisaki.disc.DiscBurner.played(url));
    }
}
