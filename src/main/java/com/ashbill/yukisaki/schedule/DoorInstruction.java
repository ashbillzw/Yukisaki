package com.ashbill.yukisaki.schedule;

import com.ashbill.yukisaki.schedule.TrainDoors.Side;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;
import com.simibubi.create.foundation.utility.Pair;
import java.util.List;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public final class DoorInstruction extends ScheduleInstruction {
    public static final ResourceLocation MODE = id("door_mode"), OPEN = id("open_doors"), CLOSE = id("close_doors");
    private static final List<Side> SIDES = List.of(Side.values());
    private final ResourceLocation id;

    private static ResourceLocation id(String path) {
        return new ResourceLocation("yukisaki", path);
    }

    public DoorInstruction(ResourceLocation id) {
        this.id = id;
        data.putInt("Side", Side.BOTH.ordinal());
        if (!id.equals(MODE)) {
            data.putInt("First", 1);
            data.putInt("Last", 1);
        }
    }

    public static void register() {
        for (var type : List.of(MODE, OPEN, CLOSE))
            Schedule.INSTRUCTION_TYPES.add(Pair.of(type, () -> new DoorInstruction(type)));
    }

    @Override public ResourceLocation getId() { return id; }
    @Override public boolean supportsConditions() { return false; }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("yukisaki.doors." + key, args);
    }

    static Side side(CompoundTag data) {
        int index = data.getInt("Side");
        return data.contains("Side", Tag.TAG_INT) && index >= 0 && index < SIDES.size() ? SIDES.get(index) : null;
    }

    private static Component label(Side side) {
        if (side == null) return Component.empty();
        return side.world == null ? text("side" + side.ordinal())
                : Component.translatable("create.contraption.door_control." + side.world.getName() + ".short");
    }

    private int first() {
        return Math.min(intData("First"), intData("Last"));
    }

    private int last() {
        return Math.max(intData("First"), intData("Last"));
    }

    public Component shortSummary() {
        if (id.equals(MODE)) return text("mode" + intData("Mode"));
        return Component.translatable("yukisaki.schedule.instruction." + id.getPath())
                .append(" · ").append(label(side(data)));
    }

    @Override
    public Pair<ItemStack, Component> getSummary() {
        if (id.equals(MODE)) return Pair.of(new ItemStack(Items.LEVER), shortSummary());
        Component range = text("range", first() == last() ? "" + first() : first() + "–" + last());
        return Pair.of(new ItemStack(Items.IRON_DOOR), text("summary",
                Component.translatable("yukisaki.schedule.instruction." + id.getPath()), label(side(data)), range));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(ModularGuiLineBuilder builder) {
        if (id.equals(MODE)) {
            builder.addSelectionScrollInput(0, 138, (i, l) -> i.forOptions(List.of(text("mode0"), text("mode1"),
                    text("mode2"), text("mode3"))).titled(text("mode")), "Mode");
            return;
        }
        builder.addSelectionScrollInput(0, 52, (i, l) -> i.forOptions(SIDES.stream()
                .map(DoorInstruction::label).toList()).titled(text("side")), "Side");
        for (String key : List.of("First", "Last"))
            builder.addScrollInput(key.equals("First") ? 54 : 98, 42, (i, l) -> i.withRange(1, 257)
                    .titled(text(key)), key);
    }

    // Resolve once, even when the carriage entity is unloaded. These anchors drive Create's yaw.
    private static Vec3 heading(Carriage car) {
        var dimension = car.leadingBogey().getDimension();
        if (dimension == null) return Vec3.ZERO;
        var position = car.getDimensionalIfPresent(dimension);
        if (position == null || position.rotationAnchors.either(Objects::isNull)) return Vec3.ZERO;
        return position.rotationAnchors.getFirst().subtract(position.rotationAnchors.getSecond());
    }

    public void execute(Train train, TrainDoors doors) {
        if (id.equals(MODE)) {
            doors.mode = intData("Mode");
        } else {
            Side side = side(data);
            if (side != null)
                doors.request(train.carriages.size(), first(), last(), side, id.equals(OPEN), train.currentlyBackwards,
                        index -> heading(train.carriages.get(index)));
        }
    }
}
