package com.ashbill.yukisaki.mixin.create.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.schedule.ScheduleItemEntityInteraction;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ScheduleItemEntityInteraction.class, remap = false)
abstract class ConductorScheduleMixin {
    @WrapOperation(method = "interactWithConductor", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;returnSchedule()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack yukisaki$take(ScheduleRuntime runtime, Operation<ItemStack> original,
            @Local(argsOnly = true) EntityInteractSpecific event) {
        return ScheduleAudit.interaction(runtime, "conductor", event.getEntity(),
                () -> original.call(runtime));
    }
}
