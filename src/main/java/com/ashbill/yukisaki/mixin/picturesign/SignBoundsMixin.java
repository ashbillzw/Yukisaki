package com.ashbill.yukisaki.mixin.picturesign;

import com.ashbill.yukisaki.compat.picturesign.PictureSignGeometry;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SignBlockEntity.class)
public abstract class SignBoundsMixin implements PictureSignGeometry.Source {
    @Unique private volatile PictureSignGeometry yukisaki$geometry;

    @Override
    public PictureSignGeometry yukisaki$pictureGeometry() {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;
        PictureSignGeometry geometry = yukisaki$geometry;
        if (geometry == null || !geometry.matches(sign)) {
            geometry = new PictureSignGeometry(sign);
            yukisaki$geometry = geometry;
        }
        return geometry.visible() ? geometry : null;
    }

    @ModifyReturnValue(method = "getRenderBoundingBox", at = @At("RETURN"), remap = false)
    private AABB yukisaki$includePictures(AABB original) {
        PictureSignGeometry geometry = yukisaki$pictureGeometry();
        return geometry == null ? original : geometry.includeIn(original);
    }
}
