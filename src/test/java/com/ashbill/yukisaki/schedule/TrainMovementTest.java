package com.ashbill.yukisaki.schedule;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public final class TrainMovementTest {
    private static final String KEY = "yukisaki:last_moved";

    private static CompoundTag expect(TrainMovement train, long expected) {
        CompoundTag tag = new CompoundTag();
        train.write(tag);
        if (expected < 0 ? tag.contains(KEY) : !tag.contains(KEY, Tag.TAG_LONG) || tag.getLong(KEY) != expected)
            throw new AssertionError("Expected " + expected + ", got " + tag);
        return tag;
    }

    public static void main(String[] args) {
        TrainMovement a = new TrainMovement(), b = new TrainMovement();
        a.sample(0, 2, .75);
        a.sample(0, 3, 3);
        a.sample(1, -.5, -.5);
        expect(a, -1);
        a.sample(2, .75, .75);
        expect(a, 2);
        expect(b, -1);
        b.sample(0, -1, -1);
        b.sample(1, 4, 0);
        b.sample(2, 0, 1.25);
        expect(b, 0);
        for (int i = 3; i < 83; i += 2) {
            b.sample(i, 1, .5);
            b.sample(i + 1, -.25, -.5);
            expect(b, 0);
        }
        b.sample(83, .5, 1);
        expect(b, 83);
        for (int i = 0; i < 100; i++) {
            double jitter = (i % 2 == 0) ? .125 : -.125;
            a.sample(3 + i, jitter, jitter);
        }
        expect(a, 2);
        for (int i = 0; i < 10; i++) a.sample(103 + i, -.1, -.1);
        expect(a, 112);
        a.sample(113, 5, 4.75);
        a.sample(114, 0, 0);
        a.sample(115, .5, .5);
        CompoundTag saved = expect(a, 113);
        b.read(saved);
        b.sample(116, .5, .5);
        b.sample(118, .5, .5);
        expect(b, 113);
        b.sample(80, 0, 0);
        expect(b, -1);
        CompoundTag old = new CompoundTag();
        b.read(old);
        expect(b, -1);
        old.putInt(KEY, 123);
        b.read(old);
        expect(b, -1);
        old.putLong(KEY, -42);
        b.read(old);
        expect(b, -1);
        old.putLong(KEY, 1L << 40);
        b.read(old);
        expect(b, 1L << 40);
    }
}
