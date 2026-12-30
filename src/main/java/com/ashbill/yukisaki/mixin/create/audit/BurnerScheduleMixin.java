package com.ashbill.yukisaki.mixin.create.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.processing.burner.BlazeBurnerInteractionBehaviour;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlazeBurnerInteractionBehaviour.class, remap = false)
abstract class BurnerScheduleMixin {
    @WrapOperation(method = "handlePlayerInteraction", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;returnSchedule()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack yukisaki$take(ScheduleRuntime runtime, Operation<ItemStack> original,
            @Local(argsOnly = true) Player player) {
        return ScheduleAudit.interaction(runtime, "blaze_burner", player,
                () -> original.call(runtime));
    }
}
