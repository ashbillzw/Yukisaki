package com.ashbill.yukisaki.mixin.create;

import com.simibubi.create.content.trains.entity.TrainStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TrainStatus.class, remap = false)
public interface TrainMapStatusAccessor {
    @Accessor("conductor") boolean yukisaki$conductor();
    @Accessor("navigation") boolean yukisaki$navigation();
}
