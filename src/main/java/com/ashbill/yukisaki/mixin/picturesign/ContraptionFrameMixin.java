package com.ashbill.yukisaki.mixin.picturesign;

import com.ashbill.yukisaki.compat.picturesign.ContraptionPictures;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.render.ContraptionRenderInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ContraptionRenderInfo.class, remap = false)
public abstract class ContraptionFrameMixin {
    @Shadow @Final public Contraption contraption;

    // The matrices are only prepared for visible structures. Compute the picture extent first.
    @Inject(method = "beginFrame", at = @At("HEAD"))
    private void yukisaki$updatePictureBounds(CallbackInfo ci) {
        var entity = contraption.entity;
        if (entity instanceof ContraptionPictures.Carrier carrier) {
            carrier.yukisaki$setPictureBounds(ContraptionPictures.bounds(contraption));
        }
    }
}
