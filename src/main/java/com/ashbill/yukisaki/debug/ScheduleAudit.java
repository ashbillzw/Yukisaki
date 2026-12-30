package com.ashbill.yukisaki.debug;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import org.slf4j.Logger;

/** Dedicated server only. The caller knows who acted, the runtime knows whether a schedule was lost. */
public final class ScheduleAudit {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ThreadLocal<Cause> CURRENT = new ThreadLocal<>();

    private record Cause(ScheduleRuntime runtime, String source, String reason, ServerPlayer player) {}

    private static Cause actor(ScheduleRuntime runtime, String reason, Player player) {
        if (player instanceof FakePlayer) return new Cause(runtime, "automatic", reason, null);
        if (player instanceof ServerPlayer serverPlayer) return new Cause(runtime, "player", reason, serverPlayer);
        return new Cause(runtime, "unknown", reason, null);
    }

    public static <T> T interaction(ScheduleRuntime runtime, String reason, Player player, Supplier<T> action) {
        return during(actor(runtime, reason, player), action);
    }

    public static <T> T automatic(ScheduleRuntime runtime, String reason, Supplier<T> action) {
        return during(new Cause(runtime, "automatic", reason, null), action);
    }

    private static <T> T during(Cause cause, Supplier<T> action) {
        Cause previous = CURRENT.get();
        CURRENT.set(cause);
        try {
            return action.get();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    public static void controls(Train train, Player player, Schedule active, boolean accepted) {
        if (accepted && active != null && train.runtime.paused && train.runtime.getSchedule() == active)
            log("PAUSE", train, train.runtime.isAutoSchedule, actor(train.runtime, "controls", player));
    }

    public static void removed(Train train, boolean auto, boolean completed, boolean replaced) {
        Cause cause = CURRENT.get();
        if (cause == null || cause.runtime != train.runtime) {
            if (!replaced && auto && completed)
                cause = new Cause(train.runtime, "automatic", "auto_completed", null);
            else
                cause = new Cause(train.runtime, "unknown", replaced ? "replacement" : "discard", null);
        }
        log("REMOVE", train, auto, cause);
    }

    private static void log(String event, Train train, boolean auto, Cause cause) {
        ServerPlayer player = cause.player;
        LOG.info("[TrainSchedule] event={} source={} reason={} player={} playerId={} train={} trainId={} autoSchedule={} playerPos={} trainPos={}",
                event, cause.source, cause.reason, player == null ? "-" : TrainDebugReport.quote(player.getGameProfile().getName()),
                player == null ? "-" : player.getUUID(), TrainDebugReport.quote(train.name.getString()), train.id, auto,
                player == null ? "-" : player.level().dimension().location() + ":" + TrainDebugReport.vector(player.position()),
                position(train));
    }

    private static String position(Train train) {
        // A missing graph or a portal edge does not provide a reliable position in a single dimension.
        if (train.graph == null || train.carriages.isEmpty()) return "unknown";
        var point = train.carriages.get(0).getLeadingPoint();
        if (point == null || point.node1 == null || point.node2 == null || point.edge == null
                || point.edge.isInterDimensional()) return "unknown";
        return point.node1.getLocation().dimension.location() + ":" + TrainDebugReport.vector(point.getPosition(train.graph));
    }
}
