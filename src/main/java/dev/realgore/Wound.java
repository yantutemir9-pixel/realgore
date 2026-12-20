package dev.realgore;

import java.util.concurrent.ThreadLocalRandom;

/** A single wound on an entity. Position is stored in the entity's local frame. */
public final class Wound {
    public enum Type { BRUISE, CUT, NOSE }

    public final Type type;
    public final Region region;
    /** Local coordinates: lx = entity's left (+) / right (-), ly = height above feet, lz = forward (+). */
    public final float lx, ly, lz;
    public float severity;
    public int bleedTicks;
    public int life;
    /** Set when the wound is gone (healed / expired) so its decals get removed. */
    public boolean dead;
    public final int id = ThreadLocalRandom.current().nextInt(1, 1000);

    public Wound(Type type, Region region, float lx, float ly, float lz, float severity, int bleedTicks, int life) {
        this.type = type;
        this.region = region;
        this.lx = lx;
        this.ly = ly;
        this.lz = lz;
        this.severity = severity;
        this.bleedTicks = bleedTicks;
        this.life = life;
    }
}
