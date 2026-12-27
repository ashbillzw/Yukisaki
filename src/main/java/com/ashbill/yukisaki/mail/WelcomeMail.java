package com.ashbill.yukisaki.mail;

import cat.jiu.core.util.element.Text;
import cat.jiu.email.element.Email;
import cat.jiu.email.element.EmailSenderGroup;
import cat.jiu.email.element.Inbox;
import com.ashbill.yukisaki.config.YukisakiConfig.Attachment;
import com.ashbill.yukisaki.config.YukisakiConfig.Letter;
import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import vazkii.patchouli.api.PatchouliAPI;

public final class WelcomeMail {
    public static boolean deliver(ServerPlayer player, Letter template) {
        if (template == null) return false;
        try {
            List<ItemStack> items = template.attachments().stream().map(entry -> stack(player, entry)).toList();
            if (items.stream().anyMatch(ItemStack::isEmpty)) {
                LogUtils.getLogger().error("Invalid welcome attachment for {}", template.title());
                return false;
            }
            var letter = new Email(new Text(template.title()), new Text(template.sender())).setCreateTimeToNow();
            for (String line : template.body()) letter.addMessage(line);
            letter.addItems(items);
            return PlayerMail.save(player, player.getUUID(), letter, EmailSenderGroup.SYSTEM);
        } catch (RuntimeException ex) {
            LogUtils.getLogger().error("Welcome mail failed for {}", player.getUUID(), ex);
            return false;
        }
    }

    private static ItemStack stack(ServerPlayer player, Attachment entry) {
        if (entry.book() != null) {
            if (!ModList.get().isLoaded("patchouli")) return ItemStack.EMPTY;
            var book = new ResourceLocation(entry.book());
            // Patchouli also creates a non-empty stack for an unknown book ID.
            var definition = book.withPath("patchouli_books/" + book.getPath() + "/book.json");
            if (player.server.getResourceManager().getResource(definition).isEmpty()) return ItemStack.EMPTY;
            return PatchouliAPI.get().getBookStack(book);
        }
        var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(entry.item()));
        if (item == null) return ItemStack.EMPTY;
        var stack = new ItemStack(item, entry.count().intValueExact());
        return stack.getCount() <= stack.getMaxStackSize() ? stack : ItemStack.EMPTY;
    }

    // Inbox saves immediately. The UUID receipt in the world may lag behind after a crash.
    static boolean alreadyDelivered(Inbox inbox, Email letter) {
        for (long id : inbox.getEmailIDs()) {
            var previous = inbox.getEmail(id);
            if (previous.hasAttachments() && previous.getSender().getText().equals(letter.getSender().getText())
                    && previous.getTitle().getText().equals(letter.getTitle().getText())) return true;
        }
        return false;
    }
}
