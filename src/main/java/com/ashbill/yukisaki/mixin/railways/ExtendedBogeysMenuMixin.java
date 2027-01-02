package com.ashbill.yukisaki.mixin.railways;

import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "com.rabbitminers.extendedbogeys.ExtendedBogeysClient", remap = false)
abstract class ExtendedBogeysMenuMixin {
    // MenuImpl caches categories on first use. Wait for Steam 'n' Rails to finish constructing them.
    @ModifyArg(method = "init", at = @At(value = "INVOKE",
            target = "Lcom/rabbitminers/extendedbogeys/bogeys/compat/Mods;executeIfInstalled(Ljava/util/function/Supplier;)V"))
    private static Supplier<Runnable> yukisaki$deferMenu(Supplier<Runnable> menu) {
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        Consumer<FMLConstructModEvent> listener = event -> event.enqueueWork(() -> menu.get().run());
        return () -> () -> bus.addListener(listener);
    }
}
