package com.ashbill.yukisaki.mixin.railways.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.railwayteam.railways.content.coupling.TrainUtils;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TrainUtils.class, remap = false)
abstract class CouplingScheduleMixin {
    @WrapOperation(method = "splitTrain", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;discardSchedule()V"))
    private static void yukisaki$discard(ScheduleRuntime runtime, Operation<Void> original) {
        ScheduleAudit.automatic(runtime, "split",
                () -> original.call(runtime));
    }

    @WrapOperation(method = "combineTrains(Lcom/simibubi/create/content/trains/entity/Train;"
            + "Lcom/simibubi/create/content/trains/entity/Train;Lnet/minecraft/world/phys/Vec3;"
            + "Lnet/minecraft/world/level/Level;I)Lcom/simibubi/create/content/trains/entity/Train;",
            require = 2, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleRuntime;returnSchedule()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack yukisaki$take(ScheduleRuntime runtime, Operation<ItemStack> original) {
        return ScheduleAudit.automatic(runtime, "combine",
                () -> original.call(runtime));
    }
}
