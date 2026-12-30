package com.ashbill.yukisaki.mixin.cookery;

import com.llamalad7.mixinextras.sugar.Local;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import snownee.jade.addon.universal.ItemStorageProvider;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.view.ViewGroup;
import vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity;

@Mixin(value = ItemStorageProvider.class, remap = false)
public abstract class CuttingBoardJadeMixin {
    // Jade may reuse a sample taken between place and take. Only render a sample
    // matching the server-synced single slot. Keep Jade's permissions and payload.
    @ModifyVariable(method = "getClientGroups", at = @At("HEAD"), argsOnly = true)
    private List<ViewGroup<ItemStack>> yukisaki$checkBoard(List<ViewGroup<ItemStack>> groups,
                                                           @Local(argsOnly = true) Accessor<?> accessor) {
        if (accessor instanceof BlockAccessor block && block.getBlockEntity() instanceof CuttingBoardBlockEntity board) {
            var current = board.getStoredItem();
            if (current.isEmpty()) return List.of();
            for (var group : groups) {
                for (var item : group.views) {
                    if (!ItemStack.isSameItem(current, item)) return List.of();
                }
            }
        }
        return groups;
    }
}
