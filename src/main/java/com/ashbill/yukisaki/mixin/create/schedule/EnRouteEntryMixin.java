package com.ashbill.yukisaki.mixin.create.schedule;

import com.ashbill.yukisaki.schedule.EnRoute;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ScheduleEntry.class, remap = false)
public abstract class EnRouteEntryMixin implements EnRoute.Entry {
    @Unique private final List<EnRoute.Group> yukisaki$groups = new ArrayList<>();

    @Override
    public List<EnRoute.Group> yukisaki$groups() {
        return yukisaki$groups;
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void yukisaki$saveJourney(CallbackInfoReturnable<CompoundTag> cir) {
        EnRoute.write((ScheduleEntry) (Object) this, cir.getReturnValue());
    }

    @Inject(method = "fromTag", at = @At("RETURN"))
    private static void yukisaki$loadJourney(CompoundTag tag, CallbackInfoReturnable<ScheduleEntry> cir) {
        EnRoute.read(cir.getReturnValue(), tag);
    }
}
