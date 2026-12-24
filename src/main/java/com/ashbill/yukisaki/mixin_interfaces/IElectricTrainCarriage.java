package com.ashbill.yukisaki.mixin_interfaces;

import java.util.Set;
import org.joml.Quaternionf;

import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;


public interface IElectricTrainCarriage {
    public boolean yukisaki$hasElectricity(Level level);
    public void yukisaki$setInitialRotation(Quaternionf initialRotation);
    public void yukisaki$setPantographs(Set<BlockPos> pantographs);
    public int yukisaki$getPantographCount();
}
