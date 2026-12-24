package com.ashbill.yukisaki;

import net.minecraft.world.entity.player.Player;


public class AdminIsOwner {
    public static boolean yukisaki$adminIsOwner(boolean original, Player playerIn) {
        return original || playerIn.hasPermissions(2);
    }
}
