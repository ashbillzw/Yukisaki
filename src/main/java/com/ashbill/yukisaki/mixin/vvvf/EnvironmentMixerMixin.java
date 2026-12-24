package com.ashbill.yukisaki.mixin.vvvf;

import com.ashbill.yukisaki.compat.vvvf.StereoMix;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import createvvvfsim.TrainData;
import mixer.PerfectedMixer;
import mixer.RemasteredMixer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {RemasteredMixer.class, PerfectedMixer.class}, remap = false)
abstract class EnvironmentMixerMixin {
    @Unique private TrainData yukisaki$voice;
    @Unique private int yukisaki$frame;

    // Upstream starts one dry block after the mute check, then advances the reverb tails.
    @Redirect(method = "handle", at = @At(value = "INVOKE", target = "Lcreatevvvfsim/TrainData;setStep(I)V"))
    private void startBlock(TrainData voice, int size) {
        yukisaki$voice = voice;
        yukisaki$frame = 0;
        voice.setStep(size);
    }

    @ModifyExpressionValue(method = "handle", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lsignal/Lowpass;process(DD)D"))
    private double separateDry(double filtered) {
        StereoMix.pan(yukisaki$voice, yukisaki$frame++, filtered * yukisaki$voice.current_env.gain);
        return 0;
    }

    @Inject(method = "handle", at = @At("RETURN"))
    private void releaseVoice(CallbackInfo ci) { yukisaki$voice = null; }
}
