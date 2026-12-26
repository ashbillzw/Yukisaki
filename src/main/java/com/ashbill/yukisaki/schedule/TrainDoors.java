package com.ashbill.yukisaki.schedule;

import java.util.Arrays;
import java.util.function.IntFunction;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** One controller per schedule runtime. Store masks in fixed carriage order, relative to the assembled front. */
public final class TrainDoors {
    public interface Access {
        TrainDoors yukisaki$doors();
        void yukisaki$travel(double distance);
        void yukisaki$setTitle(String title);
    }

    // Ordinals are saved as Side. The first three predate cardinal directions.
    public enum Side {
        LEFT, RIGHT, BOTH, NORTH(Direction.NORTH), EAST(Direction.EAST), SOUTH(Direction.SOUTH), WEST(Direction.WEST);

        final Direction world;
        Side() { this(null); }
        Side(Direction world) { this.world = world; }
    }

    private static final int LEFT = 1, RIGHT = 2;
    public int mode;
    private byte[] requests = new byte[0];

    public void request(int count, int first, int last, Side side, boolean open, boolean backwards,
                        IntFunction<Vec3> heading) {
        if (requests.length != count) requests = Arrays.copyOf(requests, count);
        if (first < 1) return;
        for (int i = first - 1; i < Math.min(last, count); i++) {
            int car = backwards ? count - 1 - i : i;
            int sides = switch (side) {
                case LEFT -> backwards ? RIGHT : LEFT;
                case RIGHT -> backwards ? LEFT : RIGHT;
                case BOTH -> LEFT | RIGHT;
                default -> physicalSide(heading.apply(car), side.world);
            };
            if (open) requests[car] |= (byte) sides;
            else requests[car] &= (byte) ~sides;
        }
    }

    private static int physicalSide(Vec3 forward, Direction world) {
        if (forward.horizontalDistanceSqr() < 1e-8) return 0;
        Direction left = Direction.getNearest(forward.z, 0, -forward.x);
        return sideOf(left, world);
    }

    private static int sideOf(Direction left, Direction outside) {
        return outside == left ? LEFT : outside == left.getOpposite() ? RIGHT : 0;
    }

    public boolean opens(boolean station, int index, Direction assembly, Direction outside) {
        // Create assembles from the leading bogey towards the tail.
        int side = sideOf(assembly.getClockWise(), outside);
        boolean requested = index >= 0 && index < requests.length && (requests[index] & side) != 0;
        return switch (mode) {
            case 1 -> station && requested;
            case 2 -> requested;
            case 3 -> station || requested;
            default -> station;
        };
    }

    public void write(CompoundTag tag) {
        if (mode != 0) tag.putInt("YukisakiDoorMode", mode);
        if (requests.length != 0) tag.putByteArray("YukisakiDoors", requests.clone());
    }

    public void read(CompoundTag tag) {
        mode = tag.getInt("YukisakiDoorMode");
        requests = tag.getByteArray("YukisakiDoors").clone();
    }
}
