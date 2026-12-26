package com.ashbill.yukisaki.server;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public final class WhitelistMessage {
    private WhitelistMessage() {}

    public interface Source {
        String yukisaki$whitelistReason();
    }

    public static Component withReason(Component result, String reason) {
        if (result == null || reason.isBlank() || !(result.getContents() instanceof TranslatableContents text)
                || !"multiplayer.disconnect.not_whitelisted".equals(text.getKey())) return result;
        return Component.translatableWithFallback("yukisaki.maintenance", "【维护中】%s", reason);
    }
}
