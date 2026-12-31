package com.ashbill.yukisaki.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.mrjulsen.mcdragonlib.client.gui.widgets.DLScrollableWidgetContainer;
import de.mrjulsen.mcdragonlib.client.util.Graphics;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = DLScrollableWidgetContainer.class, remap = false)
abstract class NavigatorScrollMixin {
    @WrapMethod(method = "renderMainLayer")
    private void yukisaki$isolateNavigatorScroll(Graphics graphics, int mouseX, int mouseY, float partialTick,
                                                 Operation<Void> original) {
        if (!getClass().getName().startsWith("de.mrjulsen.crn.client.gui.")) {
            original.call(graphics, mouseX, mouseY, partialTick);
            return;
        }

        // DragonLib 2.2.28 no longer restores the pose when closing the scissor.
        // Navigator draws fixed controls immediately after the scrolling layer.
        var poses = graphics.poseStack();
        poses.pushPose();
        try {
            original.call(graphics, mouseX, mouseY, partialTick);
        } finally {
            poses.popPose();
        }
    }
}
