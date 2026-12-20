package dev.realgore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/** Core gore logic. Everything here is client-side and purely cosmetic. */
public final class GoreManager {
    private static final Random R = new Random();
    private static final Map<Integer, EntityGore> STATES = new HashMap<>();
    private static final List<Pending> PENDING = new ArrayList<>();

    private static ClientLevel lastLevel;
    private static int lastPlayerId = -1;
    private static boolean lastPlayerDead;
    private static boolean wasSleeping;

    private static final Set<String> NO_BLOOD = Set.of(
            "armor_stand", "ender_dragon", "wither", "slime", "magma_cube", "iron_golem", "snow_golem",
            "copper_golem", "blaze", "ghast", "shulker", "vex", "allay", "end_crystal", "creeper");
    private static final Set<String> BONE = Set.of("skeleton", "stray", "bogged", "wither_skeleton");

    private static final class Pending {
        LivingEntity victim;
        Weapon weapon;
        Vec3 hit;
        Vec3 dir;
        int attackerId;
        float healthBefore;
        int age;
    }

    private GoreManager() {}

    /** 0 = no blood, 1 = red blood, 2 = bone chips. */
    public static int bloodType(LivingEntity e) {
        String t = Weapon.typePath(e);
        if (NO_BLOOD.contains(t)) return 0;
        if (BONE.contains(t)) return 2;
        return 1;
    }

    public static EntityGore localState() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return null;
        return STATES.get(mc.player.getId());
    }

    // ------------------------------------------------------------------ hit intake

    /** Called from the LivingEntity#handleDamageEvent mixin (client side only). */
    public static void onDamage(LivingEntity victim, DamageSource src) {
        if (!GoreConfig.enabled) return;
        if (bloodType(victim) == 0) return;
        Weapon w = Weapon.classify(src);
        if (w == null) return;

        AABB box = victim.getBoundingBox().inflate(0.05);
        double h = victim.getBbHeight();
        Vec3 up = new Vec3(0, 1, 0);
        Entity cause = src.getEntity();
        Entity direct = src.getDirectEntity();
        Vec3 hit;
        Vec3 dir;

        if (w.kind() == Weapon.Kind.FALL || w.kind() == Weapon.Kind.THORN) {
            hit = victim.position().add(0, h * 0.12, 0);
            dir = up;
        } else if (w.kind() == Weapon.Kind.EXPLOSION) {
            hit = victim.position().add(0, h * 0.5, 0);
            Vec3 sp = src.getSourcePosition();
            Vec3 d = sp != null ? hit.subtract(sp) : up;
            dir = d.lengthSqr() > 1e-6 ? d.normalize() : up;
        } else if (direct != null && direct != cause) {
            // projectile
            Vec3 p = direct.position();
            hit = new Vec3(Mth.clamp(p.x, box.minX, box.maxX), Mth.clamp(p.y, box.minY, box.maxY), Mth.clamp(p.z, box.minZ, box.maxZ));
            Vec3 mv = direct.getDeltaMovement();
            if (mv.lengthSqr() > 1e-4) {
                dir = mv.normalize();
            } else if (cause != null) {
                Vec3 d = hit.subtract(cause.getEyePosition());
                dir = d.lengthSqr() > 1e-6 ? d.normalize() : up;
            } else {
                dir = up;
            }
        } else if (cause != null) {
            // melee: ray from the attacker's eyes through the victim's hitbox
            Vec3 eye = cause.getEyePosition();
            Vec3 look = cause.getViewVector(1.0f);
            Optional<Vec3> o = box.clip(eye, eye.add(look.scale(7.0)));
            hit = o.orElse(victim.position().add(0, h * 0.65, 0));
            Vec3 d = hit.subtract(eye);
            dir = d.lengthSqr() > 1e-6 ? d.normalize() : up;
        } else {
            hit = victim.position().add(0, h * 0.6, 0);
            dir = up;
        }

        Pending ph = new Pending();
        ph.victim = victim;
        ph.weapon = w;
        ph.hit = hit;
        ph.dir = dir;
        ph.attackerId = cause != null ? cause.getId() : -1;
        // the new health value arrives a tick or two after the damage event
        ph.healthBefore = victim.getHealth();
        PENDING.add(ph);
    }

    private static void resolvePending() {
        Iterator<Pending> it = PENDING.iterator();
        while (it.hasNext()) {
            Pending ph = it.next();
            ph.age++;
            LivingEntity v = ph.victim;
            boolean dead = v.isDeadOrDying();
            float dmg = ph.healthBefore - v.getHealth();
            if (dmg <= 0.01f && !dead && ph.age < 3) continue;
            it.remove();
            if (dmg <= 0.01f) dmg = ph.weapon.estimate();
            if (v.level() instanceof ClientLevel lv) {
                apply(lv, ph, dmg, dead);
            }
        }
    }

    // ------------------------------------------------------------------ applying a hit

    private static Region region(LivingEntity v, double relH, float lx, float lz) {
        double w = Math.max(0.3, v.getBbWidth());
        if (v.getBbHeight() >= 1.5) {
            if (relH >= 0.80) return Region.HEAD;
            if (relH >= 0.38) {
                if (Math.abs(lx) > w * 0.34) return lx > 0 ? Region.LEFT_ARM : Region.RIGHT_ARM;
                return Region.TORSO;
            }
            return lx > 0 ? Region.LEFT_LEG : Region.RIGHT_LEG;
        }
        if (relH >= 0.5 && lz > 0) return Region.HEAD;
        if (relH < 0.3) return lx > 0 ? Region.LEFT_LEG : Region.RIGHT_LEG;
        return Region.TORSO;
    }

    private static void apply(ClientLevel lv, Pending ph, float dmg, boolean fatal) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity v = ph.victim;
        Weapon w = ph.weapon;
        int bt = bloodType(v);
        boolean bone = bt == 2;
        EntityGore g = STATES.computeIfAbsent(v.getId(), k -> new EntityGore());

        float dmgF = Mth.clamp(dmg / 6f, 0.4f, 1.8f);
        double yaw = Math.toRadians(v.yBodyRot);
        double s = Math.sin(yaw);
        double c = Math.cos(yaw);
        double dx = ph.hit.x - v.getX();
        double dz = ph.hit.z - v.getZ();
        double dy = ph.hit.y - v.getY();
        float lx = (float) (dx * c + dz * s);
        float lz = (float) (-dx * s + dz * c);
        double relH = dy / Math.max(0.1, v.getBbHeight());
        Region reg = region(v, relH, lx, lz);
        boolean wet = v.isInWater();

        float bleed = w.sharp() * dmgF;
        float bruise = w.blunt() * dmgF;

        if (!bone) {
            // nosebleed from repeated punches to the face
            if (reg == Region.HEAD && w.kind() == Weapon.Kind.FIST) {
                g.headPunchWindow = 160;
                g.headPunches++;
                if (g.headPunches >= 3 && lz > 0) {
                    float hh = (float) v.getBbHeight();
                    Wound nw = new Wound(Wound.Type.NOSE, Region.HEAD, 0f, hh * 0.87f, (float) Math.max(0.15, v.getBbWidth() * 0.35),
                            0.6f, 320, 6000);
                    g.add(nw);
                    DecalManager.attachWound(lv, v, nw);
                    GoreFx.spray(lv, v.position().add(0, hh * 0.87, 0).add(look(v).scale(v.getBbWidth() * 0.35)),
                            look(v), 4, 0.10f, wet, false);
                }
            }
            if (bleed >= 0.12f) {
                Wound cw = new Wound(Wound.Type.CUT, reg, lx, (float) dy, lz, Math.min(1.5f, bleed),
                        (int) (40 + bleed * 240), 12000);
                g.add(cw);
                DecalManager.attachWound(lv, v, cw);
            }
            if (bruise >= 0.18f) {
                Wound bw = new Wound(Wound.Type.BRUISE, reg, lx, (float) dy, lz, Math.min(1.5f, bruise), 0, 12000);
                g.add(bw);
                DecalManager.attachWound(lv, v, bw);
            }
            g.clothBlood = Math.min(1f, g.clothBlood + bleed * 0.22f * (fatal ? 1.8f : 1f));
        }

        // --- the visible burst
        float amount = bone ? (w.sharp() + w.blunt()) * 6f : bleed * 14f + (bruise > 0.8f ? 3f : 0f);
        if (fatal) amount = amount * 2.2f + 8f;
        if (amount >= 1f) {
            float speed = 0.10f + 0.12f * dmgF;
            GoreFx.spray(lv, ph.hit, ph.dir, amount, speed, wet, bone);
        }
        if (fatal && !bone && !wet) {
            Vec3 base = v.position();
            GoreFx.addStain(lv, base.x, base.z, base.y, 0.5f + (float) v.getBbHeight() * 0.25f, 1600);
            for (int i = 0; i < 3; i++) {
                GoreFx.addStain(lv, base.x + ph.dir.x * (0.6 + i * 0.5) + R.nextGaussian() * 0.2,
                        base.z + ph.dir.z * (0.6 + i * 0.5) + R.nextGaussian() * 0.2, base.y,
                        0.15f + R.nextFloat() * 0.2f, 1000);
            }
        }

        // --- sounds
        if (GoreConfig.sounds && mc.player != null && mc.player.distanceToSqr(ph.hit) < 24 * 24) {
            if (bleed > 0.3f && !bone) {
                lv.playLocalSound(ph.hit.x, ph.hit.y, ph.hit.z, SoundEvents.SLIME_BLOCK_HIT, SoundSource.PLAYERS,
                        fatal ? 0.8f : 0.5f, 0.55f + R.nextFloat() * 0.2f, false);
            }
            if (bruise >= 0.9f || bone) {
                lv.playLocalSound(ph.hit.x, ph.hit.y, ph.hit.z, SoundEvents.BONE_BLOCK_BREAK, SoundSource.PLAYERS,
                        0.4f, 0.8f + R.nextFloat() * 0.2f, false);
            }
        }

        // --- blood on whoever did it (and on the local player if standing close)
        Entity attacker = ph.attackerId >= 0 ? lv.getEntity(ph.attackerId) : null;
        if (!bone && attacker instanceof LivingEntity a && attacker != v) {
            EntityGore ag = STATES.computeIfAbsent(a.getId(), k -> new EntityGore());
            if (bleed >= 0.15f) {
                ag.clothBlood = Math.min(1f, ag.clothBlood + bleed * 0.16f * (fatal ? 2f : 1f));
                if (w.getsBloody()) {
                    ag.weaponBlood = Math.min(1f, ag.weaponBlood + bleed * 0.6f);
                    ag.weaponItem = w.item();
                }
            }
        }
        if (mc.player != null && !bone) {
            double dist = Math.sqrt(mc.player.distanceToSqr(ph.hit));
            if (mc.player == attacker && bleed >= 0.5f && dist <= 4.5) {
                ScreenGore.spatter(Math.round(bleed * (fatal ? 4f : 2f)), mc.player.isUnderWater());
            } else if (mc.player != v && mc.player != attacker && bleed >= 0.5f && dist < 3.0) {
                EntityGore lg = STATES.computeIfAbsent(mc.player.getId(), k -> new EntityGore());
                lg.clothBlood = Math.min(1f, lg.clothBlood + 0.05f * bleed);
                ScreenGore.spatter(1, mc.player.isUnderWater());
            }
        }

        // --- screen effects when *we* got hit
        if (mc.player == v) {
            ScreenGore.onLocalHit(dmg, bleed >= 0.15f, bruise >= 0.18f, fatal);
        }
    }

    private static Vec3 look(LivingEntity v) {
        double yaw = Math.toRadians(v.yBodyRot);
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    private static Vec3 worldPos(Entity e, Wound w) {
        double yaw = Math.toRadians(e instanceof LivingEntity le ? le.yBodyRot : e.getYRot());
        double s = Math.sin(yaw);
        double c = Math.cos(yaw);
        double dx = w.lx * c - w.lz * s;
        double dz = w.lx * s + w.lz * c;
        return new Vec3(e.getX() + dx, e.getY() + w.ly, e.getZ() + dz);
    }

    // ------------------------------------------------------------------ per tick

    public static void tick(Minecraft mc) {
        ClientLevel lv = mc.level;
        LocalPlayer p = mc.player;
        GoreFx.budget = GoreConfig.maxParticlesPerTick;

        if (lv == null || p == null) {
            resetAll();
            return;
        }
        if (lv != lastLevel) {
            // new world / dimension: drop everything that references the old one
            PENDING.clear();
            GoreFx.clear();
            CorpseManager.clear();
            STATES.keySet().removeIf(id -> id != lastPlayerId);
            lastLevel = lv;
        }
        if (mc.isPaused() || !GoreConfig.enabled) return;

        // respawn / dimension change gives us a new player object (and often a new id)
        if (p.getId() != lastPlayerId) {
            EntityGore old = STATES.remove(lastPlayerId);
            if (old != null && !lastPlayerDead) {
                STATES.put(p.getId(), old); // changed dimension: keep our injuries
            } else {
                ScreenGore.clear();         // died: fresh body
            }
            lastPlayerId = p.getId();
            wasSleeping = false;
        }
        lastPlayerDead = p.isDeadOrDying();

        CorpseManager.processPending(lv);
        resolvePending();
        tickStates(lv, p);
        DecalManager.tick(lv);
        CorpseManager.tick(lv);
        tickLocal(p);
        ScreenGore.tick();
    }

    private static void resetAll() {
        STATES.clear();
        PENDING.clear();
        GoreFx.clear();
        CorpseManager.clear();
        ScreenGore.clear();
        lastLevel = null;
        lastPlayerId = -1;
        lastPlayerDead = false;
        wasSleeping = false;
    }

    private static String heldPath(LivingEntity e) {
        ItemStack st = e.getMainHandItem();
        return st.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
    }

    private static void tickStates(ClientLevel lv, LocalPlayer p) {
        Vec3 ref = p.position();
        Iterator<Map.Entry<Integer, EntityGore>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, EntityGore> en = it.next();
            EntityGore g = en.getValue();
            Entity e = lv.getEntity(en.getKey());
            if (e == null) {
                if (++g.missingTicks > 100) it.remove();
                continue;
            }
            g.missingTicks = 0;
            if (!(e instanceof LivingEntity le)) {
                it.remove();
                continue;
            }
            boolean near = e.distanceToSqr(ref) < 40 * 40;
            boolean wet = e.isInWater();
            if (g.headPunchWindow > 0 && --g.headPunchWindow == 0) g.headPunches = 0;

            Iterator<Wound> wi = g.wounds.iterator();
            while (wi.hasNext()) {
                Wound w = wi.next();
                if (--w.life <= 0) {
                    w.dead = true;
                    wi.remove();
                    continue;
                }
                if (!near) continue;
                if (w.bleedTicks > 0) {
                    w.bleedTicks--;
                    int period = Math.max(2, 9 - (int) (w.severity * 5));
                    if (Math.floorMod(le.tickCount + w.id, period) == 0) {
                        GoreFx.drip(lv, worldPos(le, w), wet, w.severity);
                    }
                    if (!wet && w.bleedTicks % 25 == 0) {
                        GoreFx.addStain(lv, e.getX() + R.nextGaussian() * 0.15, e.getZ() + R.nextGaussian() * 0.15, e.getY(),
                                0.12f + 0.12f * w.severity, 900);
                    }
                }
            }

            if (near && bloodType(le) == 1) DecalManager.syncCloth(lv, le, g);

            // blood-soaked clothes drip a little
            if (near && !wet && g.clothBlood > 0.3f && R.nextFloat() < 0.02f * g.clothBlood) {
                double h = e.getBbHeight();
                GoreFx.drip(lv, new Vec3(e.getX() + R.nextGaussian() * 0.15, e.getY() + h * (0.25 + R.nextDouble() * 0.4),
                        e.getZ() + R.nextGaussian() * 0.15), false, 0.3f);
            }

            // blood on the blade: drops from the hand while it is still held
            if (g.weaponBlood > 0f) {
                if (!heldPath(le).equals(g.weaponItem)) {
                    g.weaponBlood = 0f;
                } else if (near && !wet && le.tickCount % 12 == 0 && g.weaponBlood > 0.12f) {
                    Vec3 hand = worldPos(e, new Wound(Wound.Type.CUT, Region.RIGHT_ARM, -0.35f, (float) (e.getBbHeight() * 0.5), 0.45f, 0, 0, 1));
                    GoreFx.drip(lv, hand, false, 0.2f);
                    g.weaponBlood = Math.max(0f, g.weaponBlood - 0.03f);
                }
            }

            // water: blood leaves the clothes / weapon and clouds the water
            if (wet && (g.clothBlood > 0.01f || g.weaponBlood > 0.01f)) {
                if (near && le.tickCount % 2 == 0) {
                    float amt = g.clothBlood * 0.6f + g.weaponBlood * 0.2f;
                    GoreFx.cloud(lv, new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ()), amt * 2.5f, e.getBbWidth() * 0.5);
                }
                g.clothBlood = Math.max(0f, g.clothBlood - 0.012f);
                g.weaponBlood = Math.max(0f, g.weaponBlood - 0.03f);
            }

            if (g.wounds.isEmpty() && g.clothBlood <= 0.001f && g.weaponBlood <= 0.001f && g.headPunches == 0) {
                it.remove();
            }
        }
    }

    private static void tickLocal(LocalPlayer p) {
        boolean sl = p.isSleeping();
        if (wasSleeping && !sl) {
            // slept: bruises and cuts heal, blood on the clothes stays
            EntityGore g = STATES.get(p.getId());
            if (g != null) g.clearWounds();
            ScreenGore.healBruises();
        }
        wasSleeping = sl;
        if (p.isUnderWater()) {
            ScreenGore.wash();
        }
    }
}
