package com.ashbill.yukisaki.mixin.vvvf;

import com.ashbill.yukisaki.compat.vvvf.TrainVoice;
import genengine.VVVFSoundGen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import vvvfsimulator.data.vvvf.Struct;

@Mixin(value = VVVFSoundGen.class, remap = false)
abstract class MotorPresetMixin implements TrainVoice.Preset {
    @Unique private Struct yukisaki$preset;

    @Override public void yukisaki$setPreset(Struct preset) { yukisaki$preset = preset; }

    @Redirect(method = "mixTo", at = @At(value = "FIELD",
            target = "Lgenengine/VVVFSoundGen;vvvf_config:Lvvvfsimulator/data/vvvf/Struct;"))
    private Struct perTrainPreset() { return yukisaki$preset; }
}
