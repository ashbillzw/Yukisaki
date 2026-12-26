package com.ashbill.yukisaki.schedule.client;

import com.ashbill.yukisaki.schedule.DoorInstruction;
import com.ashbill.yukisaki.schedule.EnRoute;
import com.ashbill.yukisaki.schedule.EnRoute.Group;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** One or two preview rows below Create's wait conditions. Clicks still edit the entire entry. */
public final class EnRouteStrip {
    private EnRouteStrip() {}

    public static int count(List<Group> groups) {
        int actions = 0;
        for (Group group : groups) actions += group.actions.size();
        return actions;
    }

    public static int height(ScheduleEntry entry) {
        if (!EnRoute.supports(entry.instruction)) return 0;
        return height(count(EnRoute.groups(entry)));
    }

    public static int height(int count) {
        return count > 1 ? 36 : 18;
    }

    private static Component trigger(Group group) {
        return EnRoutePanel.text(group.trigger.label).withStyle(s -> s.withColor(0xffd586))
                .append(Component.literal(" " + group.value + " ").withStyle(s -> s.withColor(0x9fe6d8))
                        .append(EnRoutePanel.text(group.trigger.unit)));
    }

    public static void render(GuiGraphics g, Font font, List<Group> groups, int x, int y, int total) {
        // The branch marker sits on the same line as Create's station and wait markers.
        g.fill(x - 23, y + 2, x - 10, y + 14, 0xff3a4044);
        g.fill(x - 22, y + 3, x - 11, y + 13, 0xff52736f);
        g.fill(x - 20, y + 5, x - 19, y + 11, 0xff9fe6d8);
        for (int dy = 5; dy <= 10; dy += 5) {
            g.fill(x - 19, y + dy, x - 14, y + dy + 1, 0xff9fe6d8);
            g.fill(x - 15, y + dy - 1, x - 13, y + dy + 2, 0xff9fe6d8);
        }
        int row = 0;
        for (var group : groups) {
            for (var action : group.actions) {
                g.fill(x + 1, y + 1, x + 146, y + 14, 0x55111d20);
                g.fill(x + 70, y + 2, x + 71, y + 14, 0xff585e60);
                Component when = trigger(group);
                g.pose().pushPose();
                g.pose().translate(x + 5, y + 4, 0);
                g.pose().scale(Math.min(1, 62f / font.width(when)), 1, 1);
                g.drawString(font, when, 0, 0, 0xfff2f2ee);
                g.pose().popPose();

                var summary = action.getSummary();
                Component label = action instanceof DoorInstruction door ? door.shortSummary() : summary.getSecond();
                if (label == null || label.getString().isBlank()) label = EnRoutePanel.name(action);
                int start = x + 74, end = x + 144;
                boolean overflow = row == 1 && total > 2;
                if (overflow) {
                    String more = "+" + (total - 2);
                    end -= font.width(more);
                    g.drawString(font, more, end, y + 4, 0xff9fe6d8);
                    end -= 3;
                }
                if (!summary.getFirst().isEmpty() && (!overflow || font.width(label) <= end - start - 18)) {
                    if (!action.renderSpecialIcon(g, start, y)) g.renderItem(summary.getFirst(), start, y);
                    start += 18;
                }
                String value = label.getString();
                if (font.width(value) > end - start)
                    value = font.plainSubstrByWidth(value, end - start - font.width("...")) + "...";
                g.drawString(font, value, start, y + 4, 0xfff2f2ee);
                if (++row == 2) return;
                y += 18;
            }
        }
    }

    public static List<Component> tooltip(List<Group> groups) {
        List<Component> lines = new ArrayList<>();
        lines.add(EnRoutePanel.text("section").withStyle(ChatFormatting.AQUA));
        for (var group : groups) {
            for (var action : group.actions) {
                if (lines.size() == 6) {
                    lines.add(Component.literal("+" + (count(groups) - 5)));
                    return lines;
                }
                Component label = action.getSummary().getSecond();
                if (label == null || label.getString().isBlank()) label = EnRoutePanel.name(action);
                lines.add(Component.empty().append(trigger(group)).append("   ").append(label));
            }
        }
        return lines;
    }
}
