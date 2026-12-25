package com.fiskmods.heroes.mixin.client;

import com.fiskmods.heroes.common.hero.IntangibilityHelper;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {

    @Inject(method = "moveTowardsClosestSpace(DD)V", at = @At("HEAD"), cancellable = true)
    private void fiskheroes$skipPushOutWhenIntangible(double x, double z, CallbackInfo ci) {
        if (IntangibilityHelper.isIntangible((Entity) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "suffocatesAt(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void fiskheroes$noClientSuffocationWhenIntangible(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (IntangibilityHelper.isIntangible((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
