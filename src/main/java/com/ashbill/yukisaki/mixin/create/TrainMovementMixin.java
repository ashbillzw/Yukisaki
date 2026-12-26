package com.ashbill.yukisaki.mixin.create;

import com.ashbill.yukisaki.schedule.TrainMovement;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.graph.TrackGraph;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Train.class, remap = false)
abstract class TrainMovementMixin {
    @Unique private final TrainMovement yukisaki$movement = new TrainMovement();

    // Create uses the first result in travel order, including when reversing the consist.
    @ModifyExpressionValue(method = "tick", allow = 1, at = @At(value = "INVOKE", target =
            "Lcom/simibubi/create/content/trains/entity/Carriage;travel(Lnet/minecraft/world/level/Level;"
            + "Lcom/simibubi/create/content/trains/graph/TrackGraph;D"
            + "Lcom/simibubi/create/content/trains/entity/TravellingPoint;"
            + "Lcom/simibubi/create/content/trains/entity/TravellingPoint;I)D"))
    private double yukisaki$observeTravel(double actual, Level level,
            @Local(name = "index") int index, @Local(name = "distance") double requested) {
        if (index == 0 && !level.isClientSide && level.dimension() == Level.OVERWORLD)
            yukisaki$movement.sample(level.getGameTime(), requested, actual);
        return actual;
    }

    // Wrap both methods so Power Loader's early returns also pass through here.
    @WrapMethod(method = "write")
    private CompoundTag yukisaki$saveMovement(DimensionPalette dimensions, Operation<CompoundTag> original) {
        CompoundTag tag = original.call(dimensions);
        yukisaki$movement.write(tag);
        return tag;
    }

    @WrapMethod(method = "read")
    private static Train yukisaki$loadMovement(CompoundTag tag, Map<UUID, TrackGraph> networks,
            DimensionPalette dimensions, Operation<Train> original) {
        Train train = original.call(tag, networks, dimensions);
        ((TrainMovementMixin) (Object) train).yukisaki$movement.read(tag);
        return train;
    }
}
