package dev.realgore.mixin;

import dev.realgore.CorpseManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

    /** The server removed an entity: if it is a dead mob / player, keep it as a client-side corpse. */
    @Inject(method = "removeEntity", at = @At("HEAD"))
    private void realgore$beforeRemove(int entityId, Entity.RemovalReason reason, CallbackInfo ci) {
        Entity e = ((ClientLevel) (Object) this).getEntity(entityId);
        if (e != null) {
            CorpseManager.consider(e);
        }
    }
}
