package com.ashbill.yukisaki.mixin.vvvf;

import com.simibubi.create.content.trains.entity.Carriage.DimensionalCarriageEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.CarriageParticles;
import com.simibubi.create.content.trains.entity.CarriageSounds;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.ashbill.yukisaki.compat.vvvf.RailJointSound;
import com.ashbill.yukisaki.compat.vvvf.TrainTone;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.ashbill.yukisaki.compat.vvvf.TrainAudio;
/**client class*/
@Mixin(value=CarriageContraptionEntity.class,remap=false,priority=900)
abstract class CarriageEffectsMixin{

    @WrapOperation(method="tickContraption()V",at=@At(value="INVOKE",
            target="Lcom/simibubi/create/content/trains/entity/CarriageSounds;tick(Lcom/simibubi/create/content/trains/entity/Carriage$DimensionalCarriageEntity;)V"))
    private void yukisaki$sound(CarriageSounds sounds,DimensionalCarriageEntity dce, Operation<Void> suppressed){
        var entity = (CarriageContraptionEntity)(Object)this;
        var train = entity.getCarriage().train;
        TrainAudio.observe(train);
        if (yukisaki$nativeEffects()) sounds.tick(dce);
        else if (((TrainTone) train).niijima$getVolume() > 0)
            RailJointSound.tick(entity, dce.pivot != null);
    }
    @WrapOperation(method="tickContraption()V",at=@At(value="INVOKE",
            target="Lcom/simibubi/create/content/trains/entity/CarriageParticles;tick(Lcom/simibubi/create/content/trains/entity/Carriage$DimensionalCarriageEntity;)V"))
    private void yukisaki$particles(CarriageParticles particles,DimensionalCarriageEntity dce, Operation<Void> suppressed){
        if (yukisaki$nativeEffects()) particles.tick(dce);
    }

    @Unique
    private boolean yukisaki$nativeEffects(){
        CarriageContraptionEntity entity = (CarriageContraptionEntity) (Object) this;
        return ((TrainTone) entity.getCarriage().train).niijima$getTone() == 0;
    }
}
