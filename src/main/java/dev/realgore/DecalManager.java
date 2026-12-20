package dev.realgore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.TagValueInput;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Real decals. Every stain is a client-side vanilla text_display entity showing a flat glyph:
 * ground stains lie flat on the floor, wound / bruise / blood marks sit on the victim's body
 * and follow it around. Nothing is sent to the server.
 */
public final class DecalManager {
    private static final Random R = new Random();
    private static final String DOT = "\u25CF";
    private static final String BAR = "|";
    private static final int MAX = 260;
    /** Client-only entities get negative ids so they can never clash with server entity ids. */
    private static int nextId = -2_000_000;
    private static boolean warned;

    private static final class Decal {
        Display.TextDisplay ent;
        boolean ground;
        int life;
        int owner;
        Wound wound;
        int slot = -1;
        float lx, ly, lz, dy;
    }

    private static final List<Decal> ALL = new ArrayList<>();
    private static final Map<Integer, List<Decal>> CLOTH = new HashMap<>();
    private static final Map<Integer, Integer> CLOTH_WANT = new HashMap<>();

    // local x (entity's left +), z (forward +), height fraction of the body
    private static final float[][] CLOTH_SPOTS = {
            {0.10f, 0.15f, 0.62f}, {-0.12f, -0.15f, 0.55f}, {0.30f, 0.0f, 0.50f},
            {-0.30f, 0.05f, 0.66f}, {0.05f, 0.15f, 0.42f}
    };

    private DecalManager() {}

    public static void clear() {
        ALL.clear();
        CLOTH.clear();
        CLOTH_WANT.clear();
    }

    // ------------------------------------------------------------------ creation

    private static Display.TextDisplay make(ClientLevel lv, String glyph, int rgb, float sx, float sy,
                                            double x, double y, double z, float yaw, float pitch) {
        if (ALL.size() >= MAX) dropOldestGround(lv);
        if (ALL.size() >= MAX) return null;
        String snbt = String.format(Locale.ROOT,
                "{Pos:[%fd,%fd,%fd],Rotation:[%ff,%ff],text:{text:\"%s\",color:\"#%06X\"},background:0,shadow:0b,"
                        + "see_through:0b,default_background:0b,line_width:400,alignment:\"center\",billboard:\"fixed\","
                        + "view_range:1.5f,teleport_duration:0,"
                        + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
                        + "scale:[%ff,%ff,1f],translation:[0f,%ff,0f]}}",
                x, y, z, yaw, pitch, glyph, rgb & 0xFFFFFF, sx, sy, -0.1f * sy);
        try {
            CompoundTag tag = TagParser.parseCompoundFully(snbt);
            Display.TextDisplay t = new Display.TextDisplay(EntityType.TEXT_DISPLAY, lv);
            t.load(TagValueInput.create(ProblemReporter.DISCARDING, lv.registryAccess(), tag));
            t.setId(nextId--);
            t.setPos(x, y, z);
            t.setYRot(yaw);
            t.setXRot(pitch);
            lv.addEntity(t);
            return t;
        } catch (Exception ex) {
            if (!warned) {
                warned = true;
                System.err.println("[RealGore] could not create decal: " + ex);
            }
            return null;
        }
    }

    private static void kill(ClientLevel lv, Decal d) {
        lv.removeEntity(d.ent.getId(), Entity.RemovalReason.DISCARDED);
    }

    private static void dropOldestGround(ClientLevel lv) {
        Iterator<Decal> it = ALL.iterator();
        while (it.hasNext()) {
            Decal d = it.next();
            if (d.ground) {
                kill(lv, d);
                it.remove();
                return;
            }
        }
    }

    /** A blood pool / splat lying flat on the floor. */
    public static void addGround(ClientLevel lv, double x, double groundY, double z, float radius, int life) {
        if (!GoreConfig.groundStains) return;
        if (!lv.getBlockState(BlockPos.containing(x, groundY + 0.5, z)).getFluidState().isEmpty()) return;
        float sc = Mth.clamp(radius * 10f, 0.8f, 8f);
        float yaw = R.nextFloat() * 360f;
        int rgb = ((0x50 + R.nextInt(0x30)) << 16) | (R.nextInt(8) << 8);
        int n = sc > 1.6f ? 3 : 2;
        for (int i = 0; i < n; i++) {
            float s = i == 0 ? sc : sc * (0.2f + R.nextFloat() * 0.25f);
            double ox = i == 0 ? 0 : R.nextGaussian() * radius * 0.8;
            double oz = i == 0 ? 0 : R.nextGaussian() * radius * 0.8;
            Display.TextDisplay t = make(lv, DOT, rgb,
                    s * (0.8f + R.nextFloat() * 0.5f), s * (0.8f + R.nextFloat() * 0.5f),
                    x + ox, groundY + 0.012 + 0.003 * i, z + oz, yaw + R.nextFloat() * 40f, 90f);
            if (t == null) return;
            Decal d = new Decal();
            d.ent = t;
            d.ground = true;
            d.life = life;
            ALL.add(d);
        }
    }

    // ------------------------------------------------------------------ body decals

    private static final class Pose {
        double x, y, z;
        float yaw;
    }

    /** Puts a local point (lx, ly, lz) onto the victim's body surface and works out which way it faces. */
    private static void pose(LivingEntity e, float lx, float ly, float lz, Pose out) {
        double h = e.getBbHeight();
        double half = e.getBbWidth() * 0.5;
        boolean tall = h >= 1.5;
        boolean head = tall && ly > h * 0.8;
        double depth = tall ? (head ? 0.26 : 0.15) : half * 0.9;
        double side = tall ? (head ? 0.26 : 0.30) : half * 0.9;
        double sx, sz, nx, nz;
        if (Math.abs(lz) / depth >= Math.abs(lx) / side) {
            double sg = lz >= 0 ? 1 : -1;
            sz = sg * depth;
            sx = Mth.clamp(lx, -side, side);
            nx = 0;
            nz = sg;
        } else {
            double sg = lx >= 0 ? 1 : -1;
            sx = sg * side;
            sz = Mth.clamp(lz, -depth, depth);
            nx = sg;
            nz = 0;
        }
        sx += nx * 0.02;
        sz += nz * 0.02;
        double yb = Math.toRadians(e.yBodyRot);
        double s = Math.sin(yb);
        double c = Math.cos(yb);
        out.x = e.getX() + sx * c - sz * s;
        out.y = e.getY() + ly;
        out.z = e.getZ() + sx * s + sz * c;
        double nwx = nx * c - nz * s;
        double nwz = nx * s + nz * c;
        out.yaw = (float) Math.toDegrees(Math.atan2(-nwx, nwz));
    }

    private static Decal bodyDecal(ClientLevel lv, LivingEntity e, String glyph, int rgb, float sx, float sy,
                                   float lx, float ly, float lz, float dy) {
        Pose p = new Pose();
        pose(e, lx, ly + dy, lz, p);
        Display.TextDisplay t = make(lv, glyph, rgb, sx, sy, p.x, p.y, p.z, p.yaw, 0f);
        if (t == null) return null;
        Decal d = new Decal();
        d.ent = t;
        d.owner = e.getId();
        d.lx = lx;
        d.ly = ly;
        d.lz = lz;
        d.dy = dy;
        ALL.add(d);
        return d;
    }

    /** Cut / bruise / nosebleed mark that stays on the body until the wound is gone. */
    public static void attachWound(ClientLevel lv, LivingEntity e, Wound w) {
        if (e == Minecraft.getInstance().player && w.region == Region.HEAD) return; // would sit in our own face
        boolean cut = w.type != Wound.Type.BRUISE;
        if (cut) {
            float sc = 0.5f + 0.5f * w.severity;
            Decal a = bodyDecal(lv, e, DOT, 0x7A0505, sc, sc * (0.9f + R.nextFloat() * 0.3f), w.lx, w.ly, w.lz, 0f);
            if (a != null) a.wound = w;
            Decal b = bodyDecal(lv, e, BAR, 0x650404, 0.45f, 1.6f + w.severity, w.lx, w.ly, w.lz, -0.10f - 0.05f * w.severity);
            if (b != null) b.wound = w;
        } else {
            float sc = 1.0f + 0.9f * w.severity;
            Decal a = bodyDecal(lv, e, DOT, 0x5A3F7C, sc, sc * (0.9f + R.nextFloat() * 0.3f), w.lx, w.ly, w.lz, 0f);
            if (a != null) a.wound = w;
        }
    }

    /** Keeps the blood stains on the clothes in step with how soaked they are. */
    public static void syncCloth(ClientLevel lv, LivingEntity e, EntityGore g) {
        if (e.isDeadOrDying()) {
            CLOTH_WANT.put(e.getId(), 0);
            return;
        }
        int want = Mth.clamp(Math.round(g.clothBlood * 5f), 0, 5);
        CLOTH_WANT.put(e.getId(), want);
        List<Decal> mine = CLOTH.computeIfAbsent(e.getId(), k -> new ArrayList<>());
        mine.removeIf(d -> d.ent.isRemoved());
        double h = e.getBbHeight();
        while (mine.size() < want) {
            int slot = mine.size();
            float[] sp = CLOTH_SPOTS[slot];
            float sc = 1.1f + R.nextFloat() * 1.0f;
            int rgb = ((0x60 + R.nextInt(0x20)) << 16) | (R.nextInt(6) << 8);
            Decal d = bodyDecal(lv, e, DOT, rgb, sc, sc, sp[0], (float) (sp[2] * h), sp[1], 0f);
            if (d == null) break;
            d.slot = slot;
            mine.add(d);
        }
    }

    // ------------------------------------------------------------------ per tick

    public static void tick(ClientLevel lv) {
        Pose p = new Pose();
        Iterator<Decal> it = ALL.iterator();
        while (it.hasNext()) {
            Decal d = it.next();
            if (d.ent.isRemoved()) {
                it.remove();
                continue;
            }
            if (d.ground) {
                if (--d.life <= 0) {
                    kill(lv, d);
                    it.remove();
                }
                continue;
            }
            Entity o = lv.getEntity(d.owner);
            LivingEntity le = o instanceof LivingEntity x ? x : null;
            boolean bad = le == null || le.isDeadOrDying()
                    || (d.wound != null && d.wound.dead)
                    || (d.slot >= 0 && d.slot >= CLOTH_WANT.getOrDefault(d.owner, 0));
            if (bad) {
                kill(lv, d);
                it.remove();
                List<Decal> l = CLOTH.get(d.owner);
                if (l != null) l.remove(d);
                continue;
            }
            pose(le, d.lx, d.ly + d.dy, d.lz, p);
            d.ent.setPos(p.x, p.y, p.z);
            d.ent.setYRot(p.yaw);
        }
    }
}
