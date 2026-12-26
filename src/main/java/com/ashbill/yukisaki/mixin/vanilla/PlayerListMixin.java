package com.ashbill.yukisaki.mixin.vanilla;

import com.ashbill.yukisaki.config.YukisakiConfig;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import net.minecraft.network.chat.Component;
import com.ashbill.yukisaki.server.WhitelistMessage;
import net.minecraft.server.players.PlayerList;
import net.minecraftforge.fml.loading.FMLPaths;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerList.class)
abstract class PlayerListMixin implements WhitelistMessage.Source {
    @Unique private final String yukisaki$reason = yukisaki$loadReason();

    @Unique
    private static String yukisaki$loadReason() {
        try {
            return YukisakiConfig.load(YukisakiConfig.mainFile(FMLPaths.CONFIGDIR.get())).maintenanceReason();
        } catch (IOException e) {
            LogUtils.getLogger().warn("Cannot read maintenanceReason, using vanilla whitelist message", e);
            return "";
        }
    }

    @Override
    public String yukisaki$whitelistReason() {
        return yukisaki$reason;
    }

    @ModifyReturnValue(method = "canPlayerLogin", at = @At("RETURN"))
    private Component yukisaki$whitelistMessage(Component result) {
        return WhitelistMessage.withReason(result, yukisaki$reason);
    }
}
