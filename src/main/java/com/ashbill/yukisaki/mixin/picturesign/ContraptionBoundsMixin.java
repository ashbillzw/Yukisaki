package com.ashbill.yukisaki.mixin.picturesign;

import com.ashbill.yukisaki.compat.picturesign.ContraptionPictures;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AbstractContraptionEntity.class)
public abstract class ContraptionBoundsMixin extends Entity implements ContraptionPictures.Carrier {
    @Unique private volatile AABB yukisaki$pictureBounds;

    protected ContraptionBoundsMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public void yukisaki$setPictureBounds(AABB bounds) {
        yukisaki$pictureBounds = bounds;
    }

    // Create, the entity renderer and occlusion queries share this render-only box.
    @Override
    public AABB getBoundingBoxForCulling() {
        AABB body = super.getBoundingBoxForCulling();
        AABB pictures = yukisaki$pictureBounds;
        return pictures == null ? body : body.minmax(pictures);
    }
}
