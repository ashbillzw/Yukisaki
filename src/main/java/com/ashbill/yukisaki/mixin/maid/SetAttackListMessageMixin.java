package com.ashbill.yukisaki.mixin.maid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.server.level.ServerPlayer;

import com.github.tartaricacid.touhoulittlemaid.network.message.SetAttackListMessage;

import com.ashbill.yukisaki.AdminIsOwner;


@Mixin(value = SetAttackListMessage.class, remap = false)
public abstract class SetAttackListMessageMixin {
    
    @ModifyExpressionValue(
        method = "writeList",
        at = @At(
            value = "INVOKE",
            target = "Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;isOwnedBy(Lnet/minecraft/world/entity/LivingEntity;)Z",
            remap = true
        )
    )
    private static boolean yukisaki$allowAdminCommandMaidAttack(boolean original, @Local ServerPlayer sender) {
        return AdminIsOwner.yukisaki$adminIsOwner(original, sender);
    }
}
