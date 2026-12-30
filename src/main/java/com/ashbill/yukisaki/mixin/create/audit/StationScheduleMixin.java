package com.ashbill.yukisaki.mixin.create.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = StationBlockEntity.class, remap = false)
abstract class StationScheduleMixin {
    @WrapOperation(method = "dropSchedule", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;returnSchedule()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack yukisaki$take(ScheduleRuntime runtime, Operation<ItemStack> original,
            @Local(argsOnly = true) ServerPlayer player) {
        return ScheduleAudit.interaction(runtime, "station", player,
                () -> original.call(runtime));
    }

    @WrapOperation(method = "applyAutoSchedule", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;setSchedule(Lcom/simibubi/create/content/trains/schedule/Schedule;Z)V"))
    private void yukisaki$apply(ScheduleRuntime runtime, Schedule schedule, boolean auto, Operation<Void> original) {
        ScheduleAudit.automatic(runtime, "station_auto",
                () -> original.call(runtime, schedule, auto));
    }
}
