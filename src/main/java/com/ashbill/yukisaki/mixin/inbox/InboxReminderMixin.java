package com.ashbill.yukisaki.mixin.inbox;

import cat.jiu.email.EmailMain;
import cat.jiu.email.element.Inbox;
import cat.jiu.email.util.SendDevEmail;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// On login the server sends counts. The local mailbox is only refreshed when opened.
@Mixin(value = SendDevEmail.class, remap = false)
abstract class InboxReminderMixin {
    @Redirect(method = "onClientTick", at = @At(value = "INVOKE", target = "Lcat/jiu/email/element/Inbox;getUnRead()I"))
    private static int yukisaki$unread(Inbox cached) {
        return EmailMain.getUnread();
    }

    @Redirect(method = "onClientTick", at = @At(value = "INVOKE", target = "Lcat/jiu/email/element/Inbox;getUnReceived()I"))
    private static int yukisaki$unclaimed(Inbox cached) {
        return EmailMain.getUnaccepted();
    }

    // Inbox queues this toast only when at least one count is positive.
    @Redirect(method = "onClientTick", at = @At(value = "NEW", target = "net/minecraft/client/gui/components/toasts/SystemToast"))
    private static SystemToast yukisaki$reminder(SystemToast.SystemToastIds type, Component title, Component message) {
        int unread = EmailMain.getUnread();
        Component summary = unread > 0
                ? Component.translatable("yukisaki.inbox.unread", unread)
                : Component.translatable("yukisaki.inbox.unclaimed");
        return new SystemToast(type, summary, Component.translatable("yukisaki.inbox.hint"));
    }
}
