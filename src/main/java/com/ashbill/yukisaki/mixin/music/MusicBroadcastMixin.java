package com.ashbill.yukisaki.mixin.music;

import com.ashbill.yukisaki.schedule.music.MusicBroadcast;
import com.github.tartaricacid.netmusic.network.NetworkHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = NetworkHandler.class, remap = false)
public abstract class MusicBroadcastMixin {
    @Inject(method = "sendToNearby(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Ljava/lang/Object;)V",
            at = @At("HEAD"), cancellable = true)
    private static void yukisaki$send(Level level, BlockPos pos, Object message, CallbackInfo ci) {
        if (level instanceof ServerLevel server && MusicBroadcast.route(server, pos, message)) ci.cancel();
    }
}
