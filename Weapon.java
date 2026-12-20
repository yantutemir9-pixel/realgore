package dev.realgore;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * What hurt the victim: how sharp / how blunt it is.
 * sharp -> how much it bleeds, blunt -> how much it bruises.
 */
public record Weapon(Kind kind, float sharp, float blunt, String item) {

    public enum Kind { FIST, CLAW, BITE, BLADE, AXE, PIERCE, BLUNT, HEAVY_BLUNT, ARROW, EXPLOSION, FALL, THORN }

    public float estimate() {
        return switch (kind) {
            case FIST -> 1.5f;
            case FALL -> 3f;
            case THORN -> 1f;
            default -> 4f;
        };
    }

    /** True if this weapon would get blood smeared on it. */
    public boolean getsBloody() {
        return (kind == Kind.BLADE || kind == Kind.AXE || kind == Kind.PIERCE) && !item.isEmpty();
    }

    public static String typePath(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
    }

    /** Returns null for damage we do not want gore for (fire, drowning, magic ...). */
    public static Weapon classify(DamageSource src) {
        if (src.is(DamageTypeTags.IS_EXPLOSION)) return new Weapon(Kind.EXPLOSION, 0.7f, 0.9f, "");
        if (src.is(DamageTypeTags.IS_FALL)) return new Weapon(Kind.FALL, 0f, 1.0f, "");
        if (src.is(DamageTypes.CACTUS) || src.is(DamageTypes.SWEET_BERRY_BUSH)) return new Weapon(Kind.THORN, 0.25f, 0f, "");
        if (src.is(DamageTypes.STALAGMITE) || src.is(DamageTypes.FALLING_STALACTITE)) return new Weapon(Kind.PIERCE, 1.0f, 0.2f, "");
        if (src.is(DamageTypes.FALLING_ANVIL)) return new Weapon(Kind.HEAVY_BLUNT, 0.1f, 1.5f, "");

        Entity direct = src.getDirectEntity();
        Entity cause = src.getEntity();

        if (direct != null && direct != cause) {
            String t = typePath(direct);
            if (t.equals("arrow") || t.equals("spectral_arrow")) return new Weapon(Kind.ARROW, 0.9f, 0.15f, "");
            if (t.equals("trident")) return new Weapon(Kind.PIERCE, 1.0f, 0.1f, "");
            return null;
        }

        if (cause instanceof LivingEntity attacker) {
            ItemStack held = attacker.getMainHandItem();
            if (held.isEmpty()) {
                if (attacker instanceof Player) return new Weapon(Kind.FIST, 0f, 0.55f, "");
                String t = typePath(attacker);
                return switch (t) {
                    case "spider", "cave_spider", "wolf", "fox", "bee", "cat", "ocelot", "silverfish", "endermite" ->
                            new Weapon(Kind.BITE, 0.45f, 0.1f, "");
                    case "iron_golem", "warden", "ravager", "hoglin", "zoglin", "polar_bear", "goat", "panda", "camel", "llama" ->
                            new Weapon(Kind.HEAVY_BLUNT, 0.05f, 1.2f, "");
                    default -> new Weapon(Kind.CLAW, 0.35f, 0.35f, "");
                };
            }
            String id = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
            return fromItem(id);
        }
        return null;
    }

    private static float tier(String id) {
        if (id.startsWith("wooden_")) return 0.25f;
        if (id.startsWith("stone_")) return 0.45f;
        if (id.startsWith("golden_")) return 0.5f;
        if (id.startsWith("copper_")) return 0.55f;
        if (id.startsWith("iron_")) return 0.8f;
        if (id.startsWith("diamond_")) return 1.0f;
        if (id.startsWith("netherite_")) return 1.2f;
        return 0.5f;
    }

    private static Weapon fromItem(String id) {
        float tier = tier(id);
        if (id.contains("pickaxe")) return new Weapon(Kind.PIERCE, tier * 0.8f, 0.4f, id);
        if (id.contains("axe")) return new Weapon(Kind.AXE, tier * 1.3f, 0.6f, id);
        if (id.contains("sword")) return new Weapon(Kind.BLADE, tier, 0.15f, id);
        if (id.contains("spear") || id.equals("trident")) return new Weapon(Kind.PIERCE, tier * 0.9f, 0.1f, id);
        if (id.contains("hoe")) return new Weapon(Kind.BLADE, tier * 0.6f, 0.2f, id);
        if (id.contains("shovel")) return new Weapon(Kind.BLUNT, 0.05f, 1.0f, id);
        if (id.equals("mace")) return new Weapon(Kind.HEAVY_BLUNT, 0f, 1.7f, id);
        if (id.equals("shears")) return new Weapon(Kind.PIERCE, 0.4f, 0.1f, id);
        return new Weapon(Kind.BLUNT, 0f, 0.6f, id);
    }
}
