package com.ashbill.yukisaki.compat.picturesign;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.foundation.utility.AnimationTickHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class ContraptionPictures {
    public interface Carrier {
        void yukisaki$setPictureBounds(AABB bounds);
    }

    private ContraptionPictures() {}

    public static AABB bounds(Contraption contraption) {
        var entity = contraption.entity;
        if (!entity.isAliveOrStale() || !entity.isReadyForRender()) return null;

        // Use Create's portal-filtered collection. No pose work for structures without pictures.
        Matrix4f model = null;
        Vector3f min = null, max = null, point = null;
        float partial = 0;
        for (BlockEntity block : contraption.getSpecialRenderedBEs()) {
            if (!(block instanceof PictureSignGeometry.Source source)) continue;
            PictureSignGeometry picture = source.yukisaki$pictureGeometry();
            if (picture == null) continue;
            if (model == null) {
                partial = AnimationTickHolder.getPartialTicks();
                PoseStack pose = new PoseStack();
                entity.applyLocalTransforms(pose, partial);
                model = pose.last().pose();
                min = new Vector3f(Float.POSITIVE_INFINITY);
                max = new Vector3f(Float.NEGATIVE_INFINITY);
                point = new Vector3f();
            }
            BlockPos pos = block.getBlockPos();
            for (Vector3f corner : picture.corners) {
                point.set(corner).add(pos.getX(), pos.getY(), pos.getZ());
                model.transformPosition(point);
                if (!point.isFinite()) return null;
                min.min(point);
                max.max(point);
            }
        }
        if (model == null) return null;
        // Match ContraptionRenderInfo.setupMatrices, adding the world translation in doubles.
        return new AABB(min.x, min.y, min.z, max.x, max.y, max.z).inflate(0.001).move(
                Mth.lerp(partial, entity.xOld, entity.getX()),
                Mth.lerp(partial, entity.yOld, entity.getY()),
                Mth.lerp(partial, entity.zOld, entity.getZ()));
    }
}
