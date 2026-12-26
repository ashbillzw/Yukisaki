package com.ashbill.yukisaki.schedule.client;

import com.ashbill.yukisaki.schedule.EnRoute;
import com.ashbill.yukisaki.schedule.EnRoute.Group;
import com.ashbill.yukisaki.schedule.EnRoute.Trigger;
import com.ashbill.yukisaki.schedule.DoorInstruction;
import com.ashbill.yukisaki.schedule.PlayDiscInstruction;
import com.simibubi.create.AllKeys;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Edits the current entry in-place, using the open schedule's inventory and save packet. */
public final class EnRoutePanel {
    private static final int ROWS = 4, ROW_HEIGHT = 20, WIDTH = 202;
    private static final int TEXT = 0xfff2f2ee, CYAN = 0xff9fe6d8, GOLD = 0xffffd586;
    private static final Component REMOVE = Component.translatable("create.gui.schedule.rmb_remove");

    private static final List<Component> NUMBER_HINT = List.of(
            Component.translatable("create.gui.scrollInput.scrollToModify").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC),
            Component.literal("Shift ×10　Ctrl ×100").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));

    private record Row(Group group, ScheduleInstruction action) {}
    private record Hit(int x, int y, int width, Component hint, Runnable left, Runnable right, ScheduleInstruction slot) {
        Hit(int x, int y, int width, Component hint, Runnable left, Runnable right) {
            this(x, y, width, hint, left, right, null);
        }

        boolean contains(int mx, int my) {
            return mx >= x && mx < x + width && my >= y && my < y + 18;
        }
    }

    private final List<Group> groups;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private int numberX, firstY;
    // Keep Create's per-tick sound gate, but don't snap 3 + Shift to a multiple of 10.
    private final ScrollInput amount = new ScrollInput(0, 0, 100, 18)
            .withShiftStep(1).withStepFunction(s -> step(s.control, s.shift));
    private final BiConsumer<ScheduleInstruction, Consumer<Boolean>> edit;
    private final Runnable close;
    private final List<ScheduleInstruction> options = new ArrayList<>();
    private Group addingTo;
    private final boolean station;
    private boolean addingCondition;
    private Group changing;
    private int dropX;
    private int first;
    private Group pendingRemoval;
    private int previewOffset;

    public EnRoutePanel(ScheduleEntry entry, BiConsumer<ScheduleInstruction, Consumer<Boolean>> edit, Runnable close) {
        this.groups = EnRoute.groups(entry);
        station = entry.instruction.supportsConditions();
        this.edit = edit;
        this.close = close;
    }

    static MutableComponent text(String key) {
        return Component.translatable("yukisaki.route." + key);
    }

    static Component name(ScheduleInstruction action) {
        var id = action.getId();
        return Component.translatable(id.getNamespace() + ".schedule.instruction." + id.getPath());
    }

    private int size() {
        int count = groups.size();
        for (Group group : groups) count += group.actions.size();
        return count;
    }

    private void scrollTo(int index) {
        first = Mth.clamp(index, 0, Math.max(0, size() - ROWS));
    }

    public void back() {
        if (!addingCondition && addingTo == null && pendingRemoval == null) close.run();
        pendingRemoval = null;
        previewOffset = 0;
        addingCondition = false;
        changing = null;
        addingTo = null;
        hits.clear();
    }

    private void chooseAction(Group group) {
        addingTo = group;
        options.clear();
        for (var type : Schedule.INSTRUCTION_TYPES) {
            if (EnRoute.eligibleId(type.getFirst().toString())) options.add(type.getSecond().get());
        }
    }

    private void add(Group group, ScheduleInstruction action) {
        back();
        Runnable insert = () -> {
            group.actions.add(action);
            int end = 0;
            for (Group item : groups) {
                end += item.actions.size() + 1;
                if (item == group) break;
            }
            scrollTo(Math.max(first, end - ROWS));
        };
        if (action instanceof PlayDiscInstruction) insert.run();
        else edit.accept(action, confirmed -> {
            if (confirmed) insert.run();
        });
    }

    public boolean showsInventory() {
        if (addingCondition || addingTo != null || pendingRemoval != null) return false;
        for (Group group : groups)
            for (ScheduleInstruction step : group.actions)
                if (step instanceof PlayDiscInstruction) return true;
        return false;
    }

    // Reuse the editor's two caps and tile its blank body strip, skipping baked-in filter fields.
    private static void frame(GuiGraphics g, int x, int y) {
        var editor = AllGuiTextures.SCHEDULE_EDITOR;
        g.blit(editor.location, x, y, 0, 0, editor.width, 16);
        for (int offset = 16; offset < 97; offset += 8)
            g.blit(editor.location, x, y + offset, 0, 16, editor.width, Math.min(8, 97 - offset));
        g.blit(editor.location, x, y + 97, 0, 73, editor.width, 16);
    }

    public void render(GuiGraphics g, Font font, int left, int top, int mx, int my) {
        hits.clear();
        frame(g, left - 2, top + 16);
        int x = left + 22, y = top + 34;
        Component heading = text(addingTo != null ? "add_action" : "section");
        g.drawString(font, heading, left + 126 - font.width(heading) / 2, top + 20, 0x505050, false);
        boolean overlay = addingTo == null && (addingCondition || pendingRemoval != null);
        if (addingTo == null && !overlay && groups.size() < EnRoute.MAX_GROUPS) {
            Component add = Component.literal("+ ").append(text("add_condition"));
            int ax = left + 238 - font.width(add);
            g.drawString(font, add, ax, top + 20, 0x505050, false);
            hits.add(new Hit(ax - 4, top + 15, font.width(add) + 8, null, () -> dropdown(null, ax), null));
        }
        button(g, left + 225, y, addingCondition || addingTo != null ? AllIcons.I_CONFIG_BACK : AllIcons.I_CONFIRM,
                null, this::back);
        if (addingTo != null) {
            int width = options.size() > ROWS ? WIDTH / 2 : WIDTH;
            for (int i = 0; i < options.size(); i++) {
                ScheduleInstruction step = options.get(i);
                int ox = x + i / ROWS * width, oy = y + i % ROWS * ROW_HEIGHT;
                Component label = name(step);
                g.fill(ox, oy, ox + width - 1, oy + 18, 0xff424548);
                String shown = font.substrByWidth(label, width - 22).getString();
                g.drawString(font, shown, ox + 5, oy + 5, TEXT);
                AllIcons.I_CONFIG_NEXT.render(g, ox + width - 18, oy + 1);
                hits.add(new Hit(ox, oy, width, shown.equals(label.getString()) ? null : label,
                        () -> add(addingTo, step), null));
            }
        } else {
            rows.clear();
            numberX = x + 68;
            firstY = y;
            for (Group group : groups) {
                rows.add(new Row(group, null));
                for (ScheduleInstruction step : group.actions) rows.add(new Row(group, step));
            }
            first = Math.min(first, Math.max(0, rows.size() - ROWS));
            // Keep the original scroll position intact while previewing a whole group.
            int target = pendingRemoval == null ? -1 : rows.indexOf(new Row(pendingRemoval, null));
            int count = pendingRemoval == null ? 0 : pendingRemoval.actions.size();
            int start = Math.max(first, target + Math.min(count, ROWS - 1) - (ROWS - 1));
            for (int i = 0; i < ROWS && start + i < rows.size(); i++) {
                Row row = rows.get(start + i + (i == 0 ? 0 : previewOffset));
                int ry = y + i * ROW_HEIGHT;
                if (row.action == null) condition(g, font, x, ry, row.group);
                else actionRow(g, font, x, ry, row.group, row.action);
                removalIcon(g, x - 19, ry, row, mx, my);
            }
            if (count >= ROWS)
                scrollbar(g, x + WIDTH + 22, y + ROW_HEIGHT, ROWS - 1, count, previewOffset, 0xffff958c);
            else if (rows.size() > ROWS)
                scrollbar(g, x + WIDTH + 22, y, ROWS, rows.size(), start, CYAN);
            if (overlay) {
                // Finish the rows first. Item models render at Z=150; keep overlays below tooltips (400).
                g.flush();
                g.pose().pushPose();
                g.pose().translate(0, 0, 350);
            }
            if (addingCondition) renderDropdown(g, font, x, top + 18);
            else if (pendingRemoval != null) {
                hits.clear();
                int ry = y + (target - start) * ROW_HEIGHT;
                g.fill(left + 225, y, left + 243, y + 18, 0x91000000);
                g.fill(x + 149, ry, x + WIDTH, ry + 18, 0xff583a3a);
                AllGuiTextures.BUTTON.render(g, x + 164, ry);
                g.setColor(1, .68f, .62f, 1);
                AllIcons.I_CONFIRM.render(g, x + 165, ry + 1);
                g.setColor(1, 1, 1, 1);
                hits.add(new Hit(x + 164, ry, 18, null, () -> {
                    groups.remove(pendingRemoval);
                    back();
                }, null));
                button(g, x + 184, ry, AllIcons.I_DISABLE, null, this::back);
            }
        }
        for (Hit hit : hits)
            if (hit.x != x - 19 && hit.contains(mx, my)) g.fill(hit.x, hit.y, hit.x + hit.width, hit.y + 18, 0x36ffffff);
        if (overlay) {
            g.flush();
            g.pose().popPose();
        }
    }

    private static void scrollbar(GuiGraphics g, int x, int y, int visible, int total, int pos, int color) {
        int bar = visible * ROW_HEIGHT - 2;
        int thumb = Math.max(6, bar * visible / total);
        int top = y + (bar - thumb) * pos / (total - visible);
        g.fill(x, top, x + 3, top + thumb, color);
    }

    private void removeGroup(Group group) {
        if (group.actions.isEmpty()) groups.remove(group);
        else pendingRemoval = group;
    }

    private void removalIcon(GuiGraphics g, int x, int y, Row row, int mx, int my) {
        boolean group = row.action == null;
        Hit trash = new Hit(x, y, 18, null, group ? () -> removeGroup(row.group)
                : () -> row.group.actions.remove(row.action), null);
        boolean hot = pendingRemoval == null && !addingCondition && trash.contains(mx, my);
        if (hot) {
            g.fill(x, y, x + 18, y + 18, 0xffc5685f);
            g.fill(x + 1, y + 1, x + 17, y + 17, 0xff793e3e);
        } else if (group) g.setColor(.96f, .70f, .66f, 1);
        else g.setColor(.79f, .76f, .75f, 1);
        AllIcons.I_TRASH.render(g, x + 1, y + 1);
        g.setColor(1, 1, 1, 1);
        hits.add(trash);
        if (hot || pendingRemoval == row.group) {
            int left = x + 19;
            if (group) g.fill(left, y, left + 3, y + 18, 0xffff958c);
            g.fill(left + (group ? 0 : 8), y, left + WIDTH, y + 18, 300, 0x37ef5d51);
        } else if (pendingRemoval != null) g.fill(x, y, x + 19 + WIDTH, y + 18, 300, 0x70000000);
    }

    private void button(GuiGraphics g, int x, int y, AllIcons icon, Component hint, Runnable click) {
        AllGuiTextures.BUTTON.render(g, x, y);
        icon.render(g, x + 1, y + 1);
        hits.add(new Hit(x, y, 18, hint, click, null));
    }

    private void dropdown(Group group, int x) {
        addingCondition = true;
        changing = group;
        dropX = x;
    }

    private void renderDropdown(GuiGraphics g, Font font, int left, int y) {
        hits.clear();
        int width = 126, x = Math.min(dropX, left + WIDTH - width);
        String previous = null;
        for (Trigger t : Trigger.values()) {
            boolean disabled = t == Trigger.ARRIVE && !station;
            g.fill(x, y, x + width, y + 18, changing != null && changing.trigger == t ? 0xff565d61 : 0xff343739);
            if (previous != null && !previous.equals(t.label)) g.fill(x + 4, y, x + width - 4, y + 1, 0xff828788);
            g.drawString(font, text(t.label), x + 6, y + 5, disabled ? 0xff818488 : TEXT);
            Component unit = text(t.unit);
            g.drawString(font, unit, x + width - 7 - font.width(unit), y + 5, disabled ? 0xff818488 : CYAN);
            if (!disabled) hits.add(new Hit(x, y, width, null, () -> {
                if (changing == null) {
                    groups.add(new Group(t, t.initial));
                    scrollTo(size() - ROWS);
                } else if (changing.trigger != t) {
                    changing.trigger = t;
                    changing.value = t.initial;
                }
                back();
            }, this::back));
            previous = t.label;
            y += 18;
        }
    }

    private void condition(GuiGraphics g, Font font, int x, int y, Group group) {
        g.fill(x, y, x + WIDTH, y + 18, 0xff46494c);
        g.fill(x, y, x + 3, y + 18, CYAN);
        Component label = text(group.trigger.label);
        g.drawString(font, font.substrByWidth(label, 49).getString(), x + 6, y + 5, GOLD);
        for (int i = 0; i < 3; i++) g.fill(x + 57 + i, y + 8 + i, x + 62 - i, y + 9 + i, GOLD);
        g.drawCenteredString(font, Component.literal(group.value + " ").append(text(group.trigger.unit)),
                x + 118, y + 5, CYAN);
        hits.add(new Hit(x, y, 68, REMOVE, () -> dropdown(group, x), () -> removeGroup(group)));
        for (int sign : new int[]{-1, 1}) {
            int sx = x + (sign == 1 ? 150 : 68);
            AllGuiTextures.BUTTON.render(g, sx, y);
            g.drawCenteredString(font, sign == 1 ? "+" : "-", sx + 9, y + 5, TEXT);
            hits.add(new Hit(sx, y, 18, null, () -> change(group, sign), null));
        }
        if (group.actions.size() < EnRoute.MAX_ACTIONS)
            button(g, x + WIDTH - 18, y, AllIcons.I_ADD, text("add_action"), () -> chooseAction(group));
    }

    public void tick() {
        amount.tick();
    }

    private static int step(boolean control, boolean shift) {
        return control ? 100 : shift ? 10 : 1;
    }

    private static void change(Group group, int direction) {
        int step = step(AllKeys.ctrlDown(), AllKeys.shiftDown());
        group.value = Mth.clamp(group.value + direction * step, 0, group.trigger.max);
    }

    private Group numberAt(int x, int y) {
        if (hits.isEmpty() || addingTo != null || addingCondition || pendingRemoval != null) return null;
        int row = first + Math.floorDiv(y - firstY, ROW_HEIGHT);
        if (x < numberX || x >= numberX + 100 || row < first || row >= Math.min(rows.size(), first + ROWS))
            return null;
        Row item = rows.get(row);
        return item.action == null ? item.group : null;
    }

    private void actionRow(GuiGraphics g, Font font, int x, int y, Group group, ScheduleInstruction step) {
        g.fill(x + 1, y - 2, x + 2, y + 18, 0xff598e84);
        g.fill(x + 2, y + 8, x + 8, y + 9, 0xff598e84);
        g.fill(x + 8, y, x + WIDTH, y + 18, 0xff363639);
        var summary = step.getSummary();
        boolean disc = step instanceof PlayDiscInstruction;
        ItemStack stack = disc ? step.getItem(0) : summary.getFirst();
        Component label = name(step);
        if (disc && stack.isEmpty()) label = summary.getSecond();
        if (step instanceof DoorInstruction && !step.getId().equals(DoorInstruction.MODE)) label = Component.empty();
        int end = x + WIDTH - (disc ? 23 : 4);
        int start = x + (disc ? 13 : 32);
        int maxLabel = Math.min(84, font.width(label));
        g.drawString(font, font.substrByWidth(label, maxLabel).getString(), start, y + 5, TEXT);
        Component slotHint = null;
        if (disc && stack.isEmpty()) {
            slotHint = Component.translatable("yukisaki.schedule.play_disc.slot");
        } else if (summary.getSecond() != null) {
            Component full = summary.getSecond();
            String value = font.substrByWidth(full, end - start - maxLabel - 4).getString();
            if (disc && !value.equals(full.getString())) slotHint = full;
            g.drawString(font, value, end - font.width(value), y + 5, CYAN);
        }
        Runnable remove = () -> group.actions.remove(step);
        hits.add(new Hit(x + 8, y, end - x - 8, REMOVE,
                disc ? null : () -> edit.accept(step, confirmed -> {
                    if (!confirmed) remove.run();
                }), remove));
        if (disc) {
            int slotX = x + WIDTH - 18;
            g.fill(slotX, y, slotX + 18, y + 18, 0xffd7d6d4);
            g.fill(slotX, y, slotX + 17, y + 17, 0xff191919);
            g.fill(slotX + 1, y + 1, slotX + 17, y + 17, 0xff6e6d6b);
            g.renderItem(stack, x + WIDTH - 17, y + 1);
            hits.add(new Hit(slotX, y, 18, slotHint, null, null, step));
        } else {
            if (!step.renderSpecialIcon(g, x + 11, y + 1)) g.renderItem(stack, x + 11, y + 1);
        }
    }

    public void action(GuiGraphics g, Font font, int mx, int my, int click, ItemStack cursor) {
        if (g != null && cursor.isEmpty() && numberAt(mx, my) != null) {
            g.renderComponentTooltip(font, NUMBER_HINT, mx, my);
            return;
        }
        for (Hit hit : hits) {
            if (!hit.contains(mx, my)) continue;
            if (g != null) {
                if (hit.hint != null && cursor.isEmpty()) g.renderTooltip(font, hit.hint, mx, my);
                return;
            }
            if (hit.slot != null) {
                if (click == 0) hit.slot.setItem(0, cursor);
                else if (click == 1 && cursor.isEmpty()) hit.slot.setItem(0, ItemStack.EMPTY);
                return;
            }
            if (!cursor.isEmpty()) return;
            Runnable action = click == 0 ? hit.left : click == 1 ? hit.right : null;
            if (action != null) {
                action.run();
                hits.clear();
            }
            return;
        }
        if ((addingCondition || pendingRemoval != null) && click >= 0) back();
    }

    public void scroll(int x, int y, double delta) {
        if (hits.isEmpty() || addingTo != null || addingCondition || delta == 0) return;
        int direction = delta < 0 ? -1 : 1;
        if (pendingRemoval != null) {
            int max = pendingRemoval.actions.size() - (ROWS - 1);
            if (max > 0) previewOffset = Mth.clamp(previewOffset - direction, 0, max);
            return;
        }
        Group group = numberAt(x, y);
        if (group == null) {
            scrollTo(first - direction);
            return;
        }
        amount.withRange(0, group.trigger.max + 1).setState(group.value);
        if (amount.mouseScrolled(x, y, delta)) group.value = amount.getState();
    }
}
