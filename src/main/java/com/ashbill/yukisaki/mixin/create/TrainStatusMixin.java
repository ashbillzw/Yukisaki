package com.ashbill.yukisaki.mixin.create;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;

import com.simibubi.create.content.trains.entity.TrainStatus;


@Mixin(value = TrainStatus.class, remap = false)
public abstract class TrainStatusMixin {
    @Unique private int yukisaki$lastPrintedWarningTime = -100;
    @Unique private int yukisaki$collapsedWarnings = 0;

    @Inject(method = "doublePortal", at = @At("HEAD"), cancellable = true)
    private void yukisaki$silenceDoublePortalWarning(CallbackInfo ci) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        int currentTick = server.getTickCount();

        if (currentTick - yukisaki$lastPrintedWarningTime > 99) {
            String warningMessage = "[AshBill] double_portal warning suppressed.";
            if (yukisaki$collapsedWarnings > 0) {
                warningMessage += " +" + yukisaki$collapsedWarnings + " warnings collapsed.";
            }
            System.out.println(warningMessage);
            yukisaki$lastPrintedWarningTime = currentTick;
            yukisaki$collapsedWarnings = 0;
        }
        else {
            yukisaki$collapsedWarnings++;
        }
        ci.cancel();
    }
}
