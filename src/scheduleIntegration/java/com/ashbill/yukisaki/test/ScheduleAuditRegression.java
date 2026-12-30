package com.ashbill.yukisaki.test;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

final class ScheduleAuditRegression {
    static void checkHooks() throws IOException {
        for (String name : List.of("com.simibubi.create.content.trains.entity.CarriageContraptionEntity",
                "com.simibubi.create.content.trains.schedule.ScheduleItemEntityInteraction",
                "com.simibubi.create.content.processing.burner.BlazeBurnerInteractionBehaviour",
                "com.simibubi.create.content.trains.station.StationBlockEntity",
                "com.railwayteam.railways.content.coupling.TrainUtils",
                "com.railwayteam.railways.content.conductor.whistle.ConductorWhistleItem",
                "com.railwayteam.railways.content.conductor.whistle.ConductorWhistleFlagBlockEntity")) {
            var node = new ClassNode();
            new ClassReader(ScheduleMixinHost.transform(name)).accept(node, 0);
            boolean found = false;
            for (var method : node.methods)
                for (var insn : method.instructions)
                    if (insn instanceof MethodInsnNode call && call.owner.equals("com/ashbill/yukisaki/debug/ScheduleAudit"))
                        found = true;
            if (!found) throw new AssertionError("No schedule audit in " + name);
        }
        System.out.println("Verified Create and Railways schedule audit hooks");
    }

    static void run() {
        var messages = new ArrayList<String>();
        var appender = new AbstractAppender("schedule-test", null, null, false, Property.EMPTY_ARRAY) {
            @Override public void append(LogEvent event) {
                String line = event.getMessage().getFormattedMessage();
                if (line.startsWith("[TrainSchedule]")) messages.add(line);
            }
        };
        var logger = (Logger) LogManager.getLogger(ScheduleAudit.class);
        appender.start();
        logger.addAppender(appender);
        try {
            var train = new Train(new UUID(0, 29), null, null, List.of(), List.of(), false);
            train.name = Component.literal("A\nB");
            var runtime = train.runtime;
            var first = schedule();
            runtime.setSchedule(first, false);
            runtime.setSchedule(first, false);
            ScheduleAudit.controls(train, null, first, false);
            ScheduleAudit.controls(train, null, first, true);
            runtime.paused = true;
            ScheduleAudit.controls(train, null, first, true);
            ScheduleAudit.controls(train, null, null, true);
            runtime.setSchedule(schedule(), true);
            runtime.completed = true;
            runtime.discardSchedule();
            runtime.discardSchedule();

            runtime.setSchedule(schedule(), true);
            ScheduleAudit.interaction(runtime, "station", null, () -> {
                runtime.discardSchedule();
                return null;
            });
            runtime.setSchedule(schedule(), false);
            try {
                ScheduleAudit.automatic(runtime, "split", () -> { throw new IllegalStateException("aborted"); });
                throw new AssertionError("Caller failure was lost");
            } catch (IllegalStateException expected) {
                runtime.discardSchedule();
            }
            runtime.setSchedule(schedule(), false);
            var other = new Train(new UUID(0, 30), null, null, List.of(), List.of(), false);
            other.runtime.setSchedule(schedule(), false);
            ScheduleAudit.automatic(runtime, "split", () -> {
                other.runtime.discardSchedule();
                runtime.discardSchedule();
                return null;
            });
            List<String> expected = List.of("PAUSE source=unknown reason=controls", "REMOVE source=unknown reason=replacement",
                    "REMOVE source=automatic reason=auto_completed", "REMOVE source=unknown reason=station",
                    "REMOVE source=unknown reason=discard", "REMOVE source=unknown reason=discard",
                    "REMOVE source=automatic reason=split");
            if (messages.size() != expected.size()) throw new AssertionError(messages);
            for (int i = 0; i < expected.size(); i++) {
                String line = messages.get(i);
                UUID id = i == 5 ? other.id : train.id;
                if (!line.contains("event=" + expected.get(i)) || !line.contains("trainId=" + id)
                        || !line.contains("playerPos=- trainPos=unknown")
                        || !line.contains("playerId=-") || line.contains("\n")) throw new AssertionError(line);
            }
            System.out.println("Verified pause, removal, replacement, attribution and no-op handling");
        } finally {
            logger.removeAppender(appender);
            appender.stop();
        }
    }

    private static Schedule schedule() {
        var schedule = new Schedule();
        var stop = new ScheduleEntry();
        stop.instruction = new DestinationInstruction();
        schedule.entries.add(stop);
        return schedule;
    }
}
