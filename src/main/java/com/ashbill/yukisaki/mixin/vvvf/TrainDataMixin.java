package com.ashbill.yukisaki.mixin.vvvf;

import com.ashbill.yukisaki.compat.vvvf.TrainVoice;
import createvvvfsim.TrainData;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = TrainData.class, remap = false)
abstract class TrainDataMixin {
    @ModifyArg(method = "set", at = @At(value = "INVOKE", target = "Lgenengine/VVVFSoundGen;setAmp(D)V"))
    private double yukisaki$motorGain(double amplitude) {
        return (Object) this instanceof TrainVoice voice ? amplitude * voice.motorTrim : amplitude;
    }

    @ModifyArg(method = "set", at = @At(value = "INVOKE", target = "Lgenengine/VVVFSoundGen;setF(D)V"))
    private double yukisaki$motorPitch(double fraction) {
        if (!((Object) this instanceof TrainVoice voice)) return fraction;
        var drive = (TrainVoice.Drive) voice.f_smoother;
        return drive.yukisaki$traction(fraction, !Minecraft.getInstance().hasSingleplayerServer());
    }
}
