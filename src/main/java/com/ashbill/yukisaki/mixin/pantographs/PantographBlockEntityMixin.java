package com.ashbill.yukisaki.mixin.pantographs;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntityType;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;

import de.mrjulsen.paw.blockentity.PantographBlockEntity;


@Mixin(value = PantographBlockEntity.class, remap = false)
public abstract class PantographBlockEntityMixin extends SmartBlockEntity {
    @Shadow private double catenaryWireHeight;
    @Unique private double yukisaki$prevCatenaryWireHeight = 0.0D;
    @Unique private int yukisaki$retractionBufferTicks = 0;

    public PantographBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @ModifyArg(
        method = "updateContraptionValues",
        at = @At(
            value = "INVOKE",
            target = "Lde/mrjulsen/paw/blockentity/PantographBlockEntity;setExpanded(Z)V"
        )
    )
    private boolean yukisaki$delayRetraction(boolean original) {
        if (original) {
            yukisaki$retractionBufferTicks = 5;
            yukisaki$prevCatenaryWireHeight = catenaryWireHeight;
            return true;
        }
        else if (yukisaki$retractionBufferTicks > 0) {
            yukisaki$retractionBufferTicks--;
            catenaryWireHeight = yukisaki$prevCatenaryWireHeight;
            return true;
        }
        return false;
    }
}
