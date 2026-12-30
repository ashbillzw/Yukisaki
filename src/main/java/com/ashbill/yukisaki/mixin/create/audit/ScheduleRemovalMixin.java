package com.ashbill.yukisaki.mixin.create.audit;

import com.ashbill.yukisaki.debug.ScheduleAudit;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ScheduleRuntime.class, remap = false)
abstract class ScheduleRemovalMixin {
    @Shadow Train train;
    @Shadow Schedule schedule;
    @Shadow public boolean isAutoSchedule;
    @Shadow public boolean completed;

    // returnSchedule delegates here, even when an automatic schedule yields an empty stack.
    @WrapMethod(method = "discardSchedule")
    private void yukisaki$discard(Operation<Void> original) {
        boolean present = schedule != null;
        boolean auto = isAutoSchedule;
        boolean finished = completed;
        original.call();
        if (present && schedule == null) ScheduleAudit.removed(train, auto, finished, false);
    }

    @WrapMethod(method = "setSchedule")
    private void yukisaki$replace(Schedule next, boolean automatic, Operation<Void> original) {
        Schedule previous = schedule;
        boolean auto = isAutoSchedule;
        original.call(next, automatic);
        if (previous != null && schedule != previous) ScheduleAudit.removed(train, auto, false, true);
    }
}
