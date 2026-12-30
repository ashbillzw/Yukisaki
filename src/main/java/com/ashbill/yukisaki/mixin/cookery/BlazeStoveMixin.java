package com.ashbill.yukisaki.mixin.cookery;

import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import vectorwing.farmersdelight.common.utility.ItemUtils;

@Pseudo
@Mixin(targets = "plus.dragons.createcentralkitchen.content.contraptions.blazeStove.BlazeStoveBlockEntity", remap = false)
public abstract class BlazeStoveMixin {
    // Farmer's Delight replaced the old empty check with the opposite predicate.
    @Redirect(method = "dropAll()V", at = @At(value = "INVOKE",
            target = "Lvectorwing/farmersdelight/common/utility/ItemUtils;isInventoryEmpty(Lnet/minecraftforge/items/IItemHandler;)Z"))
    private boolean yukisaki$isEmpty(IItemHandler inventory) {
        return !ItemUtils.doesInventoryHaveItems(inventory);
    }
}
