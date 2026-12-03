package dev.sinsuit;

import org.bukkit.configuration.ConfigurationSection;

/** Configurable base stats with a modest global upgrade for the suit set. */
public record SinStats(
        double health,
        double armor,
        double toughness,
        double attackDamage,
        double attackSpeed,
        double moveSpeed,
        double knockbackResistance,
        double damageTaken,
        double cleave,
        double lifesteal,
        double regenPerSecond) {

    static SinStats load(ConfigurationSection own, ConfigurationSection def) {
        return new SinStats(
                get(own, def, "health", 380) * 1.20,
                get(own, def, "armor", 30) + 6,
                get(own, def, "toughness", 20) + 4,
                get(own, def, "attack-damage", 36) * 1.15,
                get(own, def, "attack-speed", 1.5),
                get(own, def, "move-speed", 0.25),
                get(own, def, "knockback-resistance", 1.0),
                get(own, def, "damage-taken", 0.70) * 0.90,
                get(own, def, "cleave", 0.45),
                get(own, def, "lifesteal", 0.0),
                get(own, def, "regen-per-second", 4.0) * 1.15);
    }

    private static double get(ConfigurationSection own, ConfigurationSection def, String key, double fallback) {
        double base = def != null ? def.getDouble(key, fallback) : fallback;
        return own != null ? own.getDouble(key, base) : base;
    }
}
