package com.ashbill.yukisaki.mixin.vanilla;

import com.ashbill.yukisaki.config.YukisakiConfig;
import java.nio.file.Files;
import net.minecraft.network.chat.Component;
import static com.ashbill.yukisaki.mixin.vanilla.PlayerListMixin.yukisaki$withReason;

public final class WhitelistMessageTest {
    public static void main(String[] args) throws Exception {
        var file = Files.createTempFile("yukisaki-whitelist", ".json");
        try {
            var denied = Component.translatable("multiplayer.disconnect.not_whitelisted");
            for (String json : new String[] {"{}", "{\"maintenanceReason\":\"  \"}", "{\"maintenanceReason\":true}"}) {
                Files.writeString(file, json);
                if (yukisaki$withReason(denied, YukisakiConfig.load(file).maintenanceReason()) != denied)
                    throw new AssertionError("Expected vanilla whitelist message");
            }
            Files.writeString(file, "{\"maintenanceReason\":\"1.6服务端测试。\"}");
            String reason = YukisakiConfig.load(file).maintenanceReason();
            for (Component other : new Component[] {null, Component.literal("custom"),
                    Component.translatable("multiplayer.disconnect.banned"),
                    Component.translatable("multiplayer.disconnect.server_full")})
                if (yukisaki$withReason(other, reason) != other) throw new AssertionError("Changed unrelated result");
            Component message = yukisaki$withReason(denied, reason);
            if (!"【维护中】1.6服务端测试。".equals(message.getString())) throw new AssertionError(message);
            System.out.println(message.getString());
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
