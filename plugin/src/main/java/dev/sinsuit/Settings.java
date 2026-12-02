package dev.sinsuit;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.potion.PotionEffectType;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Toan bo cau hinh o dang bat bien (record) - doc 1 lan khi load/reload. */
public record Settings(
        boolean debug,
        Henshin henshin,
        Combat combat,
        Debuffs debuffs,
        Hidden hidden,
        Aura aura,
        Skills skills,
        Test test,
        Map<Sin, SinStats> stats,
        Drawbacks drawbacks,
        Boss boss,
        Map<Sin, BossStats> bossStats) {

    public record Henshin(Set<String> worlds, int cooldownSec, boolean requireBelt,
                          int phase1, int phase2, int phase3, int slothHold,
                          int maxParticles, int durationSec, boolean allowGliding,
                          boolean grantAdvancement) {}

    public record Combat(double sonicBoomMult, double swarmRadius, double swarmPerEnemy,
                         double swarmMinFactor, double maxHit, double absorbPct,
                         double maxAbsorption, double cleaveRadius, int cleaveMaxTargets,
                         boolean cancelHunger, double envyReflect, double voidHitCap,
                         double wrathStackBonus, int wrathMaxStacks) {}

    public record Debuffs(int intervalTicks, Set<PotionEffectType> blocked) {}

    public record Hidden(boolean nightVision, boolean fireResistance, boolean waterBreathing,
                         boolean fullFood) {}

    public record Aura(int intervalTicks, int maxParticles, double idleChance, double minMoveDelta) {}

    public record Skills(int cooldownSec, double damage, double radius, double slothIdleSec,
                         double slothMaxMult, int slothAwakenSec) {}

    /** Nhuoc diem gan voi tung Dai Toi (can bang uu/nhuoc). */
    public record Drawbacks(int slothExhaustSec, double slothExhaustDmg, double slothExhaustTaken, double slothExhaustSpeed,
                            double envyAlone, int envyCrowd, double envySonicExtra,
                            double wrathBloodPerStack,
                            double gluttonyStarve, double gluttonyRadius, double gluttonyFloorPct,
                            double prideLowHp, double prideLowDmg, double prideLowTaken,
                            int greedXpLevels, double lustHpCostPct,
                            double voidHealMult, double voidAbsorbMult) {}

    public record Boss(int radius, int height, int wallHeight, int buildPerTick, int restorePerTick,
                       double joinRadius, int summonDelayTicks, int restoreDelaySec, int timeLimitSec,
                       double abilityCooldownSec, int minionCap, boolean keepInventory, boolean requireSuit,
                       int challengeCooldownSec, double rewardCoreChance, int rewardXp,
                       int lootRollsMin, int lootRollsMax, java.util.List<LootEntry> loot) {}

    public record LootEntry(org.bukkit.Material material, int min, int max, int weight) {}

    public record BossStats(double health, double damage, double scale, double speed, double armor) {}

    public record Test(int maxWardens, double radius, int anger) {}

    private static Boss loadBoss(FileConfiguration c) {
        return new Boss(
                Math.max(10, Math.min(30, c.getInt("boss.arena-radius", 16))),
                Math.max(10, Math.min(24, c.getInt("boss.arena-height", 14))),
                Math.max(5, Math.min(12, c.getInt("boss.wall-height", 7))),
                Math.max(50, c.getInt("boss.build-blocks-per-tick", 700)),
                Math.max(50, c.getInt("boss.restore-blocks-per-tick", 900)),
                c.getDouble("boss.join-radius", 12.0),
                Math.max(20, c.getInt("boss.summon-delay-ticks", 80)),
                Math.max(3, c.getInt("boss.restore-delay-seconds", 12)),
                Math.max(60, c.getInt("boss.time-limit-seconds", 900)),
                Math.max(2.0, c.getDouble("boss.ability-cooldown-seconds", 7.0)),
                Math.max(0, c.getInt("boss.minion-cap", 6)),
                c.getBoolean("boss.keep-inventory-in-arena", true),
                c.getBoolean("boss.require-suit", false),
                Math.max(0, c.getInt("boss.challenge-cooldown-seconds", 30)),
                c.getDouble("boss.reward-core-chance", 0.5),
                Math.max(0, c.getInt("boss.reward-xp", 1500)),
                Math.max(1, c.getInt("boss.loot-rolls-min", 3)),
                Math.max(1, c.getInt("boss.loot-rolls-max", 6)),
                loadLoot(c));
    }

    /** Moi dong: "MATERIAL min-max weight" (vd. "DIAMOND 2-6 20"). Dong sai bi bo qua. */
    private static java.util.List<LootEntry> loadLoot(FileConfiguration c) {
        java.util.List<LootEntry> out = new java.util.ArrayList<>();
        for (String line : c.getStringList("boss.loot")) {
            try {
                String[] p = line.trim().split("\\s+");
                org.bukkit.Material m = org.bukkit.Material.matchMaterial(p[0]);
                if (m == null || m.isAir()) continue;
                String[] r = p[1].split("-");
                int min = Integer.parseInt(r[0]);
                int max = r.length > 1 ? Integer.parseInt(r[1]) : min;
                int w = Integer.parseInt(p[2]);
                if (w > 0 && max >= min && min > 0) out.add(new LootEntry(m, min, max, w));
            } catch (RuntimeException ignored) {
                // dong cau hinh sai -> bo qua
            }
        }
        return java.util.List.copyOf(out);
    }

    private static Map<Sin, BossStats> loadBossStats(FileConfiguration c) {
        Map<Sin, BossStats> m = new EnumMap<>(Sin.class);
        for (Sin s : Sin.values()) {
            String p = "bosses." + s.id() + ".";
            m.put(s, new BossStats(
                    c.getDouble(p + "health", 2000), c.getDouble(p + "damage", 26),
                    c.getDouble(p + "scale", 1.6), c.getDouble(p + "speed", 1.0), c.getDouble(p + "armor", 20)));
        }
        return Map.copyOf(m);
    }

    public static Settings load(FileConfiguration c) {
        Henshin h = new Henshin(
                new HashSet<>(c.getStringList("henshin.enabled-worlds")),
                c.getInt("henshin.cooldown-seconds", 8),
                c.getBoolean("henshin.require-belt-offhand", true),
                Math.max(6, c.getInt("henshin.phase1-ticks", 36)),
                Math.max(6, c.getInt("henshin.phase2-ticks", 30)),
                Math.max(6, c.getInt("henshin.phase3-ticks", 26)),
                Math.max(0, c.getInt("henshin.sloth-hold-ticks", 16)),
                Math.max(40, c.getInt("henshin.max-particles-per-tick", 240)),
                c.getInt("henshin.duration-seconds", 0),
                c.getBoolean("henshin.allow-gliding", false),
                c.getBoolean("henshin.grant-advancement", true));

        Combat cb = new Combat(
                c.getDouble("combat.sonic-boom-multiplier", 0.05),
                c.getDouble("combat.swarm-radius", 14.0),
                c.getDouble("combat.swarm-reduction-per-enemy", 0.045),
                c.getDouble("combat.swarm-min-factor", 0.20),
                c.getDouble("combat.max-damage-per-hit", 24.0),
                c.getDouble("combat.absorb-converted-pct", 0.25),
                c.getDouble("combat.max-absorption", 80.0),
                c.getDouble("combat.cleave-radius", 4.5),
                c.getInt("combat.cleave-max-targets", 12),
                c.getBoolean("combat.cancel-hunger-loss", true),
                c.getDouble("combat.envy-reflect-pct", 0.40),
                c.getDouble("combat.void-hit-cap", 12.0),
                c.getDouble("combat.wrath-stack-bonus", 0.06),
                c.getInt("combat.wrath-max-stacks", 12));

        Set<PotionEffectType> blocked = new HashSet<>();
        for (String name : c.getStringList("debuffs.blocked")) {
            NamespacedKey key = NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT));
            PotionEffectType t = Registry.EFFECT.get(key);
            if (t != null) blocked.add(t);
        }
        Debuffs db = new Debuffs(Math.max(1, c.getInt("debuffs.cleanse-interval-ticks", 5)), Set.copyOf(blocked));

        Hidden hd = new Hidden(
                c.getBoolean("hidden-effects.night-vision", true),
                c.getBoolean("hidden-effects.fire-resistance", true),
                c.getBoolean("hidden-effects.water-breathing", true),
                c.getBoolean("hidden-effects.full-food", true));

        Aura au = new Aura(
                Math.max(1, c.getInt("aura.interval-ticks", 3)),
                Math.max(2, c.getInt("aura.max-particles-per-player", 14)),
                c.getDouble("aura.idle-chance", 0.30),
                c.getDouble("aura.min-move-delta", 0.04));

        Skills sk = new Skills(
                c.getInt("skills.cooldown-seconds", 12),
                c.getDouble("skills.damage", 18.0),
                c.getDouble("skills.radius", 9.0),
                c.getDouble("skills.sloth-idle-seconds", 4.0),
                c.getDouble("skills.sloth-max-multiplier", 3.0),
                c.getInt("skills.sloth-awaken-seconds", 7));

        Test t = new Test(
                Math.min(20, Math.max(1, c.getInt("warden-test.max-count", 20))),
                c.getDouble("warden-test.radius", 11.0),
                c.getInt("warden-test.anger", 80));

        Map<Sin, SinStats> stats = new EnumMap<>(Sin.class);
        ConfigurationSection def = c.getConfigurationSection("stats.default");
        for (Sin sin : Sin.values()) {
            stats.put(sin, SinStats.load(c.getConfigurationSection("stats." + sin.id()), def));
        }

        Drawbacks dr = new Drawbacks(
                c.getInt("drawbacks.sloth-exhaust-seconds", 5),
                c.getDouble("drawbacks.sloth-exhaust-damage-mult", 0.7),
                c.getDouble("drawbacks.sloth-exhaust-taken-mult", 1.5),
                c.getDouble("drawbacks.sloth-exhaust-speed", -0.35),
                c.getDouble("drawbacks.envy-alone-damage-mult", 0.55),
                Math.max(1, c.getInt("drawbacks.envy-crowd-count", 6)),
                c.getDouble("drawbacks.envy-sonic-boom-extra", 2.0),
                c.getDouble("drawbacks.wrath-blood-per-stack", 0.6),
                c.getDouble("drawbacks.gluttony-starve-hp-per-sec", 3.0),
                c.getDouble("drawbacks.gluttony-starve-radius", 8.0),
                c.getDouble("drawbacks.gluttony-starve-floor-pct", 0.30),
                c.getDouble("drawbacks.pride-low-hp-threshold", 0.5),
                c.getDouble("drawbacks.pride-low-hp-damage-mult", 0.7),
                c.getDouble("drawbacks.pride-low-hp-taken-mult", 1.25),
                c.getInt("drawbacks.greed-skill-xp-levels", 3),
                c.getDouble("drawbacks.lust-skill-hp-cost-pct", 0.15),
                c.getDouble("drawbacks.void-heal-mult", 0.0),
                c.getDouble("drawbacks.void-absorb-mult", 0.5));

        return new Settings(c.getBoolean("debug", false), h, cb, db, hd, au, sk, t, Map.copyOf(stats), dr,
                loadBoss(c), loadBossStats(c));
    }
}
