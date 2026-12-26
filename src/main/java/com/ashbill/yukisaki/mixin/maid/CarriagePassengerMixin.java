package com.ashbill.yukisaki.mixin.maid;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class CarriagePassengerMixin {
    // Vanilla rebuilds the whole passenger list. Create clears sitting on eject,
    // but vanilla startRiding doesn't call Create's addSittingPassenger.
    @Inject(method = "handleSetEntityPassengersPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;ejectPassengers()V"))
    private void yukisaki$rememberSeatedMaids(CallbackInfo ci, @Local(ordinal = 0) Entity vehicle,
            @Share("seatedMaids") LocalRef<List<EntityMaid>> seated) {
        if (!(vehicle instanceof CarriageContraptionEntity)) return;
        for (Entity passenger : vehicle.getPassengers()) {
            if (passenger instanceof EntityMaid maid && maid.isMaidInSittingPose()) {
                if (seated.get() == null) seated.set(new ArrayList<>());
                seated.get().add(maid);
            }
        }
    }

    @Inject(method = "handleSetEntityPassengersPacket", at = @At("TAIL"))
    private void yukisaki$restoreSeatedMaids(CallbackInfo ci, @Local(ordinal = 0) Entity vehicle,
            @Share("seatedMaids") LocalRef<List<EntityMaid>> seated) {
        if (seated.get() == null) return;
        for (EntityMaid maid : seated.get()) {
            if (maid.getVehicle() == vehicle) maid.setInSittingPose(true);
        }
    }
}
