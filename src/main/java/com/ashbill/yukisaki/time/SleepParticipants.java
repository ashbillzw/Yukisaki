package com.ashbill.yukisaki.time;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

public final class SleepParticipants {
    // WATUT keeps status by UUID across logins. Only count reports from this connection.
    private static final Set<ServerGamePacketListenerImpl> idle = Collections.newSetFromMap(new WeakHashMap<>());

    private SleepParticipants() {}

    public static void report(ServerPlayer player, boolean away) {
        if (away ? idle.add(player.connection) : idle.remove(player.connection))
            player.serverLevel().updateSleepingPlayerList();
    }

    public static List<ServerPlayer> active(List<ServerPlayer> players) {
        if (idle.isEmpty()) return players;
        return players.stream().filter(player -> !idle.contains(player.connection)).toList();
    }
}
