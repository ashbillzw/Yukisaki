package com.ashbill.yukisaki.mixin.vvvf;

import com.ashbill.yukisaki.compat.vvvf.StereoMix;
import com.llamalad7.mixinextras.sugar.Local;
import createvvvfsim.TrainData;
import genengine.SoundEngine;
import java.nio.ByteBuffer;
import java.util.List;
import mixer.Mixer;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import utils.ALlib;

@Mixin(value = SoundEngine.class, remap = false)
abstract class SoundEngineMixin {
    @Shadow private static double current_amp;

    // Restarting an underrun makes queued completions stale. Do not advance the mixer for them.
    @Inject(method = "mixTask", at = @At(value = "INVOKE", target = "Lutils/ALlib;feed(Ljava/nio/ByteBuffer;)V"),
            cancellable = true, require = 1, allow = 1)
    private static void yukisaki$skipStaleCompletion(CallbackInfo ci) {
        int source = ALlib.source_id;
        if (!AL10.alIsSource(source) || AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED) == 0) ci.cancel();
    }

    @Redirect(method = "mixLoop", at = @At(value = "INVOKE", target = "Lmixer/Mixer;handle([DLjava/util/List;)V"))
    private static void render(Mixer mixer, double[] mono, List<TrainData> voices) {
        StereoMix.render(mixer, mono, voices);
    }

    @Redirect(method = "mixLoop", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/nio/ByteBuffer;putShort(S)Ljava/nio/ByteBuffer;"))
    private static ByteBuffer left(ByteBuffer buffer, short ignored, @Local(index = 3) int i) {
        return buffer.putShort(StereoMix.sample(i, false, current_amp));
    }

    @Redirect(method = "mixLoop", at = @At(value = "INVOKE", ordinal = 1,
            target = "Ljava/nio/ByteBuffer;putShort(S)Ljava/nio/ByteBuffer;"))
    private static ByteBuffer right(ByteBuffer buffer, short ignored, @Local(index = 3) int i) {
        return buffer.putShort(StereoMix.sample(i, true, current_amp));
    }
}
