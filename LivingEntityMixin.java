package dev.realgore.mixin;

import dev.realgore.CorpseManager;
import dev.realgore.GoreConfig;
import dev.realgore.GoreManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    /** The client learns about every hit through this call (ClientboundDamageEventPacket). */
    @Inject(method = "handleDamageEvent", at = @At("HEAD"))
    private void realgore$onDamage(DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level() instanceof ClientLevel) {
            GoreManager.onDamage(self, source);
        }
    }

    /** Event 60 = the white "poof" smoke when a dead mob disappears. We replace it with a corpse. */
    @Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
    private void realgore$entityEvent(byte id, CallbackInfo ci) {
        if (id == 60 && GoreConfig.enabled && GoreConfig.ragdoll) {
            LivingEntity self = (LivingEntity) (Object) this;
            if (self.isDeadOrDying() && CorpseManager.eligible(self)) {
                ci.cancel();
            }
        }
    }

    /** Corpses must not block the crosshair. */
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void realgore$pickable(CallbackInfoReturnable<Boolean> cir) {
        if (CorpseManager.isCorpse((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
