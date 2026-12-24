package com.ashbill.yukisaki.mixin.vvvf;

import com.ashbill.yukisaki.compat.vvvf.TrainVoice;
import createvvvfsim.FSmoother;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/** Each upstream filter owns its samples. Only the two shared limits need per-train values. */
@Mixin(value = FSmoother.class, remap = false)
abstract class FSmootherMixin implements TrainVoice.Drive {
    @Unique private double yukisaki$limit;
    @Unique private double yukisaki$delta;
    @Unique private double yukisaki$gain;
    @Unique private double yukisaki$filtered;

    @Override
    public void yukisaki$limits(double limit, double delta, double gain) {
        yukisaki$limit = limit;
        yukisaki$delta = delta;
        yukisaki$gain = gain;
    }

    @ModifyExpressionValue(method = {"smoothF", "reloadF"}, at = @At(value = "FIELD", target = "Lcreatevvvfsim/FSmoother;max_speed:D"), require = 3)
    private double yukisaki$topSpeed(double original) { return yukisaki$limit > 0 ? yukisaki$limit : original; }

    @ModifyExpressionValue(method = "smoothF", at = @At(value = "FIELD", target = "Lcreatevvvfsim/FSmoother;max_acc:D"), require = 2)
    private double yukisaki$maxChange(double original) { return yukisaki$limit > 0 ? yukisaki$delta : original; }

    @ModifyVariable(method = "reloadF", at = @At("HEAD"), argsOnly = true)
    private double yukisaki$reset(double speed) {
        if (yukisaki$limit == 0) return speed;
        double initial = Math.min(speed, yukisaki$limit);
        yukisaki$traction(initial / yukisaki$limit, false);
        return initial;
    }

    @Override
    public double yukisaki$traction(double fraction, boolean remote) {
        double target = Math.min(1, fraction * yukisaki$gain);
        yukisaki$filtered = remote ? yukisaki$filtered + 0.1 * (target - yukisaki$filtered) : target;
        if (Math.abs(yukisaki$filtered - target) < 0.0001) yukisaki$filtered = target;
        return yukisaki$filtered;
    }
}
