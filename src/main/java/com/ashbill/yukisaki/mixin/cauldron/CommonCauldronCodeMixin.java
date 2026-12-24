package com.ashbill.yukisaki.mixin.cauldron;

import com.ashbill.yukisaki.compat.cauldron.CauldronCrafting;
import com.ashbill.yukisaki.compat.cauldron.CauldronContact;
import net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile;
import com.ashbill.yukisaki.compat.cauldron.CauldronDrops;
import com.ashbill.yukisaki.compat.cauldron.HeatSources;
import net.minecraft.world.level.LevelAccessor;
import com.ashbill.yukisaki.compat.cauldron.CauldronViews;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.fluids.tank.BoilerHeaters;
import net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import com.ashbill.yukisaki.compat.cauldron.CauldronArrows;
import com.ashbill.yukisaki.compat.cauldron.MilkIntegration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.mehvahdjukaar.amendments.common.block.CommonCauldronCode;
import net.mehvahdjukaar.amendments.common.recipe.FluidAndItemCraftResult;
import net.mehvahdjukaar.amendments.common.recipe.FluidAndItemsCraftResult;
import net.mehvahdjukaar.amendments.common.recipe.CauldronRecipeUtils;
import net.mehvahdjukaar.moonlight.api.fluids.SoftFluidStack;
import net.mehvahdjukaar.moonlight.api.fluids.BuiltInSoftFluids;
import net.mehvahdjukaar.amendments.events.behaviors.CauldronConversion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CommonCauldronCode.class, remap = false)
public abstract class CommonCauldronCodeMixin {
    @Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
    private static void yukisaki$checkContentContact(BlockState state, Level world, BlockPos pos, Entity entity,
            Supplier<Double> height, CallbackInfo ci) {
        if (!(entity instanceof ItemEntity) && !((AbstractCauldronBlockMixin)state.getBlock()).yukisaki$inside(state, pos, entity))
            ci.cancel();
    }

    @Inject(method = "extinguishLikeSuperLayeredCauldron", at = @At("HEAD"))
    private static void yukisaki$potionBeforeExtinguishing(Level world, BlockPos pos, Entity entity, CallbackInfo ci) {
        // The last portion must still be present when its effects are read.
        if (world.getBlockEntity(pos) instanceof LiquidCauldronBlockTile tile
                && (tile.getSoftFluidTank().getFluid().is(BuiltInSoftFluids.POTION)
                    || (tile.isGlowing() && tile.getSoftFluidTank().getFluid().is(BuiltInSoftFluids.WATER))))
            CauldronContact.apply(world, pos, entity);
    }

    @WrapOperation(method = "shouldBoil", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;m_204336_(Lnet/minecraft/tags/TagKey;)Z"))
    private static boolean yukisaki$potHeat(BlockState source, TagKey<Block> tag, Operation<Boolean> original,
            BlockState below, SoftFluidStack fluid, LevelAccessor world, BlockPos pos) {
        if (source.is(HeatSources.FROM_BOILER) && world instanceof Level level)
            return BoilerHeaters.getActiveHeat(level, pos, source) >= 0;
        if (source.getBlock() instanceof LiquidCauldronBlock && CauldronViews.containsLava(world, pos))
            source = Blocks.LAVA_CAULDRON.defaultBlockState();
        return original.call(source, tag) && HeatSources.active(source, world, pos);
    }

    @Unique private static final ThreadLocal<List<ItemEntity>> yukisaki$inputs = new ThreadLocal<>();
    @Unique private static final ThreadLocal<BlockPos> yukisaki$position = new ThreadLocal<>();
    @Unique private static final ThreadLocal<Integer> yukisaki$arrowRemaining = new ThreadLocal<>();

    @Inject(method = "attemptInWorldCrafting", at = @At("HEAD"), cancellable = true)
    private static void yukisaki$cooldown(BlockState state, Level world, BlockPos pos, Entity entity,
            Supplier<Double> height, CallbackInfo ci) {
        yukisaki$inputs.remove();
        yukisaki$arrowRemaining.remove();
        yukisaki$position.set(pos);
        if (CauldronDrops.isOnCooldown(entity, world)) ci.cancel();
    }

    @Redirect(method = "attemptInWorldCrafting", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;m_45976_(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private static List<ItemEntity> yukisaki$eligibleItems(Level world, Class<ItemEntity> type, AABB box) {
        var items = new ArrayList<>(world.getEntitiesOfClass(type, box));
        items.removeIf(item -> CauldronDrops.isOnCooldown(item, world));
        yukisaki$inputs.set(items);
        return items;
    }

    @Redirect(method = "attemptInWorldCrafting", at = @At(value = "INVOKE", target = "Lnet/mehvahdjukaar/amendments/common/recipe/CauldronRecipeUtils;craft(Lnet/minecraft/world/level/Level;ZILnet/mehvahdjukaar/moonlight/api/fluids/SoftFluidStack;Ljava/util/List;)Lnet/mehvahdjukaar/amendments/common/recipe/FluidAndItemCraftResult;"))
    private static FluidAndItemCraftResult yukisaki$craft(Level world, boolean boiling, int capacity,
            SoftFluidStack fluid, List<ItemStack> items) {
        int[] counts = items.stream().mapToInt(ItemStack::getCount).toArray();
        var result = yukisaki$tryCraft(world, boiling, capacity, fluid, items);
        if (result == null && items.size() > 1) {
            for (var item : items) {
                if (item.isEmpty()) continue;
                result = yukisaki$tryCraft(world, boiling, capacity, fluid, List.of(item));
                if (result != null) break;
            }
        }
        if (result != null) for (int i = 0; i < items.size(); i++) {
            if (items.get(i).getCount() < counts[i])
                yukisaki$inputs.get().get(i).getPersistentData().putLong(CauldronDrops.LAST_CRAFT, world.getGameTime());
        }
        return result;
    }

    @Unique private static FluidAndItemCraftResult yukisaki$tryCraft(Level world, boolean boiling, int capacity,
            SoftFluidStack fluid, List<ItemStack> items) {
        var tank = MilkIntegration.tank(world, yukisaki$position.get());
        if (tank != null && tank.yukisaki$milkAmount() < 250 && CauldronCrafting.canWash(fluid, items)) return null;
        FluidAndItemCraftResult result;
        if (CauldronArrows.matches(fluid, items)) {
            var arrows = CauldronArrows.craft(world, yukisaki$position.get(), items, false);
            if (arrows == null) return null;
            yukisaki$arrowRemaining.set(arrows.remaining());
            result = arrows.result();
        } else result = CauldronCrafting.craft(world, boiling, capacity, fluid, items);
        return result;
    }

    @Redirect(method = "attemptInWorldCrafting", at = @At(value = "INVOKE", target = "Lnet/mehvahdjukaar/amendments/events/behaviors/CauldronConversion;setCorrectCauldronStateAndTile(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/mehvahdjukaar/moonlight/api/fluids/SoftFluidStack;)V"))
    private static void yukisaki$keepExactWater(BlockState state, Level world, BlockPos pos, SoftFluidStack result) {
        if (yukisaki$arrowRemaining.get() != null) {
            int amount = yukisaki$arrowRemaining.get();
            yukisaki$arrowRemaining.remove();
            CauldronArrows.setAmount(world, pos, amount);
            return;
        }
        var tank = MilkIntegration.tank(world, pos);
        if (tank != null && tank.yukisaki$content().equals("water")
                && (result.isEmpty() || result.is(BuiltInSoftFluids.WATER))) {
            int oldPortions = (tank.yukisaki$milkAmount() + 249) / 250;
            tank.yukisaki$setMilkAmount(tank.yukisaki$milkAmount() - (oldPortions - result.getCount()) * 250);
        } else CauldronConversion.setCorrectCauldronStateAndTile(state, world, pos, result);
    }

    @Redirect(method = "attemptPlayerCrafting", at = @At(value = "INVOKE", target = "Lnet/mehvahdjukaar/amendments/events/behaviors/CauldronConversion;setCorrectCauldronStateAndTile(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/mehvahdjukaar/moonlight/api/fluids/SoftFluidStack;)V"))
    private static void yukisaki$handArrowAmount(BlockState state, Level world, BlockPos pos, SoftFluidStack result) {
        if (yukisaki$arrowRemaining.get() != null) yukisaki$keepExactWater(state, world, pos, result);
        else CauldronConversion.setCorrectCauldronStateAndTile(state, world, pos, result);
    }

    @Redirect(method = "attemptPlayerCrafting", at = @At(value = "INVOKE", target = "Lnet/mehvahdjukaar/amendments/common/recipe/CauldronRecipeUtils;craftMultiple(Lnet/minecraft/world/level/Level;ZILnet/mehvahdjukaar/moonlight/api/fluids/SoftFluidStack;Ljava/util/List;)Lnet/mehvahdjukaar/amendments/common/recipe/FluidAndItemsCraftResult;"))
    private static FluidAndItemsCraftResult yukisaki$handArrows(Level world, boolean boiling, int capacity,
            SoftFluidStack fluid, List<ItemStack> items, BlockState state, Level callerWorld,
            BlockPos pos, Player player, InteractionHand hand, int callerCapacity, SoftFluidStack callerFluid) {
        yukisaki$arrowRemaining.remove();
        if (!CauldronArrows.matches(fluid, items))
            return CauldronRecipeUtils.craftMultiple(world, boiling, capacity, fluid, items);
        var arrows = CauldronArrows.craft(world, pos, items, true);
        if (arrows == null) return null;
        yukisaki$arrowRemaining.set(arrows.remaining());
        return FluidAndItemsCraftResult.of(List.of(arrows.result().craftedItem()), arrows.result().resultFluid());
    }

    @Redirect(method = "spawnResultItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean yukisaki$stampResult(Level world, Entity result) {
        // Native crafting replaces the input entity; the replacement must retain the cooldown.
        result.getPersistentData().putLong(CauldronDrops.LAST_CRAFT, world.getGameTime());
        return world.addFreshEntity(result);
    }

    @Inject(method = "attemptInWorldCrafting", at = @At("RETURN"))
    private static void yukisaki$clearInputs(BlockState state, Level world, BlockPos pos, Entity entity,
            Supplier<Double> height, CallbackInfo ci) {
        yukisaki$inputs.remove();
        yukisaki$position.remove();
        yukisaki$arrowRemaining.remove();
    }
}
