package com.ashbill.yukisaki.mixin.create;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = KineticBlockEntity.class, remap = false)
abstract class KineticFlickerMixin {
    @Unique private static final String TALLY =
            "Lcom/simibubi/create/content/kinetics/base/KineticBlockEntity;flickerTally:I";
    @Shadow private int flickerTally;
    @Unique private long yukisaki$accountedThrough;

    // Propagation can reach a loaded shaft outside the block-ticking range.
    @Inject(method = "onSpeedChanged", at = @At(value = "FIELD", target = TALLY, opcode = Opcodes.PUTFIELD))
    private void yukisaki$startFlickerClock(float previousSpeed, CallbackInfo ci) {
        if (flickerTally != 0) return;
        Level level = ((BlockEntity) (Object) this).getLevel();
        if (level != null && !level.isClientSide) yukisaki$accountedThrough = level.getGameTime();
    }

    @Inject(method = "tick", at = @At(value = "FIELD", target = TALLY, opcode = Opcodes.PUTFIELD))
    private void yukisaki$recordFlickerDecay(CallbackInfo ci) {
        yukisaki$accountedThrough = ((BlockEntity) (Object) this).getLevel().getGameTime();
    }

    @Inject(method = "getFlickerScore", at = @At("HEAD"))
    private void yukisaki$decayMissedTicks(CallbackInfoReturnable<Integer> cir) {
        if (flickerTally == 0) return;
        Level level = ((BlockEntity) (Object) this).getLevel();
        if (level == null || level.isClientSide) return;

        // Leave this tick to Create, even if propagation reads the score before tick().
        long through = level.getGameTime() - 1;
        long missed = through - yukisaki$accountedThrough;
        if (missed <= 0) return;
        flickerTally = (int) Math.max(0, flickerTally - missed);
        yukisaki$accountedThrough = through;
    }
}
