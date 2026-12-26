package com.ashbill.yukisaki.mixin.mcef;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

// Gives YukisakiMixinPlugin a postApply hook on the class where MCEF injects its exit handler.
@Mixin(Minecraft.class)
public abstract class McefShutdownMixin {}
