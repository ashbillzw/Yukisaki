package com.ashbill.yukisaki.mixin.watut;

import com.ashbill.yukisaki.time.SleepParticipants;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SleepStatus.class)
public abstract class SleepStatusMixin {
    @ModifyVariable(method = {"update", "areEnoughDeepSleeping"}, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private List<ServerPlayer> yukisaki$activePlayers(List<ServerPlayer> players) {
        return SleepParticipants.active(players);
    }
}
