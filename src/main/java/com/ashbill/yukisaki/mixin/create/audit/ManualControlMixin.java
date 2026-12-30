package com.ashbill.yukisaki.mixin.create.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = CarriageContraptionEntity.class, remap = false)
abstract class ManualControlMixin {
    @Shadow private Carriage carriage;

    @WrapMethod(method = "startControlling")
    private boolean yukisaki$takeControls(BlockPos pos, Player player, Operation<Boolean> original) {
        var train = carriage == null ? null : carriage.train;
        var active = train == null || train.runtime.paused ? null : train.runtime.getSchedule();
        boolean accepted = original.call(pos, player);
        ScheduleAudit.controls(train, player, active, accepted);
        return accepted;
    }
}
