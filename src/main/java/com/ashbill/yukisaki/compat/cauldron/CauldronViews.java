package com.ashbill.yukisaki.compat.cauldron;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Local views for audited callers; never changes the block in the world. */
public final class CauldronViews {
    public static BlockState heat(BlockGetter world, BlockPos pos) {
        if (containsLava(world, pos))
            return Blocks.LAVA_CAULDRON.defaultBlockState();
        return HeatSources.view(world, pos);
    }
    public static boolean containsLava(BlockGetter world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof MilkAccess tank
                && tank.yukisaki$content().equals("lava") && tank.yukisaki$milkAmount() > 0;
    }
    public static BlockState tap(Level world, BlockPos pos) {
        var tank = MilkIntegration.tank(world, pos);
        if (tank != null && tank.yukisaki$milkAmount() > 0) {
            if (tank.yukisaki$content().equals("water"))
                return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, tank.yukisaki$milkAmount() == 1000 ? 3 : 1);
            if (tank.yukisaki$content().equals("lava") && tank.yukisaki$milkAmount() == 1000)
                return Blocks.LAVA_CAULDRON.defaultBlockState();
        }
        return world.getBlockState(pos);
    }
}
