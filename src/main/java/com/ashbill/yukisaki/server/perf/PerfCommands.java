package com.ashbill.yukisaki.server.perf;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

@Mod.EventBusSubscriber(modid = "yukisaki", value = Dist.DEDICATED_SERVER)
public final class PerfCommands {
    private static final Logger LOG = LogUtils.getLogger();
    private static TickHistory history;
    private static PerfBatch batch;
    private static String status = "idle";

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        history = new TickHistory(System.nanoTime());
        status = "idle";
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("yukiperf")
                .requires(s -> s.hasPermission(4) && (s.source instanceof MinecraftServer || s.source instanceof RconConsoleSource))
                .then(literal("status").executes(c -> reply(c.getSource(), batch == null ? status : batch.status(), 1)))
                .then(literal("history").executes(c -> begin(c.getSource(), 0, 0)))
                .then(literal("cancel").executes(c -> {
                    if (batch == null) return reply(c.getSource(), status, 0);
                    batch.cancelRemaining();
                    return reply(c.getSource(), "remaining rounds cancelled", 1);
                }))
                .then(literal("sample").then(argument("rounds", IntegerArgumentType.integer(1))
                        .then(argument("seconds", IntegerArgumentType.integer(1, 86400))
                                .executes(c -> begin(c.getSource(), IntegerArgumentType.getInteger(c, "rounds"),
                                        IntegerArgumentType.getInteger(c, "seconds")))))));
    }

    private static int reply(CommandSourceStack source, String message, int code) {
        source.sendSuccess(() -> net.minecraft.network.chat.Component.literal("yukiperf " + message), false);
        return code;
    }

    private static int begin(CommandSourceStack source, int rounds, int seconds) {
        if (history == null || batch != null) return reply(source, "busy or starting", 0);
        var server = source.getServer();
        String version = ModList.get().getModContainerById("serverwarashi")
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent");
        if (rounds > 0 && version.equals("absent")) return reply(source, "ServerWarashi absent", 0);
        try {
            var next = new PerfBatch(server.getServerDirectory().toPath().resolve("logs/yukiperf"), version,
                    rounds == 0 ? null : new WarashiSampler(server), rounds, seconds);
            next.begin(history);
            batch = next;
            return reply(source, next.status(), 1);
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("Cannot start yukiperf", ex);
            return reply(source, "failed: " + ex, 0);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || history == null) return;
        var server = event.getServer();
        // Forge's END event follows the vanilla tickTimes write.
        history.tick(System.nanoTime(), server.tickTimes[Math.floorMod(server.getTickCount(), server.tickTimes.length)],
                server.getPlayerCount());
        if (batch == null) return;
        try {
            if (!batch.finished(history)) return;
            status = "saved " + batch.summary();
            LOG.info("yukiperf {}", status);
        } catch (RuntimeException | LinkageError ex) {
            status = "failed " + batch.status();
            LOG.error("yukiperf {}", status, ex);
        }
        batch = null;
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        try {
            if (batch != null) batch.flush();
        } catch (RuntimeException ex) {
            LOG.error("yukiperf save failed at shutdown", ex);
        } finally {
            history = null;
            batch = null;
        }
    }
}
