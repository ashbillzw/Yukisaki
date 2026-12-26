package com.ashbill.yukisaki.test;

import com.ashbill.yukisaki.schedule.DoorInstruction;
import com.ashbill.yukisaki.schedule.EnRoute;
import com.ashbill.yukisaki.schedule.EnRoute.Group;
import com.ashbill.yukisaki.schedule.EnRoute.Trigger;
import com.ashbill.yukisaki.schedule.PlayDiscInstruction;
import com.ashbill.yukisaki.schedule.TrainDoors;
import com.ashbill.yukisaki.schedule.TrainDoors.Side;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime.State;
import com.simibubi.create.content.trains.schedule.condition.ScheduledDelay;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.foundation.utility.Pair;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;

final class DoorRegression {
    static void run() {
        DoorInstruction.register();
        for (var type : List.of(DoorInstruction.MODE, DoorInstruction.OPEN, DoorInstruction.CLOSE)) {
            var entry = new ScheduleEntry();
            entry.instruction = new DoorInstruction(type);
            var original = entry.write();
            if (!ScheduleEntry.fromTag(original).write().equals(original))
                throw new AssertionError("Door instruction round trip: " + type);
        }
        // Register just the instruction. The test never opens a channel or requests playback.
        Schedule.INSTRUCTION_TYPES.add(Pair.of(PlayDiscInstruction.ID, PlayDiscInstruction::new));
        var disc = new ScheduleEntry();
        disc.instruction = new PlayDiscInstruction();
        var song = new CompoundTag();
        song.putString("name", "Station announcement");
        song.putString("url", "https://example.invalid/announcement");
        song.putInt("time", 7);
        disc.instruction.getData().put("NetMusicSongInfo", song);
        var savedDisc = disc.write();
        if (!ScheduleEntry.fromTag(savedDisc).write().equals(savedDisc))
            throw new AssertionError("Lost disc metadata");
        var doors = new TrainDoors();
        compass();
        for (int mode = 0; mode < 4; mode++) {
            doors.mode = mode;
            for (boolean a : List.of(true, false)) {
                doors.request(4, 1, 3, Side.LEFT, a, false, i -> Vec3.ZERO);
                for (boolean b : List.of(true, false)) {
                    boolean expected = switch (mode) {
                        case 1 -> a && b;
                        case 2 -> a;
                        case 3 -> a || b;
                        default -> b;
                    };
                    if (doors.opens(b, 0, Direction.EAST, Direction.SOUTH) != expected)
                        throw new AssertionError("Incorrect door mode " + mode);
                }
            }
        }
        doors.mode = 2;
        doors.request(4, 1, 1, Side.LEFT, true, false, i -> Vec3.ZERO);
        var tag = new CompoundTag();
        doors.write(tag);
        doors.request(4, 1, 4, Side.BOTH, false, false, i -> Vec3.ZERO);
        doors.read(tag);
        doors.request(4, 1, 1, Side.LEFT, true, true, i -> Vec3.ZERO);
        if (!doors.opens(false, 0, Direction.EAST, Direction.SOUTH)
                || !doors.opens(false, 3, Direction.EAST, Direction.NORTH)
                || doors.opens(false, 1, Direction.EAST, Direction.NORTH))
            throw new AssertionError("Lost physical side across reversal");
        doors.request(4, 4, 4, Side.RIGHT, false, true, i -> Vec3.ZERO);
        if (doors.opens(false, 0, Direction.EAST, Direction.SOUTH)) throw new AssertionError("Reverse close");

        var destination = new ScheduleEntry();
        destination.instruction = new DestinationInstruction();
        for (Trigger t : Trigger.values()) {
            var group = new Group(t, t.initial);
            group.actions.add(mode(1));
            EnRoute.groups(destination).add(group);
            var savedGroup = destination.write();
            var data = savedGroup.getList("YukisakiEnRoute", Tag.TAG_COMPOUND).getCompound(0);
            if (!t.name().equals(data.getString("Trigger")) || !data.contains("Threshold", Tag.TAG_INT)
                    || data.getInt("Threshold") != t.initial || data.contains("Value") || data.contains("Distance")
                    || !ScheduleEntry.fromTag(savedGroup).write().equals(savedGroup))
                throw new AssertionError("Trigger round trip: " + t);
            data.remove("Trigger");
            data.putInt("Value", 1);
            if (!EnRoute.groups(ScheduleEntry.fromTag(savedGroup)).isEmpty())
                throw new AssertionError("Missing trigger became a departure timer");
            EnRoute.groups(destination).clear();

            int v = switch (t) {
                case ARRIVE, DEPART_TIME -> 1;
                case DEPART_PERCENT, APPROACH_PERCENT -> 50;
                default -> 300;
            };
            var g = new Group(t, v);
            boolean stop = t == Trigger.ARRIVE;
            if (g.due(19, 299, 301, stop) || !g.due(20, 300, 300, stop) || g.due(21, 300, 300, !stop))
                throw new AssertionError("Boundary " + t);
        }
        if (new Group(Trigger.DEPART_DISTANCE, 800).due(600, 600, 0, false)
                || !new Group(Trigger.APPROACH_DISTANCE, 800).due(0, 0, 600, false))
            throw new AssertionError("Short leg");

        var train = new Train(UUID.randomUUID(), null, null, List.of(), List.of(), false);
        var runtime = train.runtime;
        var access = (TrainDoors.Access) runtime;
        var schedule = new Schedule();
        var first = new ScheduleEntry();
        first.instruction = mode(2);
        schedule.entries.add(first);
        var stop = new ScheduleEntry();
        stop.instruction = new DestinationInstruction();
        var delay = new ScheduledDelay();
        delay.getData().putInt("Value", 2);
        delay.getData().putInt("TimeUnit", 1);
        stop.conditions.add(List.of(delay));
        schedule.entries.add(stop);
        var plain = schedule.write();
        var groups = EnRoute.groups(stop);
        var depart = new Group(Trigger.DEPART_DISTANCE, 100);
        depart.actions.add(mode(1));
        var arrive = new Group(Trigger.ARRIVE, 0);
        arrive.actions.add(mode(3));
        var later = new Group(Trigger.ARRIVE, 1);
        later.actions.add(mode(2));
        var late = new Group(Trigger.ARRIVE, 30);
        late.actions.add(mode(0));
        groups.addAll(List.of(depart, arrive, later, late));
        depart.actions.add(disc.instruction);
        var savedStop = stop.write();
        if (!ScheduleEntry.fromTag(savedStop).write().equals(savedStop))
            throw new AssertionError("Lost grouped actions");
        depart.actions.remove(disc.instruction);
        var saved = schedule.write();
        if (!Schedule.fromTag(saved).write().equals(saved)) throw new AssertionError("New schedule round trip");
        runtime.setSchedule(Schedule.fromTag(saved), false);
        runtime.tick(null);
        if (runtime.currentEntry != 1 || access.yukisaki$doors().mode != 2) throw new AssertionError("Standalone mode");
        runtime.state = State.IN_TRANSIT;
        train.navigation.destination = new GlobalStation();
        train.navigation.distanceToDestination = 500;
        access.yukisaki$travel(60);
        runtime.tick(null);
        runtime.read(runtime.write());
        train.navigation.distanceToDestination = 900;
        access.yukisaki$travel(40);
        runtime.tick(null);
        if (access.yukisaki$doors().mode != 1) throw new AssertionError("Travel lost on reroute/reload");
        train.currentStation = UUID.randomUUID();
        train.navigation.destination = null;
        runtime.destinationReached();
        if (access.yukisaki$doors().mode != 3) throw new AssertionError("Arrival");
        for (int i = 0; i < 19; i++) runtime.tick(null);
        runtime.read(runtime.write());
        if (access.yukisaki$doors().mode != 3) throw new AssertionError("Early stop action");
        runtime.tick(null);
        if (access.yukisaki$doors().mode != 2) throw new AssertionError("Missed stop action");
        for (int i = 0; i < 30 && runtime.state == State.POST_TRANSIT; i++) runtime.tick(null);
        if (runtime.currentEntry != 2 || runtime.write().contains("YukisakiStopTicks")
                || access.yukisaki$doors().mode != 2) throw new AssertionError("Stop timer leaked");
        runtime.setSchedule(Schedule.fromTag(plain), false);
        if (access.yukisaki$doors().mode != 0) throw new AssertionError("New schedule inherited mode");
    }

    private static void compass() {
        var stop = new ScheduleEntry();
        stop.instruction = new DestinationInstruction();
        var group = new Group(Trigger.ARRIVE, 0);
        EnRoute.groups(stop).add(group);
        for (var type : List.of(DoorInstruction.OPEN, DoorInstruction.CLOSE)) {
            var entry = new ScheduleEntry();
            var step = new DoorInstruction(type);
            entry.instruction = step;
            if (step.getData().getInt("Side") != 2) throw new AssertionError("Default side");
            if (step.getData().getInt("First") != 1 || step.getData().getInt("Last") != 1)
                throw new AssertionError("New door range must be car 1");
            step.getData().putInt("Last", 256);
            for (int side = 0; side < 7; side++) {
                step.getData().putInt("Side", side);
                group.actions.clear();
                group.actions.add(step);
                for (var e : List.of(entry, stop)) {
                    var saved = e.write();
                    if (!ScheduleEntry.fromTag(saved).write().equals(saved)) throw new AssertionError("Side " + side);
                }
            }
        }
        var data = group.actions.get(0).getData();
        for (String key : List.of("First", "Last")) {
            for (int invalid : List.of(0, 257)) {
                data.putInt(key, invalid);
                if (!EnRoute.groups(ScheduleEntry.fromTag(stop.write())).get(0).actions.isEmpty())
                    throw new AssertionError("Bad carriage number " + invalid);
            }
            data.putInt(key, 1);
        }
        for (int invalid : List.of(-1, 7, Integer.MAX_VALUE)) {
            group.actions.get(0).getData().putInt("Side", invalid);
            if (!EnRoute.groups(ScheduleEntry.fromTag(stop.write())).get(0).actions.isEmpty())
                throw new AssertionError("Bad side " + invalid);
        }
        var headings = List.of(new Vec3(0, 0, -19), new Vec3(0, 0, 19), new Vec3(-1, 0, 0), new Vec3(1, 0, 0));
        var doors = new TrainDoors();
        doors.mode = 2;
        doors.request(4, 1, 4, Side.EAST, true, false, headings::get);
        check(doors, 2, 1, 0, 0);
        doors.request(4, 4, 4, Side.LEFT, false, true, headings::get);
        check(doors, 0, 1, 0, 0);
        doors.request(4, 1, 2, Side.NORTH, true, true, headings::get);
        check(doors, 0, 1, 2, 1);
        doors.request(4, 2, 256, Side.BOTH, false, false, headings::get);
        doors.request(4, 1, 4, Side.WEST, true, true, headings::get);
        check(doors, 1, 2, 0, 0);
        doors.request(4, 1, 4, Side.SOUTH, true, false, headings::get);
        check(doors, 1, 2, 1, 2);
        doors.request(4, 1, 4, Side.NORTH, true, true, i -> Vec3.ZERO);
        check(doors, 1, 2, 1, 2);
    }

    private static void check(TrainDoors doors, int... expected) {
        var tag = new CompoundTag();
        doors.write(tag);
        byte[] actual = tag.getByteArray("YukisakiDoors");
        for (int i = 0; i < expected.length; i++)
            if (actual[i] != expected[i]) throw new AssertionError("Carriage " + i + ": " + actual[i]);
    }

    private static DoorInstruction mode(int value) {
        var step = new DoorInstruction(DoorInstruction.MODE);
        step.getData().putInt("Mode", value);
        return step;
    }
}
