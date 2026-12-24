package com.ashbill.yukisaki.compat.jei;

import com.ashbill.yukisaki.compat.cauldron.CauldronCompatibility;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class CauldronJeiPlugin implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return new ResourceLocation("yukisaki", "cauldron");
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        if (CauldronCompatibility.available()) CauldronDisplays.register(registration);
    }
}
