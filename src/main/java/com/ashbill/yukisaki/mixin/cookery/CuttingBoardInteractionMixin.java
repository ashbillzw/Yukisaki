package com.ashbill.yukisaki.mixin.cookery;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity;

@Pseudo
@Mixin(targets = "vectorwing.farmersdelight.common.block.CuttingBoardBlock$ToolCarvingEvent", remap = false)
public abstract class CuttingBoardInteractionMixin {
    // A place and take in the same server tick leave the slot unchanged, so there may
    // be no slot packet to undo a client-side carve. Predict the click result only.
    @Inject(method = "onSneakPlaceTool", at = @At(value = "INVOKE",
            target = "Lvectorwing/farmersdelight/common/block/entity/CuttingBoardBlockEntity;carveToolOnBoard(Lnet/minecraft/world/item/ItemStack;)Z"),
            cancellable = true)
    private static void yukisaki$awaitCarve(PlayerInteractEvent.RightClickBlock event, CallbackInfo ci,
                                            @Local CuttingBoardBlockEntity board) {
        if (!event.getLevel().isClientSide) return;
        var stack = event.getEntity().getMainHandItem();
        var tool = stack.getItem();
        if (!(tool instanceof TieredItem || tool instanceof TridentItem || tool instanceof ShearsItem)) return;
        if (stack.getCount() != 1 || !board.canAddItem(stack)) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        ci.cancel();
    }
}
