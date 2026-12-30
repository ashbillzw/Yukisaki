package com.ashbill.yukisaki.mixin.railways.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.railwayteam.railways.content.conductor.whistle.ConductorWhistleFlagBlockEntity;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ConductorWhistleFlagBlockEntity.class, remap = false)
abstract class WhistleFlagScheduleMixin {
    @WrapOperation(method = "lazyTick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;discardSchedule()V"))
    private void yukisaki$discard(ScheduleRuntime runtime, Operation<Void> original) {
        ScheduleAudit.automatic(runtime, "whistle_flag",
                () -> original.call(runtime));
    }
}
