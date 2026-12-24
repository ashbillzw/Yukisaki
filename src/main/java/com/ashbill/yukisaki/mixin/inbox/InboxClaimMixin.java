package com.ashbill.yukisaki.mixin.inbox;

import cat.jiu.email.EmailAPI;
import cat.jiu.email.EmailMain;
import cat.jiu.email.element.Email;
import cat.jiu.email.net.msg.MsgReceiveEmail;
import cat.jiu.email.ui.gui.GuiInbox;
import cat.jiu.email.ui.gui.component.EmailListWidget;
import com.ashbill.yukisaki.ItemPayout;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GuiInbox.class, remap = false)
abstract class InboxClaimMixin {
    @Shadow private Button acceptEmailBtn;
    @Shadow private boolean deleteEmailOverlay;
    @Shadow private EmailListWidget emailList;
    @Shadow public abstract long getCurrentEmailID();
    @Shadow public abstract Email getCurrentEmail();
    @Shadow public abstract void setCurrentEmail(long id);
    @Shadow public abstract void setTip(Component tip);

    @Unique private final Set<Long> yukisaki$pending = new HashSet<>();
    @Unique private long yukisaki$deadline;
    @Unique private boolean yukisaki$disabled;

    @Unique
    private static boolean yukisaki$unclaimed(Email mail) {
        return mail != null && mail.hasAttachments() && !mail.isReceived();
    }

    @Unique
    private boolean yukisaki$blocked(Email mail, boolean notify) {
        var player = Minecraft.getInstance().player;
        if (player == null) return true;
        if (!mail.hasItems() || ItemPayout.canDrop(player)) return false;
        if (notify) setTip(Component.translatable("yukisaki.payout.spectator"));
        return true;
    }

    // The Enter shortcut invokes onPress even when the button is hidden. Never run
    // Inbox's optimistic receive() or its unconditional counter decrement.
    @Inject(method = "lambda$initButtons$17", at = @At("HEAD"), cancellable = true)
    private void yukisaki$claim(Button button, CallbackInfo ci) {
        ci.cancel();
        var mail = getCurrentEmail();
        if (!button.visible || !button.active || !yukisaki$pending.isEmpty()
                || !yukisaki$unclaimed(mail) || yukisaki$blocked(mail, true)) return;
        long id = getCurrentEmailID();
        yukisaki$pending.add(id);
        yukisaki$deadline = Util.getMillis() + 5000;
        EmailMain.NETWORK.sendMessageToServer(new MsgReceiveEmail.Receive(id));
    }

    @Inject(method = "lambda$initFunctionMenu$20", at = @At("HEAD"), cancellable = true)
    private void yukisaki$claimAll(CallbackInfo ci) {
        ci.cancel();
        if (!yukisaki$pending.isEmpty()) return;
        var ids = new HashSet<Long>();
        for (long id : GuiInbox.INBOX.getEmailIDs()) {
            var mail = GuiInbox.INBOX.getEmail(id);
            if (!yukisaki$unclaimed(mail)) continue;
            if (yukisaki$blocked(mail, true)) return;
            ids.add(id);
        }
        if (ids.isEmpty()) return;
        yukisaki$pending.addAll(ids);
        yukisaki$deadline = Util.getMillis() + 5000;
        EmailMain.NETWORK.sendMessageToServer(new MsgReceiveEmail.All());
    }

    // Delete implicitly collects unclaimed items, including via the keyboard.
    @Inject(method = "lambda$initButtons$16", at = @At("HEAD"), cancellable = true)
    private void yukisaki$delete(Button button, CallbackInfo ci) {
        var mail = getCurrentEmail();
        if (!button.visible || !button.active || !GuiInbox.INBOX.hasEmail(getCurrentEmailID())
                || mail == null || !mail.isDeletable()
                || yukisaki$pending.contains(getCurrentEmailID())
                || (yukisaki$unclaimed(mail) && yukisaki$blocked(mail, true))) {
            deleteEmailOverlay = false;
            ci.cancel();
        }
    }

    @Inject(method = "lambda$initFunctionMenu$19", at = @At("HEAD"), cancellable = true)
    private void yukisaki$deleteRead(CallbackInfo ci) {
        if (GuiInbox.INBOX.isEmptyInbox() || !yukisaki$pending.isEmpty()) ci.cancel();
    }

    @Inject(method = "addEmail", at = @At("RETURN"))
    private void yukisaki$confirmed(long id, Email mail, CallbackInfo ci) {
        yukisaki$pending.remove(id);
        if (getCurrentEmailID() == id) acceptEmailBtn.visible = yukisaki$unclaimed(mail);
        // A batch echoes one replacement per ID. Count once on the last reply.
        if (yukisaki$pending.isEmpty()) yukisaki$recount();
    }

    @Unique
    private static void yukisaki$recount() {
        EmailAPI.setAccept(GuiInbox.INBOX.getUnRead(), GuiInbox.INBOX.getUnReceived());
    }

    @Inject(method = "refresh()V", at = @At("RETURN"))
    private static void yukisaki$keepCachedCounts(CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof GuiInbox) yukisaki$recount();
    }

    @Inject(method = "lambda$initButtons$10", at = @At("RETURN"))
    private void yukisaki$manualRefresh(CallbackInfo ci) {
        yukisaki$recount();
    }

    @Inject(method = "updataData", at = @At("TAIL"))
    private void yukisaki$update(CallbackInfo ci) {
        if (!yukisaki$pending.isEmpty() && Util.getMillis() >= yukisaki$deadline) {
            // Old servers don't echo the result. Fetch only missing IDs, never retry a payout.
            if (yukisaki$pending.contains(getCurrentEmailID())) setCurrentEmail(-1);
            yukisaki$invalidate();
            emailList.refreshList();
            GuiInbox.refresh();
        }
        var mail = getCurrentEmail();
        boolean disable = acceptEmailBtn.visible && yukisaki$unclaimed(mail)
                && (!yukisaki$pending.isEmpty() || yukisaki$blocked(mail, !yukisaki$disabled));
        if (disable && acceptEmailBtn.active) {
            acceptEmailBtn.active = false;
            yukisaki$disabled = true;
        } else if (!disable && yukisaki$disabled) {
            acceptEmailBtn.active = true;
            yukisaki$disabled = false;
        }
    }

    @Inject(method = {"m_7379_", "onClose"}, at = @At("HEAD"))
    private void yukisaki$closing(CallbackInfo ci) {
        if (!yukisaki$pending.isEmpty()) yukisaki$recount();
        yukisaki$invalidate();
    }

    @Unique
    private void yukisaki$invalidate() {
        for (long id : yukisaki$pending) GuiInbox.INBOX.deleteEmail(id);
        yukisaki$pending.clear();
    }
}
