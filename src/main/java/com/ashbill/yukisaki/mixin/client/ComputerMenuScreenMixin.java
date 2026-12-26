package com.ashbill.yukisaki.mixin.client;

import com.ashbill.yukisaki.disc.VoiceCatalog;
import com.ashbill.yukisaki.disc.client.VoicePicker;
import com.ashbill.yukisaki.disc.client.DiscClient;
import com.ashbill.yukisaki.disc.client.LocalAudioDuration;
import com.ashbill.yukisaki.disc.client.DiscSourceRow;
import com.github.tartaricacid.netmusic.client.gui.ComputerMenuScreen;
import com.github.tartaricacid.netmusic.inventory.ComputerMenu;
import com.github.tartaricacid.netmusic.item.ItemMusicCD;
import com.github.tartaricacid.netmusic.item.ItemMusicCD.SongInfo;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ComputerMenuScreen.class, remap = false)
public abstract class ComputerMenuScreenMixin extends AbstractContainerScreen<ComputerMenu> implements VoicePicker.Host {
    @Shadow private EditBox urlTextField;
    @Shadow private EditBox nameTextField;
    @Shadow private EditBox timeTextField;
    @Shadow private Checkbox readOnlyButton;
    @Shadow private Component tips;

    @Unique private Button yukisaki$craft;
    @Unique private VoicePicker yukisaki$picker;
    @Unique private boolean yukisaki$ignoreRelease;
    @Unique private String[] yukisaki$draft;
    @Unique private boolean yukisaki$draftLock;
    @Unique private boolean yukisaki$picking;
    @Unique private boolean yukisaki$startedEmpty;
    @Unique private Path yukisaki$file;
    @Unique private int yukisaki$previewId;
    @Unique private long yukisaki$statusSince;
    @Unique private String yukisaki$lastStatus = "";
    @Unique private boolean yukisaki$awaitTime;
    @Unique private ItemStack yukisaki$source = ItemStack.EMPTY;
    @Unique private SongInfo yukisaki$copyPreview;

    protected ComputerMenuScreenMixin(ComputerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = {"m_7856_", "init"}, at = @At("RETURN"))
    private void yukisaki$init(CallbackInfo ci) {
        for (var child : children()) {
            if (child instanceof Button button && button.getY() == topPos + 78) {
                yukisaki$craft = button;
                break;
            }
        }
        if (yukisaki$picker == null) yukisaki$voices(VoiceCatalog.EMPTY);
        if (yukisaki$speech()) urlTextField.setMaxLength(400);
        urlTextField.setResponder(value -> {
            if (yukisaki$speech()) yukisaki$resetTime();
        });
    }

    @Override
    public void yukisaki$voices(VoiceCatalog catalog) {
        yukisaki$picker = new VoicePicker(catalog);
    }

    @Unique
    private boolean yukisaki$open() {
        return yukisaki$picker.open;
    }

    @Unique
    private void yukisaki$chosen(String before) {
        yukisaki$craft.playDownSound(minecraft.getSoundManager());
        if (!before.equals(yukisaki$picker.id())) yukisaki$resetTime();
    }

    @Unique
    private void yukisaki$resetTime() {
        yukisaki$awaitTime = false;
        timeTextField.setValue("");
    }

    @Unique
    private boolean yukisaki$speech() {
        return yukisaki$draft != null && yukisaki$file == null && yukisaki$source.isEmpty();
    }

    @Unique
    private boolean yukisaki$busy() {
        return yukisaki$picking || switch (DiscClient.status()) {
            case "busy", "upload", "convert" -> true;
            default -> false;
        };
    }

    @Unique
    private SongInfo yukisaki$carried() {
        ItemStack hand = menu.getCarried();
        if (hand.isEmpty() || ItemStack.isSameItemSameTags(hand, yukisaki$source)) return null;
        return ItemMusicCD.getSongInfo(hand);
    }

    @Unique
    private void yukisaki$select(Path file, SongInfo copy) {
        if (yukisaki$draft == null) {
            yukisaki$draft = new String[]{urlTextField.getValue(), nameTextField.getValue(), timeTextField.getValue()};
            yukisaki$draftLock = readOnlyButton.selected();
        } else {
            DiscClient.cancel();
        }
        setFocused(null);
        tips = Component.empty();
        yukisaki$awaitTime = false;
        int preview = ++yukisaki$previewId;
        yukisaki$file = file;
        yukisaki$source = copy == null ? ItemStack.EMPTY : menu.getCarried().copy();
        urlTextField.setValue("");
        nameTextField.setValue("");
        timeTextField.setValue("");
        if (copy != null) {
            nameTextField.setValue(copy.songName);
            timeTextField.setValue(Integer.toString(copy.songTime));
            if (readOnlyButton.selected() != copy.readOnly) readOnlyButton.onPress();
            DiscClient.copy();
        } else if (file != null) {
            String name = file.getFileName().toString();
            int dot = name.lastIndexOf('.');
            nameTextField.setValue(dot > 0 ? name.substring(0, dot) : name);
            if (DiscSourceRow.accepts(file)) {
                CompletableFuture.supplyAsync(() -> LocalAudioDuration.preview(file)).thenAcceptAsync(seconds -> {
                    if (minecraft.screen == this && preview == yukisaki$previewId && !seconds.isEmpty())
                        timeTextField.setValue(seconds);
                }, minecraft);
            }
        } else {
            urlTextField.setMaxLength(400);
            setFocused(urlTextField);
        }
    }

    @Unique
    private void yukisaki$cancel() {
        DiscClient.cancel();
        setFocused(null);
        tips = Component.empty();
        urlTextField.setMaxLength(32500);
        urlTextField.setValue(yukisaki$draft[0]);
        nameTextField.setValue(yukisaki$draft[1]);
        timeTextField.setValue(yukisaki$draft[2]);
        if (readOnlyButton.selected() != yukisaki$draftLock) readOnlyButton.onPress();
        yukisaki$awaitTime = false;
        yukisaki$previewId++;
        yukisaki$file = null;
        yukisaki$source = ItemStack.EMPTY;
        yukisaki$draft = null;
    }

    @Unique
    private void yukisaki$browse() {
        yukisaki$picking = true;
        String title = Component.translatable("yukisaki.disc.pick").getString();
        CompletableFuture.supplyAsync(() -> DiscSourceRow.browse(title)).whenCompleteAsync((path, error) -> {
            yukisaki$picking = false;
            if (minecraft.screen != this) return;
            if (error != null) tips = Component.translatable("yukisaki.disc.upload_failed");
            else if (path != null) yukisaki$select(path, null);
        }, minecraft);
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (DiscClient.available() && yukisaki$draft == null && !yukisaki$busy() && paths.size() == 1
                && paths.get(0).getFileName() != null) {
            yukisaki$select(paths.get(0), null);
        }
    }

    @Inject(method = {"m_6375_", "mouseClicked"}, at = @At("HEAD"), cancellable = true)
    private void yukisaki$click(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        // The rendered hover slot can lag a fast press. Only a fresh pickup may select on release.
        yukisaki$startedEmpty = button == 0 && menu.getCarried().isEmpty();
        double x = mouseX - leftPos, y = mouseY - topPos;
        yukisaki$ignoreRelease = false;
        if (yukisaki$open() || (yukisaki$speech() && VoicePicker.toggle(x, y))) {
            yukisaki$ignoreRelease = true;
            if (yukisaki$open() || (!yukisaki$busy() && menu.getCarried().isEmpty())) {
                String before = yukisaki$picker.id();
                if (yukisaki$picker.click(x, y, button)) {
                    setFocused(null);
                    yukisaki$chosen(before);
                }
            }
            cir.setReturnValue(true);
            return;
        }
        if (!DiscClient.available() || x < 7 || x >= 142 || y < 13 || y >= 31 || button != 0) return;
        SongInfo copy = yukisaki$carried();
        if (yukisaki$busy()) {
            if (yukisaki$draft != null && x >= 124) yukisaki$cancel();
            cir.setReturnValue(true);
            return;
        }
        if (copy != null) yukisaki$select(null, copy);
        else if (yukisaki$draft == null && x >= 124) yukisaki$browse();
        else if (yukisaki$draft == null && x >= 106) yukisaki$select(null, null);
        else if (yukisaki$draft != null && x >= 124) yukisaki$cancel();
        else return;
        yukisaki$craft.playDownSound(minecraft.getSoundManager());
        cir.setReturnValue(true);
    }

    @Inject(method = "handleCraftButton", at = @At("HEAD"), cancellable = true)
    private void yukisaki$craftDisc(CallbackInfo ci) {
        if (yukisaki$draft == null) return; // URL burns still use the original packet and validation.
        ci.cancel();
        if (!DiscClient.available() || !yukisaki$craft.active || yukisaki$busy() || yukisaki$open()) return;
        yukisaki$awaitTime = yukisaki$source.isEmpty();
        yukisaki$lastStatus = "";
        String name = nameTextField.getValue().strip();
        if (!yukisaki$source.isEmpty()) DiscClient.duplicate();
        else if (yukisaki$file != null) DiscClient.upload(yukisaki$file, name, readOnlyButton.selected());
        else DiscClient.speech(urlTextField.getValue().strip(),
                    name, readOnlyButton.selected(), yukisaki$picker.id());
    }

    @Unique
    private boolean yukisaki$valid() {
        if (nameTextField.getValue().isBlank() || menu.getSlot(1).hasItem()) return false;
        if (yukisaki$speech() && (urlTextField.getValue().isBlank() || DiscClient.cooldown() > 0
                || yukisaki$picker.id().isEmpty())) return false;
        ItemStack input = menu.getSlot(0).getItem();
        if (input.isEmpty()) return false;
        SongInfo previous = ItemMusicCD.getSongInfo(input);
        return previous == null || (yukisaki$source.isEmpty() && !previous.readOnly);
    }

    @Inject(method = {"m_88315_", "render"}, at = @At("HEAD"))
    private void yukisaki$update(GuiGraphics g, int x, int y, float tick, CallbackInfo ci) {
        if (!DiscClient.available()) return;
        boolean selected = yukisaki$draft != null;
        boolean busy = yukisaki$busy();
        boolean speech = yukisaki$speech();
        boolean editable = !busy && yukisaki$source.isEmpty();
        yukisaki$copyPreview = busy ? null : yukisaki$carried();
        urlTextField.setWidth(selected ? 110 : 92);
        urlTextField.visible = yukisaki$copyPreview == null && (!selected || speech);
        urlTextField.setEditable(urlTextField.active = !busy && urlTextField.visible);
        nameTextField.setEditable(nameTextField.active = editable);
        readOnlyButton.active = editable;
        timeTextField.visible = !speech;
        timeTextField.setEditable(timeTextField.active = !busy && !selected);
        String status = DiscClient.status();
        long now = net.minecraft.Util.getMillis();
        if (!status.equals(yukisaki$lastStatus)) {
            yukisaki$lastStatus = status;
            yukisaki$statusSince = now;
        }
        boolean failed = selected && status.endsWith("failed") && now - yukisaki$statusSince < 2000;
        yukisaki$craft.active = !busy && !failed && (!selected || yukisaki$valid());
        String action = yukisaki$source.isEmpty() ? "gui.netmusic.cd_burner.craft" : "yukisaki.disc.copy";
        if (status.equals("upload") || status.equals("convert") || (status.equals("busy") && speech)
                || (failed && (status.equals("upload_failed") || status.equals("convert_failed"))))
            action = "yukisaki.disc." + status;
        yukisaki$craft.setMessage(failed ? Component.translatable(action).withStyle(net.minecraft.ChatFormatting.RED) : Component.translatable(action));
        if (selected) {
            tips = Component.empty();
            if (yukisaki$awaitTime && status.equals("done") && menu.getSlot(1).hasItem()) {
                SongInfo output = ItemMusicCD.getSongInfo(menu.getSlot(1).getItem());
                yukisaki$previewId++;
                if (output != null) timeTextField.setValue(Integer.toString(output.songTime));
                yukisaki$awaitTime = false;
            }
        }
    }

    @ModifyConstant(method = {"m_88315_", "render"}, constant = @Constant(stringValue = "gui.netmusic.computer.url.tips"))
    private String yukisaki$prompt(String key) {
        return yukisaki$speech() ? "yukisaki.disc.text" : key;
    }

    @Inject(method = {"m_88315_", "render"}, at = @At("RETURN"))
    private void yukisaki$render(GuiGraphics g, int x, int y, float tick, CallbackInfo ci) {
        if (!DiscClient.available()) return;
        int hover = y >= topPos+13 && y < topPos+31 && x >= leftPos+7 && x < leftPos+142 ? x-leftPos : -1;
        boolean selected = yukisaki$draft != null;
        boolean enabled = !yukisaki$busy();
        SongInfo copy = yukisaki$copyPreview;
        Component tooltip = null;
        g.pose().pushPose();
        // Net Music draws its empty-field hint separately, even when the edit box is hidden.
        g.pose().translate(leftPos, topPos, 1);
        if (copy != null) {
            DiscSourceRow.source(g, font, menu.getCarried(), copy.songName, true, hover >= 0);
        } else {
            DiscSourceRow.buttons(g, hover, enabled, selected);
            if (selected && !yukisaki$speech()) {
                String name = yukisaki$file == null ? nameTextField.getValue() : yukisaki$file.getFileName().toString();
                boolean clipped = DiscSourceRow.source(g, font, yukisaki$source, name, false, false);
                if (clipped && hover >= 0 && hover < 124) tooltip = Component.literal(name);
            }
            if (hover >= 124) tooltip = Component.translatable(selected ? "gui.cancel" : "yukisaki.disc.pick");
            else if (!selected && hover >= 106) tooltip = Component.translatable("yukisaki.disc.tts");
        }
        if (yukisaki$speech()) {
            Component voice = yukisaki$picker.render(g, font, x-leftPos, y-topPos, enabled && menu.getCarried().isEmpty());
            if (yukisaki$open() || voice != null) tooltip = voice;
        }
        if (selected) DiscSourceRow.progress(g, DiscClient.status(), net.minecraft.Util.getMillis() - yukisaki$statusSince);
        g.pose().popPose();
        if (tooltip != null && (enabled || selected && hover >= 124)) g.renderTooltip(font, tooltip, x, y);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int x, int y) {
        if (!yukisaki$open()) super.renderTooltip(graphics, x, y);
    }

    @Inject(method = {"m_7933_", "keyPressed"}, at = @At("HEAD"), cancellable = true)
    private void yukisaki$key(int key, int scan, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (!yukisaki$open()) return;
        String before = yukisaki$picker.id();
        if (yukisaki$picker.key(key)) yukisaki$chosen(before);
        cir.setReturnValue(true);
    }

    @Override
    public boolean charTyped(char value, int modifiers) {
        return yukisaki$open() || super.charTyped(value, modifiers);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        if (!yukisaki$open()) return super.mouseScrolled(x, y, delta);
        yukisaki$picker.wheel(delta);
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (!yukisaki$open()) return super.mouseDragged(x, y, button, dx, dy);
        yukisaki$picker.drag(y - topPos);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (yukisaki$ignoreRelease || yukisaki$open()) {
            yukisaki$ignoreRelease = false;
            yukisaki$picker.release();
            return true;
        }
        boolean handled = super.mouseReleased(x, y, button);
        if (button == 0 && yukisaki$startedEmpty && DiscClient.available() && !yukisaki$busy()
                && x >= leftPos + 7 && x < leftPos + 142 && y >= topPos + 13 && y < topPos + 31) {
            SongInfo song = yukisaki$carried();
            if (song != null) {
                yukisaki$select(null, song);
                return true;
            }
        }
        return handled;
    }

    @Override
    public void removed() {
        yukisaki$previewId++;
        if (DiscClient.available()) DiscClient.clear();
        super.removed();
    }
}
