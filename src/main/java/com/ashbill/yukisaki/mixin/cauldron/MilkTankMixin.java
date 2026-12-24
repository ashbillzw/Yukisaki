package com.ashbill.yukisaki.mixin.cauldron;

import com.ashbill.yukisaki.compat.cauldron.*;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.nbt.CompoundTag;
import net.mehvahdjukaar.amendments.common.tile.LiquidCauldronBlockTile;
import net.mehvahdjukaar.amendments.configs.CommonConfigs;
import net.mehvahdjukaar.moonlight.api.fluids.SoftFluidStack;
import net.mehvahdjukaar.moonlight.api.fluids.BuiltInSoftFluids;
import net.mehvahdjukaar.moonlight.api.fluids.SoftFluidTank;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Exact accounting over Amendments' visual four-layer tank. */
@Mixin(value = LiquidCauldronBlockTile.class, priority = 1100, remap = false)
public abstract class MilkTankMixin implements MilkAccess {
    @Shadow private boolean hasGlowInk;
    @Override public void yukisaki$markGlowing() { hasGlowInk = true; }
    @ModifyExpressionValue(method = "maybeSendPotionMixMessage", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I"))
    private int yukisaki$warnAboveMixLimit(int effects, SoftFluidTank tank, net.minecraft.world.entity.player.Player player) {
        effects = CauldronGlow.mixingCount(net.minecraft.world.item.alchemy.PotionUtils.getAllEffects(tank.getFluid().getTag()));
        return yukisaki$tile().isRemoved() ? 0 : Math.min(effects, CommonConfigs.POTION_MIXING_LIMIT.get());
    }

    @Unique private int yukisaki$amount = -1;
    @Unique private int yukisaki$limit = 1000;
    @Unique private String yukisaki$type = "";
    @Unique private LiquidCauldronBlockTile yukisaki$tile() { return (LiquidCauldronBlockTile)(Object)this; }
    @Unique private SoftFluidTank yukisaki$tank() { return yukisaki$tile().getSoftFluidTank(); }
    @Override public String yukisaki$content() {
        if (!(yukisaki$tile().getBlockState().getBlock() instanceof net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock)) return "";
        return CauldronContents.type(yukisaki$tank().getFluid());
    }
    @Override public int yukisaki$capacity() { return CauldronContents.shake(yukisaki$content()) ? yukisaki$limit : 1000; }
    @Override public int yukisaki$milkAmount() {
        if (!(yukisaki$tile().getBlockState().getBlock() instanceof net.mehvahdjukaar.amendments.common.block.LiquidCauldronBlock)) return -1;
        SoftFluidStack fluid = yukisaki$tank().getFluid();
        String type = CauldronContents.type(fluid);
        if (!fluid.isEmpty() && type.isEmpty()) return -1;
        return yukisaki$amount >= 0 && yukisaki$type.equals(type) ? yukisaki$amount : MilkAmounts.clamp(fluid.getCount() * 250);
    }
    @Override public void yukisaki$setMilkAmount(int amount) {
        String type = yukisaki$content();
        if (MappedFluids.managed(type)) yukisaki$setMappedFluid(yukisaki$tank().getFluid(), amount);
        else yukisaki$setContent(type, amount, yukisaki$limit);
    }
    @Override public void yukisaki$setMappedFluid(SoftFluidStack fluid, int amount) {
        yukisaki$type = CauldronContents.type(fluid);
        yukisaki$limit = 1000;
        yukisaki$amount = MilkAmounts.clamp(amount);
        yukisaki$tank().setFluid(fluid.copyWithCount(MilkAmounts.displayLayers(yukisaki$amount, yukisaki$limit)));
        yukisaki$tile().setChanged();
    }
    @Override public void yukisaki$setContent(String type, int amount, int capacity) {
        yukisaki$type = type;
        yukisaki$limit = CauldronContents.shake(type) ? Math.max(250, Math.min(16000, capacity)) : 1000;
        yukisaki$amount = Math.max(0, Math.min(yukisaki$limit, amount));
        yukisaki$tank().setFluid(CauldronContents.soft(type, MilkAmounts.displayLayers(yukisaki$amount, yukisaki$limit)));
        yukisaki$tile().setChanged(); // Original empty -> ordinary cauldron behavior is retained.
    }
    @Inject(method = "m_142466_", at = @At("TAIL"))
    private void yukisaki$load(CompoundTag tag, CallbackInfo ci) {
        yukisaki$type = tag.contains("sd_content") ? tag.getString("sd_content") : "milk";
        yukisaki$limit = CauldronContents.shake(yukisaki$type) ? Math.max(250, Math.min(16000, tag.getInt("sd_capacity"))) : 1000;
        yukisaki$amount = tag.contains("sd_milk_mb") ? Math.max(0, Math.min(yukisaki$limit, tag.getInt("sd_milk_mb"))) : -1;
        yukisaki$unpackStoredGlow();
    }

    @Unique private void yukisaki$unpackStoredGlow() {
        var fluid = yukisaki$tank().getFluid();
        var base = CauldronGlow.unpack(fluid);
        if (base != fluid) {
            hasGlowInk = true;
            yukisaki$tank().setFluid(base);
            if (yukisaki$amount >= 0) yukisaki$type = CauldronContents.type(base);
        }
    }
    @Inject(method = "m_183515_", at = @At("TAIL"))
    private void yukisaki$save(CompoundTag tag, CallbackInfo ci) {
        if (yukisaki$amount >= 0) {
            tag.putInt("sd_milk_mb", yukisaki$amount);
            tag.putString("sd_content", yukisaki$type);
            tag.putInt("sd_capacity", yukisaki$limit);
        }
    }
    @Inject(method = "m_6596_", at = @At("HEAD"))
    private void yukisaki$reconcileExternalLayers(CallbackInfo ci) {
        yukisaki$unpackStoredGlow();
        if (yukisaki$amount < 0) return;
        SoftFluidStack fluid = yukisaki$tank().getFluid();
        if (!fluid.isEmpty() && !yukisaki$type.equals(yukisaki$content())) { yukisaki$amount = -1; return; }
        if (CauldronContents.shake(yukisaki$type)) {
            // Milkshake containers are exclusively handled by our interaction bridge.
            // Native evaporation can remove visible layers; never create extra servings.
            int oldLayers = MilkAmounts.displayLayers(yukisaki$amount, yukisaki$limit);
            if (fluid.getCount() < oldLayers) yukisaki$amount = Math.min(yukisaki$amount, (fluid.getCount() * yukisaki$limit / 1000) * 250);
        } else yukisaki$amount = MilkAmounts.reconcileLayers(yukisaki$amount, fluid.getCount());
    }
    @Inject(method = "m_6596_", at = @At("RETURN"))
    private void yukisaki$refreshHeat(CallbackInfo ci) {
        var tile = yukisaki$tile();
        HeatSources.contentsChanged(tile.getLevel(), tile.getBlockPos());
    }

    @Inject(method = "getFluidInTank(I)Lnet/minecraftforge/fluids/FluidStack;", at = @At("HEAD"), cancellable = true)
    private void yukisaki$contents(int index, CallbackInfoReturnable<FluidStack> cir) {
        if (yukisaki$tile().isRemoved()) { cir.setReturnValue(FluidStack.EMPTY); return; }
        int stored = yukisaki$milkAmount();
        if (stored >= 0) cir.setReturnValue(index == 0 ? MappedFluids.contents(this, stored) : FluidStack.EMPTY);
    }
    @Inject(method = "fill", at = @At("HEAD"), cancellable = true)
    private void yukisaki$fill(FluidStack input, FluidAction action, CallbackInfoReturnable<Integer> cir) {
        if (yukisaki$tile().isRemoved()) { cir.setReturnValue(0); return; }
        int stored = yukisaki$milkAmount();
        if (stored < 0) return;
        var mapped = MappedFluids.fromForge(input);
        var base = CauldronGlow.unpack(mapped);
        if (CauldronPotions.different(this, base)) {
            cir.setReturnValue(input.getAmount() >= 250 ? CauldronPotions.mix(this, mapped, action) : 0);
            return;
        }
        if (base.is(BuiltInSoftFluids.WATER) || MappedFluids.managed(CauldronContents.type(base))) {
            int accepted = stored == 0 || yukisaki$tank().getFluid().isFluidEqual(base) ? MilkAmounts.fill(stored, input.getAmount()) : 0;
            if (accepted > 0 && action.execute()) {
                if (base != mapped) hasGlowInk = true;
                yukisaki$setMappedFluid(base, stored + accepted);
            }
            cir.setReturnValue(accepted);
            return;
        }
        String type = CauldronContents.type(input);
        int accepted = !type.isEmpty() && (stored == 0 || type.equals(yukisaki$content())) ? MilkAmounts.fill(stored, input.getAmount()) : 0;
        if (accepted > 0 && action.execute()) yukisaki$setContent(type, stored + accepted, 1000);
        cir.setReturnValue(accepted);
    }
    @Inject(method = "drain(ILnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;", at = @At("HEAD"), cancellable = true)
    private void yukisaki$drain(int requested, FluidAction action, CallbackInfoReturnable<FluidStack> cir) {
        if (yukisaki$tile().isRemoved()) { cir.setReturnValue(FluidStack.EMPTY); return; }
        int stored = yukisaki$milkAmount();
        if (stored < 0) return;
        String type = yukisaki$content();
        int taken = CauldronContents.liquid(type) || MappedFluids.managed(type) ? MilkAmounts.drain(stored, requested) : 0;
        var result = MappedFluids.contents(this, stored);
        cir.setReturnValue(yukisaki$finishDrain(result, stored, taken, action));
    }
    @Inject(method = "drain(Lnet/minecraftforge/fluids/FluidStack;Lnet/minecraftforge/fluids/capability/IFluidHandler$FluidAction;)Lnet/minecraftforge/fluids/FluidStack;", at = @At("HEAD"), cancellable = true)
    private void yukisaki$drainTyped(FluidStack requested, FluidAction action, CallbackInfoReturnable<FluidStack> cir) {
        if (yukisaki$tile().isRemoved()) { cir.setReturnValue(FluidStack.EMPTY); return; }
        int stored = yukisaki$milkAmount();
        if (stored < 0) return;
        var result = MappedFluids.contents(this, stored);
        int taken = result.isFluidEqual(requested) ? MilkAmounts.drain(stored, requested.getAmount()) : 0;
        cir.setReturnValue(yukisaki$finishDrain(result, stored, taken, action));
    }
    @Unique
    private FluidStack yukisaki$finishDrain(FluidStack result, int stored, int taken, FluidAction action) {
        if (!result.isEmpty()) result.setAmount(taken);
        if (taken > 0 && action.execute()) yukisaki$setMilkAmount(stored - taken);
        return result;
    }
    @Inject(method = "isFluidValid", at = @At("HEAD"), cancellable = true)
    private void yukisaki$valid(int index, FluidStack input, CallbackInfoReturnable<Boolean> cir) {
        if (yukisaki$tile().isRemoved()) { cir.setReturnValue(false); return; }
        int stored = yukisaki$milkAmount();
        if (stored >= 0) {
            var mapped = MappedFluids.fromForge(input);
            var base = CauldronGlow.unpack(mapped);
            if (base.is(BuiltInSoftFluids.WATER) || MappedFluids.managed(CauldronContents.type(base))) {
                cir.setReturnValue(index == 0 && (stored == 0 || yukisaki$tank().getFluid().isFluidEqual(base)
                        || (CauldronPotions.different(this, base) && CauldronPotions.mix(this, mapped, FluidAction.SIMULATE) == 250)));
                return;
            }
            String type = CauldronContents.type(input);
            cir.setReturnValue(index == 0 && !type.isEmpty() && (stored == 0 || type.equals(yukisaki$content())));
        }
    }
}
