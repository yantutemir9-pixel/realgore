package dev.realgore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side corpses. When the server removes a dead mob / player, we re-insert the very same
 * entity object into the client world under a random UUID so the body stays on the ground for
 * a few seconds, then falls apart into dust. Purely visual: the server knows nothing about it.
 */
public final class CorpseManager {
    private static final class Corpse {
        final LivingEntity entity;
        int ticksLeft;

        Corpse(LivingEntity e, int ticks) {
            this.entity = e;
            this.ticksLeft = ticks;
        }
    }

    private static final Map<Integer, Corpse> CORPSES = new HashMap<>();
    private static final List<LivingEntity> PENDING = new ArrayList<>();

    private CorpseManager() {}

    public static void clear() {
        CORPSES.clear();
        PENDING.clear();
    }

    public static boolean isCorpse(Entity e) {
        return !CORPSES.isEmpty() && CORPSES.containsKey(e.getId());
    }

    public static boolean eligible(LivingEntity e) {
        if (!(e instanceof Mob) && !(e instanceof Player)) return false;
        if (e == Minecraft.getInstance().player) return false;
        return GoreManager.bloodType(e) != 0;
    }

    /** Called from the ClientLevel#removeEntity mixin, before the entity is actually removed. */
    public static void consider(Entity e) {
        if (!GoreConfig.enabled || !GoreConfig.ragdoll) return;
        if (!(e instanceof LivingEntity le)) return;
        if (CORPSES.containsKey(le.getId())) return; // this is our own final removal
        if (!le.isDeadOrDying() || !eligible(le)) return;
        PENDING.add(le);
    }

    public static void processPending(ClientLevel lv) {
        if (PENDING.isEmpty()) return;
        for (LivingEntity e : new ArrayList<>(PENDING)) {
            if (lv.getEntity(e.getId()) != null) continue; // something else already took the id
            e.unsetRemoved();
            e.setUUID(UUID.randomUUID());
            lv.addEntity(e);
            e.setDeltaMovement(Vec3.ZERO);
            CORPSES.put(e.getId(), new Corpse(e, GoreConfig.corpseSeconds * 20));
            if (GoreManager.bloodType(e) == 1) {
                GoreFx.addStain(lv, e.getX(), e.getZ(), e.getY(), 0.55f + e.getBbHeight() * 0.2f, 1600);
            }
        }
        PENDING.clear();
    }

    public static void tick(ClientLevel lv) {
        if (CORPSES.isEmpty()) return;
        Iterator<Corpse> it = CORPSES.values().iterator();
        while (it.hasNext()) {
            Corpse c = it.next();
            LivingEntity e = c.entity;
            if (e.isRemoved()) {
                it.remove();
                continue;
            }
            c.ticksLeft--;

            // keep the "lying on its side" pose
            if (e.deathTime < 20) e.deathTime = 20;

            // very small physics: gravity + friction, so a body that died in the air still falls
            Vec3 v = e.getDeltaMovement();
            double g = e.isInWater() ? 0.01 : 0.08;
            v = new Vec3(v.x * 0.8, (v.y - g) * 0.98, v.z * 0.8);
            e.move(MoverType.SELF, v);
            if (e.onGround()) v = new Vec3(v.x * 0.5, 0, v.z * 0.5);
            e.setDeltaMovement(v);

            // the body slowly crumbles
            double radius = Math.max(0.4, e.getBbHeight() * 0.5);
            if (c.ticksLeft <= 40 && c.ticksLeft % 2 == 0) {
                GoreFx.dustBurst(lv, e.getX(), e.getY(), e.getZ(), radius, 4 + (40 - c.ticksLeft) / 4);
            }

            if (c.ticksLeft <= 0) {
                GoreFx.dustBurst(lv, e.getX(), e.getY(), e.getZ(), radius, 30);
                // remove while still registered, so the ClientLevel mixin knows it is our own removal
                lv.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
                it.remove();
            }
        }
    }
}
