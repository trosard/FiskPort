package com.fiskmods.heroes.mixin;

import com.fiskmods.heroes.common.hero.IntangibilityHelper;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(method = "isInWall()Z", at = @At("HEAD"), cancellable = true)
    private void fiskheroes$noSuffocateWhenIntangible(CallbackInfoReturnable<Boolean> cir) {
        if (IntangibilityHelper.isIntangible((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
