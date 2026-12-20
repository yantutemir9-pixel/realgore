package dev.realgore;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** All particle / ground-stain helpers. Uses only vanilla particles so shaders keep working. */
public final class GoreFx {
    private static final Random R = new Random();
    /** Remaining particles allowed this tick (reset by GoreManager). */
    public static int budget = 0;

    private static ParticleOptions chunkRed;
    private static ParticleOptions chunkDark;
    private static ParticleOptions chunkBone;

    private GoreFx() {}

    private static void init() {
        if (chunkRed == null) {
            chunkRed = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
            chunkDark = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState());
            chunkBone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState());
        }
    }

    private static void put(ClientLevel lv, ParticleOptions o, double x, double y, double z, double vx, double vy, double vz) {
        if (budget <= 0) return;
        budget--;
        lv.addParticle(o, x, y, z, vx, vy, vz);
    }

    private static DustParticleOptions dust(int rgb, float scale) {
        return new DustParticleOptions(rgb, scale);
    }

    private static int redVar() {
        int r = 0x68 + R.nextInt(0x58);
        int g = R.nextInt(0x12);
        return (r << 16) | (g << 8) | g;
    }

    /** Blood (or bone chips) bursting out of a wound. */
    public static void spray(ClientLevel lv, Vec3 p, Vec3 dir, float amount, float speed, boolean wet, boolean bone) {
        init();
        int n = Mth.clamp(Math.round(amount * GoreConfig.bloodAmount), 1, 70);
        for (int i = 0; i < n; i++) {
            boolean back = i % 4 == 3; // some spatter flies back toward the attacker
            Vec3 d = back ? dir.scale(-0.5) : dir;
            double sp = speed * (0.45 + R.nextDouble() * 0.9);
            double vx = d.x * sp + R.nextGaussian() * 0.06;
            double vy = d.y * sp + 0.05 + R.nextDouble() * 0.10;
            double vz = d.z * sp + R.nextGaussian() * 0.06;
            double ox = R.nextGaussian() * 0.04;
            double oy = R.nextGaussian() * 0.04;
            double oz = R.nextGaussian() * 0.04;
            if (bone) {
                put(lv, chunkBone, p.x + ox, p.y + oy, p.z + oz, vx, vy, vz);
                if (i % 3 == 0) put(lv, dust(0xE8E4D0, 0.8f), p.x + ox, p.y + oy, p.z + oz, vx * 0.5, vy * 0.5, vz * 0.5);
            } else if (i % 3 == 0) {
                put(lv, dust(redVar(), 0.9f + R.nextFloat() * 0.8f), p.x + ox, p.y + oy, p.z + oz, vx, vy, vz);
            } else {
                put(lv, R.nextInt(3) == 0 ? chunkDark : chunkRed, p.x + ox, p.y + oy, p.z + oz, vx, vy, vz);
            }
        }
        if (wet && !bone) cloud(lv, p, amount * 0.5f, 0.3);
    }

    /** Slow red cloud: blood mixing into water. */
    public static void cloud(ClientLevel lv, Vec3 p, float amount, double spread) {
        int n = Mth.clamp(Math.round(amount * GoreConfig.bloodAmount * 1.5f), 1, 24);
        for (int i = 0; i < n; i++) {
            put(lv, dust(0x8B0A0A + (R.nextInt(0x30) << 16), 1.6f + R.nextFloat() * 1.2f),
                    p.x + R.nextGaussian() * spread,
                    p.y + R.nextGaussian() * spread * 0.6,
                    p.z + R.nextGaussian() * spread,
                    R.nextGaussian() * 0.01, 0.005 + R.nextDouble() * 0.01, R.nextGaussian() * 0.01);
        }
    }

    /** One blood drop falling from a wound / soaked clothing / bloody blade. */
    public static void drip(ClientLevel lv, Vec3 p, boolean wet, float sev) {
        init();
        if (wet) {
            cloud(lv, p, 0.5f + sev, 0.15);
        } else {
            put(lv, R.nextInt(4) == 0 ? chunkDark : chunkRed, p.x, p.y, p.z,
                    R.nextGaussian() * 0.01, -0.02, R.nextGaussian() * 0.01);
        }
    }

    /** Faint purple motes hovering over a bruise. */
    public static void bruiseMote(ClientLevel lv, Vec3 p) {
        put(lv, dust(0x6A3FA0, 0.45f), p.x, p.y, p.z, 0, 0.002, 0);
    }

    /** Body turning to dust. */
    public static void dustBurst(ClientLevel lv, double cx, double cy, double cz, double radius, int n) {
        for (int i = 0; i < n; i++) {
            ParticleOptions o = R.nextBoolean() ? ParticleTypes.ASH : dust(0x9A9486, 1.0f);
            put(lv, o,
                    cx + (R.nextDouble() * 2 - 1) * radius,
                    cy + R.nextDouble() * 0.5,
                    cz + (R.nextDouble() * 2 - 1) * radius,
                    R.nextGaussian() * 0.01, 0.02 + R.nextDouble() * 0.03, R.nextGaussian() * 0.01);
        }
    }

    // ---------------------------------------------------------------- ground stains

    private static final class Stain {
        double x, y, z;
        float r;
        int life, max;
    }

    private static final List<Stain> STAINS = new ArrayList<>();

    public static void clear() {
        STAINS.clear();
    }

    public static void addStain(ClientLevel lv, double x, double z, double fromY, float radius, int life) {
        if (!GoreConfig.groundStains) return;
        double gy = groundY(lv, x, fromY, z);
        if (Double.isNaN(gy)) return;
        if (STAINS.size() >= 140) STAINS.remove(0);
        Stain s = new Stain();
        s.x = x;
        s.y = gy + 0.03;
        s.z = z;
        s.r = radius;
        s.life = life;
        s.max = life;
        STAINS.add(s);
    }

    private static double groundY(ClientLevel lv, double x, double y, double z) {
        BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(y + 0.6);
        int bottom = Mth.floor(y) - 8;
        for (int by = top; by > bottom; by--) {
            bp.set(bx, by, bz);
            BlockState st = lv.getBlockState(bp);
            VoxelShape sh = st.getCollisionShape(lv, bp);
            if (!sh.isEmpty()) {
                return by + sh.max(Direction.Axis.Y);
            }
        }
        return Double.NaN;
    }

    /** Long-lived pools: re-emitted dark red specks lying just above the floor. */
    public static void tickStains(ClientLevel lv, Vec3 ref) {
        Iterator<Stain> it = STAINS.iterator();
        while (it.hasNext()) {
            Stain s = it.next();
            if (--s.life <= 0) {
                it.remove();
                continue;
            }
            if (ref.distanceToSqr(s.x, s.y, s.z) > 28 * 28) continue;
            float fade = s.life < 200 ? s.life / 200f : 1f;
            float n = (0.3f + s.r * 1.4f) * fade * GoreConfig.bloodAmount;
            int k = (int) n + (R.nextFloat() < n - (int) n ? 1 : 0);
            for (int i = 0; i < k; i++) {
                double a = R.nextDouble() * Math.PI * 2;
                double d = Math.sqrt(R.nextDouble()) * s.r;
                int rgb = (0x55 + R.nextInt(0x30)) << 16;
                put(lv, dust(rgb, 0.7f + s.r * 0.7f), s.x + Math.cos(a) * d, s.y, s.z + Math.sin(a) * d, 0, 0, 0);
            }
        }
    }
}
