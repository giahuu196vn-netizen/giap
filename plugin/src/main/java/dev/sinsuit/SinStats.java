package dev.sinsuit;

import org.bukkit.configuration.ConfigurationSection;

/** Chi so nen cua 1 bo giap. Gia tri thieu trong section rieng se lay tu stats.default. */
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
                get(own, def, "health", 380),
                get(own, def, "armor", 30),
                get(own, def, "toughness", 20),
                get(own, def, "attack-damage", 36),
                get(own, def, "attack-speed", 1.5),
                get(own, def, "move-speed", 0.25),
                get(own, def, "knockback-resistance", 1.0),
                get(own, def, "damage-taken", 0.70),
                get(own, def, "cleave", 0.45),
                get(own, def, "lifesteal", 0.0),
                get(own, def, "regen-per-second", 4.0));
    }

    private static double get(ConfigurationSection own, ConfigurationSection def, String key, double fallback) {
        double base = def != null ? def.getDouble(key, fallback) : fallback;
        return own != null ? own.getDouble(key, base) : base;
    }
}
