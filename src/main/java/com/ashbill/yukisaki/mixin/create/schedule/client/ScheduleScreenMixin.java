package com.ashbill.yukisaki.mixin.create.schedule.client;

import com.ashbill.yukisaki.schedule.EnRoute;
import com.ashbill.yukisaki.schedule.client.EnRoutePanel;
import com.ashbill.yukisaki.schedule.client.EnRouteStrip;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.schedule.IScheduleInput;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.ScheduleMenu;
import com.simibubi.create.content.trains.schedule.ScheduleScreen;
import com.simibubi.create.content.trains.schedule.destination.ChangeThrottleInstruction;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;
import com.simibubi.create.foundation.gui.ModularGuiLine;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import com.simibubi.create.foundation.utility.Pair;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ScheduleScreen.class, remap = false)
public abstract class ScheduleScreenMixin extends AbstractSimiContainerScreen<ScheduleMenu> {
    @Shadow private ScheduleInstruction editingDestination;
    @Shadow private ModularGuiLine editorSubWidgets;
    @Shadow private SelectionScrollInput scrollInput;
    @Shadow protected abstract void startEditing(IScheduleInput input, Consumer<Boolean> close, boolean deletable);
    @Shadow protected abstract int renderInput(GuiGraphics g, Pair<ItemStack, Component> field, int x, int y,
                                               boolean clean, int minSize);
    @Unique private EnRoutePanel yukisaki$panel;
    @Unique private List<Renderable> yukisaki$background;
    @Unique private int yukisaki$handledButton;
    @Unique private boolean yukisaki$showPercent;

    protected ScheduleScreenMixin(ScheduleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // Create computes the card extent independently for rendering, hit testing and the two scroll axes.
    @ModifyConstant(method = {"renderScheduleEntry", "action"}, constant = {
            @Constant(intValue = 24, ordinal = 0), @Constant(intValue = 4, ordinal = 0)}, require = 4)
    private int yukisaki$cardHeight(int height, @Local ScheduleEntry entry) {
        return height + EnRouteStrip.height(entry);
    }

    @ModifyConstant(method = {"m_6050_", "mouseScrolled"}, constant = @Constant(intValue = 46), require = 2)
    private int yukisaki$scrollHeight(int height, @Local ScheduleEntry entry) {
        return height + EnRouteStrip.height(entry);
    }

    @Inject(method = "renderScheduleEntry", at = @At("RETURN"))
    private void yukisaki$routeStrip(GuiGraphics g, ScheduleEntry entry, int y, int mx, int my, float partial,
                                        CallbackInfoReturnable<Integer> cir) {
        if (!EnRoute.supports(entry.instruction)) return;
        var groups = EnRoute.groups(entry);
        int count = EnRouteStrip.count(groups);
        int x = leftPos + 51, top = topPos + y + cir.getReturnValue() - EnRouteStrip.height(count) - 3;
        Component label = count == 0 ? Component.translatable("yukisaki.route.section").append("  +") : Component.empty();
        renderInput(g, Pair.of(ItemStack.EMPTY, label), x, top, false, 148);
        if (count > 1) renderInput(g, Pair.of(ItemStack.EMPTY, Component.empty()), x, top + 18, false, 148);
        EnRouteStrip.render(g, font, groups, x, top, count);
    }

    @Inject(method = "action", cancellable = true, at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/schedule/ScheduleScreen;getFieldSize(ILcom/simibubi/create/foundation/utility/Pair;)I"))
    private void yukisaki$openPanel(GuiGraphics g, double mx, double my, int click, CallbackInfoReturnable<Boolean> cir,
                                       @Local ScheduleEntry entry, @Local(index = 10) int x, @Local(index = 11) int y,
                                       @Local(index = 16) int height) {
        int strip = EnRouteStrip.height(entry);
        if (strip == 0 || x < 23 || x >= 176 || y < height - strip - 3 || y >= height - 5) return;
        if (my >= topPos + 189) return;
        if (g != null && !EnRoute.groups(entry).isEmpty())
            g.renderComponentTooltip(font, EnRouteStrip.tooltip(EnRoute.groups(entry)), (int) mx, (int) my);
        if (click == 0) {
            yukisaki$panel = new EnRoutePanel(entry, this::yukisaki$edit, this::yukisaki$close);
            yukisaki$enterPanel();
        }
        cir.setReturnValue(true);
    }

    @Unique
    private void yukisaki$edit(ScheduleInstruction step, Consumer<Boolean> save) {
        startEditing(step, save, true);
        // The type was already picked from the eligible subset. Keep Create's own parameter widgets.
        removeWidget(scrollInput);
    }

    @Unique
    private void yukisaki$close() {
        yukisaki$panel = null;
        yukisaki$background = null;
        hoveredSlot = null;
        menu.slotsActive = false;
        init();
    }

    @Inject(method = {"m_7856_", "init"}, at = @At("RETURN"))
    private void yukisaki$restorePanel(CallbackInfo ci) {
        if (yukisaki$panelActive()) yukisaki$enterPanel();
    }

    @Unique
    private boolean yukisaki$panelActive() {
        return yukisaki$panel != null && editingDestination == null;
    }

    @Unique
    private void yukisaki$enterPanel() {
        yukisaki$background = List.copyOf(renderables);
        clearWidgets();
        yukisaki$syncInventory();
    }

    @Unique
    private void yukisaki$syncInventory() {
        if (!yukisaki$panelActive()) return;
        menu.targetSlotsActive = 0;
        menu.slotsActive = yukisaki$panel.showsInventory() || !menu.getCarried().isEmpty();
        if (!menu.slotsActive) hoveredSlot = null;
    }

    // ScheduleScreen chooses its slot/cursor rendering path before it calls renderSchedule.
    @Inject(method = {"m_88315_", "render"}, at = @At("HEAD"))
    private void yukisaki$preparePanel(GuiGraphics g, int mx, int my, float partial, CallbackInfo ci) {
        yukisaki$syncInventory();
        if (!(editingDestination instanceof ChangeThrottleInstruction)) return;
        boolean shift = Screen.hasShiftDown();
        if (shift == yukisaki$showPercent) return;
        yukisaki$showPercent = shift;
        // Create caches the label. Reformat its live value without firing the scroll callback.
        editorSubWidgets.forEach(widget -> {
            if (widget instanceof ScrollInput input) input.setState(input.getState());
        });
    }

    @Inject(method = "renderSchedule", at = @At("RETURN"))
    private void yukisaki$renderPanel(GuiGraphics g, int mx, int my, float partial, CallbackInfo ci) {
        if (!yukisaki$panelActive()) return;
        for (Renderable widget : yukisaki$background) widget.render(g, -1, -1, partial);
        g.fillGradient(0, 0, width, height, -1072689136, -804253680);
        yukisaki$panel.render(g, font, leftPos, topPos, mx, my);
        if (menu.slotsActive) renderPlayerInventory(g, leftPos + 38, topPos + 122);
    }

    @Inject(method = "action", at = @At("HEAD"), cancellable = true)
    private void yukisaki$panelAction(GuiGraphics g, double mx, double my, int click, CallbackInfoReturnable<Boolean> cir) {
        if (!yukisaki$panelActive()) return;
        int x = (int) mx - leftPos;
        int y = (int) my - topPos;
        if (click >= 0) yukisaki$handledButton = click + 1;
        if (menu.slotsActive && x >= 38 && x < 214 && y >= 122 && y < 230) {
            // Shift-click would quick-move into Create's hidden filter slots.
            boolean block = click >= 0 && Screen.hasShiftDown();
            if (click >= 0 && !block) yukisaki$handledButton = 0;
            cir.setReturnValue(block);
            return;
        }
        yukisaki$panel.action(g, font, (int) mx, (int) my, click, menu.getCarried());
        if (click >= 0) yukisaki$syncInventory();
        cir.setReturnValue(true);
    }

    // A release outside the menu after a ghost-slot click must not drop the carried stack.
    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (yukisaki$handledButton != button + 1) return super.mouseReleased(x, y, button);
        yukisaki$handledButton = 0;
        return true;
    }

    @Inject(method = {"m_181908_", "containerTick"}, at = @At("TAIL"))
    private void yukisaki$tickPanel(CallbackInfo ci) {
        if (yukisaki$panelActive()) yukisaki$panel.tick();
    }

    @Inject(method = {"m_6050_", "mouseScrolled"}, at = @At("HEAD"), cancellable = true)
    private void yukisaki$scrollPanel(double x, double y, double delta, CallbackInfoReturnable<Boolean> cir) {
        if (!yukisaki$panelActive()) return;
        yukisaki$panel.scroll((int) x, (int) y, delta);
        cir.setReturnValue(true);
    }

    @Inject(method = {"m_7933_", "keyPressed"}, at = @At("HEAD"), cancellable = true)
    private void yukisaki$escapePanel(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (!yukisaki$panelActive()) return;
        if (key != GLFW.GLFW_KEY_ESCAPE && !minecraft.options.keyInventory.isActiveAndMatches(
                InputConstants.getKey(key, scancode))) return;
        if (menu.getCarried().isEmpty()) {
            yukisaki$panel.back();
            yukisaki$syncInventory();
        }
        cir.setReturnValue(true);
    }
}
