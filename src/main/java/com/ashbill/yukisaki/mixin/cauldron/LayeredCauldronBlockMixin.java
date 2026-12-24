package com.ashbill.yukisaki.mixin.cauldron;

import com.ashbill.yukisaki.compat.cauldron.MilkIntegration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LayeredCauldronBlock.class, remap = false)
public abstract class LayeredCauldronBlockMixin {
    @Inject(method = "m_153559_", at = @At("HEAD"), cancellable = true)
    private static void yukisaki$consumeWater(BlockState state, Level world, BlockPos pos, CallbackInfo ci) {
        var tank = MilkIntegration.tank(world, pos);
        if (tank == null || !tank.yukisaki$content().equals("water")) return;
        if (!world.isClientSide && tank.yukisaki$milkAmount() >= 250) {
            tank.yukisaki$setMilkAmount(tank.yukisaki$milkAmount() - 250);
            world.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(world.getBlockState(pos)));
        }
        ci.cancel();
    }
}
