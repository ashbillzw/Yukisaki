package com.ashbill.yukisaki.mixin.maid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.server.level.ServerPlayer;

import com.github.tartaricacid.touhoulittlemaid.network.message.MaidConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.MaidModelMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.MaidSubConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.RefreshMaidBrainMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.RequestEffectMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.SetMaidSoundIdMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.ToggleTabMessage;
import com.github.tartaricacid.touhoulittlemaid.network.message.YsmMaidModelMessage;

import com.ashbill.yukisaki.AdminIsOwner;


@Mixin(
    value = {
        MaidConfigMessage.class,
        MaidModelMessage.class,
        MaidSubConfigMessage.class,
        MaidTaskMessage.class,
        RefreshMaidBrainMessage.class,
        RequestEffectMessage.class,
        SetMaidSoundIdMessage.class,
        ToggleTabMessage.class,
        YsmMaidModelMessage.class
    },
    remap = false
)
public abstract class MaidMessageMixin {
    
    @ModifyExpressionValue(
        method = "/^lambda\\$handle\\$\\d+$/", // lambda$handle$<int>
        at = @At(
            value = "INVOKE",
            target = "Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;isOwnedBy(Lnet/minecraft/world/entity/LivingEntity;)Z",
            remap = true
        )
    )
    private static boolean yukisaki$allowAdminConfigMaid(boolean original, @Local ServerPlayer sender) {
        return AdminIsOwner.yukisaki$adminIsOwner(original, sender);
    }
}
