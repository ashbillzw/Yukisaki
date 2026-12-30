package com.ashbill.yukisaki.mixin.watut;

import com.ashbill.yukisaki.time.SleepParticipants;
import com.corosus.watut.PlayerStatusManagerServer;
import com.corosus.watut.WatutMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayerStatusManagerServer.class, remap = false)
public abstract class IdleStateMixin {
    @Inject(method = "handleIdleState", at = @At("TAIL"))
    private void yukisaki$refreshSleep(Player player, int ticks, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer)
            SleepParticipants.report(serverPlayer, WatutMod.getPlayerStatusManagerServer().getStatus(player).isIdle());
    }
}
