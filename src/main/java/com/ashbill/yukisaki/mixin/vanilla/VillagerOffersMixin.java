package com.ashbill.yukisaki.mixin.vanilla;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Villager reads Offers again after its superclass, so filter the input at each concrete entry point.
@Mixin({Villager.class, WanderingTrader.class, ZombieVillager.class})
abstract class VillagerOffersMixin {
    // Inspect the saved payment before ItemStack.of turns a removed second cost into an unused slot.
    // Zombies keep the same Offers tag until conversion.
    @ModifyVariable(method = "readAdditionalSaveData", at = @At("HEAD"), argsOnly = true)
    private CompoundTag yukisaki$dropUnavailableTrades(CompoundTag saved) {
        if (!saved.contains("Offers", Tag.TAG_COMPOUND)) return saved;
        var recipes = saved.getCompound("Offers").getList("Recipes", Tag.TAG_COMPOUND);
        CompoundTag cleaned = saved;
        for (int i = recipes.size() - 1; i >= 0; i--) {
            if (yukisaki$validOffer(recipes.getCompound(i))) continue;
            if (cleaned == saved) cleaned = saved.copy();
            var remaining = cleaned.getCompound("Offers").getList("Recipes", Tag.TAG_COMPOUND);
            remaining.remove(i);
            if (remaining.isEmpty()) cleaned.remove("Offers");
        }
        return cleaned;
    }

    @Unique
    private static boolean yukisaki$validOffer(CompoundTag offer) {
        if (!yukisaki$available(offer.getCompound("buy"))) return false;
        var extra = offer.getCompound("buyB");
        if (extra.getByte("Count") > 0 && !yukisaki$available(extra)) return false;
        var result = offer.getCompound("sell");
        if (!yukisaki$available(result)) return false;

        // A Cookery recipe scroll can still exist after its dish was removed.
        if (!"kaleidoscope_cookery:recipe_item".equals(result.getString("id"))) return true;
        var tag = result.getCompound("tag");
        return !tag.contains("RecipeRecord", Tag.TAG_COMPOUND)
                || yukisaki$available(tag.getCompound("RecipeRecord").getCompound("output"));
    }

    @Unique
    private static boolean yukisaki$available(CompoundTag stack) {
        if (stack.getByte("Count") <= 0) return false;
        var id = ResourceLocation.tryParse(stack.getString("id"));
        return id != null && BuiltInRegistries.ITEM.get(id) != Items.AIR;
    }
}
