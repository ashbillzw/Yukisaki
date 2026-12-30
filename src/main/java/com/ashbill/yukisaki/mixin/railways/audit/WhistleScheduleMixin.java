package com.ashbill.yukisaki.mixin.railways.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.railwayteam.railways.content.conductor.whistle.ConductorWhistleItem;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ConductorWhistleItem.class, remap = false)
abstract class WhistleScheduleMixin {
    @WrapOperation(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;discardSchedule()V"))
    private void yukisaki$discard(ScheduleRuntime runtime, Operation<Void> original,
            @Local(argsOnly = true) UseOnContext context) {
        ScheduleAudit.interaction(runtime, "whistle", context.getPlayer(),
                () -> original.call(runtime));
    }

    @WrapOperation(method = {"useOn", "m_6225_"}, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;returnSchedule()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack yukisaki$take(ScheduleRuntime runtime, Operation<ItemStack> original,
            @Local(argsOnly = true) UseOnContext context) {
        return ScheduleAudit.interaction(runtime, "whistle", context.getPlayer(),
                () -> original.call(runtime));
    }
}
