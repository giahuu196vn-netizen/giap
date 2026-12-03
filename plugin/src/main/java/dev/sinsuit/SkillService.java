package dev.sinsuit;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Co che rieng tung bo giap: passive (tick) + ky nang chu dong (Shift + F). */
public final class SkillService {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int MAX_TARGETS = 40;

    private final SinSuitPlugin plugin;
    /** true trong luc plugin tu gay sat thuong -> CombatListener bo qua (tranh de quy/nhan doi perk). */
    private boolean internal = false;

    public SkillService(SinSuitPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isInternal() { return internal; }

    // ================================================================== tien ich

    public List<LivingEntity> enemies(Player p, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : p.getNearbyEntities(radius, radius, radius)) {
            if (e instanceof LivingEntity le && e instanceof Enemy && !le.isDead()) {
                out.add(le);
                if (out.size() >= MAX_TARGETS) break;
            }
        }
        return out;
    }

    public void hit(Player src, LivingEntity target, double dmg) {
        boolean prev = internal;
        internal = true;
        try {
            target.damage(dmg, src);
        } finally {
            internal = prev;
        }
    }

    public void heal(Player p, double amount) {
        SuitState hs = plugin.manager().suit(p);
        if (hs != null && hs.sin == Sin.VOID) amount *= plugin.settings().drawbacks().voidHealMult(); // Hu Vo: khong the hoi mau
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh == null || amount <= 0) return;
        p.setHealth(Math.min(mh.getValue(), p.getHealth() + amount));
    }

    public void absorb(Player p, double amount) {
        double max = plugin.settings().combat().maxAbsorption();
        SuitState hs = plugin.manager().suit(p);
        if (hs != null && hs.sin == Sin.VOID) amount *= plugin.settings().drawbacks().voidAbsorbMult();
        p.setAbsorptionAmount(Math.min(max, p.getAbsorptionAmount() + amount));
    }

    private void knock(Player p, LivingEntity t, double power, double up) {
        Vector v = t.getLocation().toVector().subtract(p.getLocation().toVector());
        v.setY(0);
        if (v.lengthSquared() < 1e-4) v = Fx.randomUnit().setY(0);
        v.normalize().multiply(power).setY(up);
        t.setVelocity(v);
    }

    private void pull(Player p, LivingEntity t, double power) {
        Vector v = p.getLocation().toVector().subtract(t.getLocation().toVector());
        double d = v.length();
        if (d < 1.2) return;
        v.normalize().multiply(Math.min(power, d * 0.35)).setY(0.25);
        t.setVelocity(v);
    }

    /** Vong song lan rong theo thoi gian (task tu huy). */
    private void expandingRing(Location center, Color2 c, double maxR, int ticks, float size) {
        World w = center.getWorld();
        new BukkitRunnable() {
            int k = 0;
            @Override public void run() {
                if (k >= ticks) { cancel(); return; }
                double r = maxR * Fx.easeOut((k + 1.0) / ticks);
                Fx.Budget b = new Fx.Budget(90);
                Fx.ring(w, center, r, Math.min(72, (int) (r * 6) + 10), 0, c.a(), size, b);
                Fx.ring(w, center.clone().add(0, 0.8, 0), r * 0.8, Math.min(60, (int) (r * 5) + 8), 0.3, c.b(), size * 0.8f, b);
                k++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private record Color2(org.bukkit.Color a, org.bukkit.Color b) {
        static Color2 of(Sin s) { return new Color2(s.color1(), s.color2()); }
    }

    // ================================================================== passive moi tick duy tri

    public void tickPassive(Player p, SuitState st, long now) {
        switch (st.sin) {
            case SLOTH -> tickSloth(p, st, now);
            case WRATH -> {
                if (st.wrathStacks > 0 && now - st.wrathLastHit > 4000) st.wrathStacks = 0;
                // NHUOC DIEM: tra gia bang mau - cang nhieu stack cang mat mau (khong the tu giet minh)
                if (st.wrathStacks > 0) {
                    double dt = plugin.settings().debuffs().intervalTicks() / 20.0;
                    double bleed = st.wrathStacks * plugin.settings().drawbacks().wrathBloodPerStack() * dt;
                    p.setHealth(Math.max(1.0, p.getHealth() - bleed));
                }
            }
            case GLUTTONY -> {
                // NHUOC DIEM: doi khat - khong co moi trong ban kinh thi suy kiet dan (toi san 30% mau)
                Settings.Drawbacks dr = plugin.settings().drawbacks();
                AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
                if (mh != null && enemies(p, dr.gluttonyRadius()).isEmpty()) {
                    double dt = plugin.settings().debuffs().intervalTicks() / 20.0;
                    double floor = mh.getValue() * dr.gluttonyFloorPct();
                    if (p.getHealth() > floor) p.setHealth(Math.max(floor, p.getHealth() - dr.gluttonyStarve() * dt));
                }
            }
            default -> { }
        }
        if (st.mirrorUntil != 0 && now >= st.mirrorUntil) st.mirrorUntil = 0;
    }

    private void tickSloth(Player p, SuitState st, long now) {
        Settings.Skills sk = plugin.settings().skills();
        Location loc = p.getLocation();
        boolean moved = st.lastPos == null || st.lastPos.getWorld() != loc.getWorld()
                || loc.distanceSquared(st.lastPos) > 0.04;
        st.lastPos = loc;
        long idleMs = now - st.idleSince;

        if (moved) {
            if (st.sleeping) awaken(p, st, idleMs);
            st.idleSince = now;
            st.sleeping = false;
        } else if (idleMs >= (long) (sk.slothIdleSec() * 1000)) {
            if (!st.sleeping) {
                st.sleeping = true;
                p.sendActionBar(MM.deserialize("<color:" + st.sin.hex1() + ">Ngủ say... tích lực...</color>"));
            }
            // "Zzz": tro bay nhe quanh nguoi
            p.getWorld().spawnParticle(Particle.ASH, loc.clone().add(0, 1.6, 0), 3, 0.5, 0.4, 0.5, 0);
        }
        if (st.awakenUntil != 0 && now >= st.awakenUntil) {
            st.awakenUntil = 0;
            st.awakenMult = 1.0;
            // NHUOC DIEM: het thuc tinh -> kiet suc (cham, yeu, de bi thuong)
            Settings.Drawbacks dr = plugin.settings().drawbacks();
            st.exhaustUntil = now + dr.slothExhaustSec() * 1000L;
            plugin.manager().setTempModifier(p, Attribute.MOVEMENT_SPEED, "awaken_speed", dr.slothExhaustSpeed(), AttributeModifier.Operation.ADD_SCALAR);
            p.getWorld().playSound(loc, Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, 0.4f);
            p.sendActionBar(MM.deserialize("<gray>Kiệt sức... (" + dr.slothExhaustSec() + "s)"));
        }
        if (st.exhaustUntil != 0 && now >= st.exhaustUntil) {
            st.exhaustUntil = 0;
            plugin.manager().removeTempModifier(p, Attribute.MOVEMENT_SPEED, "awaken_speed");
        }
    }

    /** Sloth: bung no thuc tinh - dame x(1..max) theo thoi gian da ngu say. */
    public void awaken(Player p, SuitState st, long idleMs) {
        Settings.Skills sk = plugin.settings().skills();
        long now = System.currentTimeMillis();
        double ratio = Math.min(1.0, idleMs / 10_000.0);
        st.awakenMult = 1.0 + (sk.slothMaxMult() - 1.0) * ratio;
        st.awakenUntil = now + sk.slothAwakenSec() * 1000L;
        st.sleeping = false;
        st.exhaustUntil = 0;
        plugin.manager().setTempModifier(p, Attribute.MOVEMENT_SPEED, "awaken_speed", 0.6, AttributeModifier.Operation.ADD_SCALAR);

        Location loc = p.getLocation();
        World w = loc.getWorld();
        w.strikeLightningEffect(loc);
        w.playSound(loc, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.6f, 0.7f);
        w.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 1.6f, 0.6f);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, loc.clone().add(0, 1, 0), 1);
        w.spawnParticle(Particle.ELECTRIC_SPARK, loc.clone().add(0, 1, 0), 40, 1.5, 1.2, 1.5, 0.4);
        expandingRing(loc.clone().add(0, 0.2, 0), Color2.of(st.sin), 14, 9, 1.8f);
        double dmg = sk.damage() * st.awakenMult * 0.6;
        for (LivingEntity t : enemies(p, sk.radius())) {
            hit(p, t, dmg);
            knock(p, t, 1.8, 0.5);
        }
        p.sendActionBar(MM.deserialize("<gradient:" + st.sin.hex1() + ":" + st.sin.hex2() + "><bold>THỨC TỈNH x"
                + String.format("%.1f", st.awakenMult) + "</bold></gradient>"));
    }

    // ================================================================== ky nang chu dong (Shift + F)

    public void cast(Player p, SuitState st) {
        long now = System.currentTimeMillis();
        Settings.Skills sk = plugin.settings().skills();

        if (st.sin == Sin.SLOTH) { // Sloth: chi khi da "ngu say" du lau
            if (st.sleeping) {
                awaken(p, st, now - st.idleSince);
                st.idleSince = now;
            } else {
                p.sendActionBar(MM.deserialize("<gray>Đứng yên " + (int) sk.slothIdleSec() + "s để tích lực rồi mới thức tỉnh được."));
            }
            return;
        }
        if (now < st.skillReadyAt) {
            p.sendActionBar(MM.deserialize("<red>Tuyệt kỹ hồi: <white>" + ((st.skillReadyAt - now) / 1000 + 1) + "s"));
            return;
        }
        if (!payCost(p, st)) return;
        st.skillReadyAt = now + sk.cooldownSec() * 1000L;
        p.sendActionBar(MM.deserialize("<gradient:" + st.sin.hex1() + ":" + st.sin.hex2() + "><bold>" + st.sin.perkName() + "</bold></gradient>"));

        switch (st.sin) {
            case GREED -> plunder(p, st, sk);
            case WRATH -> wrathBurst(p, st, sk);
            case ENVY -> mirror(p, st, now);
            case GLUTTONY -> devour(p, st, sk);
            case LUST -> allure(p, st, sk);
            case PRIDE -> sovereign(p, st, sk, now);
            case VOID -> blink(p, st, sk, now);
            case SLOTH -> { /* da xu ly o tren */ }
        }
    }

    /** Cai gia cua tuyet ky: Tham Lam ton level, Duc Vong hien te mau. */
    private boolean payCost(Player p, SuitState st) {
        Settings.Drawbacks dr = plugin.settings().drawbacks();
        switch (st.sin) {
            case GREED -> {
                if (p.getLevel() < dr.greedXpLevels()) {
                    p.sendActionBar(MM.deserialize("<red>Tham lam cần <white>" + dr.greedXpLevels() + " cấp XP</white> để cướp đoạt."));
                    return false;
                }
                p.giveExpLevels(-dr.greedXpLevels());
            }
            case LUST -> {
                double cost = p.getAttribute(Attribute.MAX_HEALTH).getValue() * dr.lustHpCostPct();
                if (p.getHealth() <= cost + 1) {
                    p.sendActionBar(MM.deserialize("<red>Không đủ máu để hiến tế."));
                    return false;
                }
                p.setHealth(p.getHealth() - cost);
            }
            default -> { }
        }
        return true;
    }

    private void plunder(Player p, SuitState st, Settings.Skills sk) {
        Location loc = p.getLocation();
        World w = loc.getWorld();
        w.playSound(loc, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 2f, 0.6f);
        w.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 2f, 0.5f);
        w.spawnParticle(Particle.ITEM, loc.clone().add(0, 1.5, 0), 40, 2.5, 1.0, 2.5, 0.1, new ItemStack(Material.GOLD_NUGGET));
        expandingRing(loc.clone().add(0, 0.2, 0), Color2.of(st.sin), sk.radius(), 8, 1.6f);
        int n = 0;
        for (LivingEntity t : enemies(p, sk.radius())) {
            hit(p, t, sk.damage());
            n++;
            p.giveExp(4);
        }
        heal(p, n * 4.0);
        absorb(p, n * 2.0);
    }

    private void wrathBurst(Player p, SuitState st, Settings.Skills sk) {
        Location loc = p.getLocation();
        World w = loc.getWorld();
        double dmg = sk.damage() + st.wrathStacks * 6.0;
        st.wrathStacks = 0;
        w.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.5f);
        w.playSound(loc, Sound.ENTITY_BLAZE_SHOOT, 2f, 0.5f);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, loc.clone().add(0, 1, 0), 2, 1, 0.5, 1, 0);
        w.spawnParticle(Particle.FLAME, loc.clone().add(0, 1, 0), 80, 2.5, 0.8, 2.5, 0.2);
        expandingRing(loc.clone().add(0, 0.2, 0), Color2.of(st.sin), sk.radius() + 2, 8, 1.8f);
        for (LivingEntity t : enemies(p, sk.radius() + 2)) {
            hit(p, t, dmg);
            t.setFireTicks(100);
            knock(p, t, 2.0, 0.6);
        }
    }

    private void mirror(Player p, SuitState st, long now) {
        st.mirrorUntil = now + 4000;
        Location loc = p.getLocation();
        loc.getWorld().playSound(loc, Sound.BLOCK_GLASS_BREAK, 1.5f, 0.6f);
        loc.getWorld().playSound(loc, Sound.BLOCK_BEACON_POWER_SELECT, 1.5f, 1.4f);
        expandingRing(loc.clone().add(0, 0.2, 0), Color2.of(st.sin), 5, 6, 1.4f);
        p.sendActionBar(MM.deserialize("<color:" + st.sin.hex2() + ">Phản chiếu: 100% sát thương dội ngược trong 4s</color>"));
    }

    private void devour(Player p, SuitState st, Settings.Skills sk) {
        Location loc = p.getLocation();
        World w = loc.getWorld();
        w.playSound(loc, Sound.ENTITY_GENERIC_EAT, 2f, 0.5f);
        w.playSound(loc, Sound.ENTITY_WARDEN_ROAR, 1.2f, 1.4f);
        w.spawnParticle(Particle.DRIPPING_HONEY, loc.clone().add(0, 2.2, 0), 30, 2, 0.3, 2, 0);
        expandingRing(loc.clone().add(0, 0.2, 0), Color2.of(st.sin), 3, 6, 1.6f);
        int n = 0;
        for (LivingEntity t : enemies(p, sk.radius() + 3)) {
            pull(p, t, 2.2);
            hit(p, t, sk.damage() * 0.8);
            n++;
        }
        heal(p, Math.min(60, n * 6.0));
    }

    private void allure(Player p, SuitState st, Settings.Skills sk) {
        Location loc = p.getLocation();
        World w = loc.getWorld();
        w.playSound(loc, Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM, 2f, 0.6f);
        w.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 2f, 0.7f);
        w.spawnParticle(Particle.HEART, loc.clone().add(0, 1.6, 0), 30, 2.5, 1.0, 2.5, 0);
        w.spawnParticle(Particle.CHERRY_LEAVES, loc.clone().add(0, 3, 0), 60, 3, 0.6, 3, 0);
        expandingRing(loc.clone().add(0, 0.2, 0), Color2.of(st.sin), sk.radius(), 8, 1.5f);
        int n = 0;
        for (LivingEntity t : enemies(p, sk.radius() + 3)) {
            pull(p, t, 1.8);
            t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 3));
            t.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 120, 2));
            hit(p, t, sk.damage() * 0.5);
            n++;
        }
        heal(p, Math.min(40, n * 3.0));
    }

    private void sovereign(Player p, SuitState st, Settings.Skills sk, long now) {
        Location loc = p.getLocation();
        World w = loc.getWorld();
        Vector dir = loc.getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
        p.setVelocity(dir.normalize().multiply(2.6).setY(0.25));
        st.invulnUntil = now + 1200;
        w.playSound(loc, Sound.ITEM_TRIDENT_RIPTIDE_3, 2f, 0.7f);
        w.playSound(loc, Sound.ENTITY_ENDER_DRAGON_FLAP, 2f, 0.6f);
        Fx.Budget b = new Fx.Budget(80);
        Fx.line(w, loc.clone().add(0, 1, 0), dir.clone().multiply(-1), 6, 0.5, st.sin.color1(), st.sin.color2(), 1.6f, Particle.END_ROD, b);
        new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline() || plugin.manager().suit(p) == null) return;
                Location l = p.getLocation();
                World ww = l.getWorld();
                ww.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.8f);
                ww.spawnParticle(Particle.END_ROD, l.clone().add(0, 1, 0), 60, 0.5, 0.5, 0.5, 0.8);
                expandingRing(l.clone().add(0, 0.2, 0), Color2.of(st.sin), 8, 7, 1.8f);
                for (LivingEntity t : enemies(p, 7)) {
                    hit(p, t, sk.damage());
                    knock(p, t, 1.8, 0.5);
                    t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 2));
                }
            }
        }.runTaskLater(plugin, 8L);
    }

    private void blink(Player p, SuitState st, Settings.Skills sk, long now) {
        Location from = p.getLocation();
        World w = from.getWorld();
        Vector dir = from.getDirection().normalize();
        Location eye = p.getEyeLocation();
        RayTraceResult r = w.rayTraceBlocks(eye, dir, 14, FluidCollisionMode.NEVER, true);
        double dist = r == null ? 14 : Math.max(0, r.getHitPosition().distance(eye.toVector()) - 1.0);
        Location dest = from.clone().add(dir.clone().multiply(dist));
        for (int i = 0; i < 8 && !(dest.getBlock().isPassable() && dest.clone().add(0, 1, 0).getBlock().isPassable()); i++) {
            dest.subtract(dir.clone().multiply(0.5));
        }
        // sat thuong doc duong lao
        BoundingBox box = BoundingBox.of(from.toVector(), dest.toVector()).expand(1.6);
        Set<LivingEntity> seen = new HashSet<>();
        for (Entity e : w.getNearbyEntities(box)) {
            if (e instanceof LivingEntity le && e instanceof Enemy && !le.isDead() && seen.size() < MAX_TARGETS) seen.add(le);
        }
        Fx.Budget b = new Fx.Budget(160);
        Fx.line(w, from.clone().add(0, 1, 0), dir, Math.max(0.5, from.distance(dest)), 0.5, st.sin.color1(), st.sin.color2(), 1.7f, Particle.SCULK_SOUL, b);
        w.spawnParticle(Particle.REVERSE_PORTAL, from.clone().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.5);
        w.playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 1.5f, 0.5f);
        p.teleport(dest);
        p.setFallDistance(0f);
        st.invulnUntil = now + 1000;
        w.spawnParticle(Particle.REVERSE_PORTAL, dest.clone().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.5);
        w.playSound(dest, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.2f, 1.6f);
        for (LivingEntity t : seen) {
            hit(p, t, sk.damage() * 1.2 + st.voidCharge);
            knock(p, t, 1.2, 0.4);
        }
        st.voidCharge = 0;
    }

    // ================================================================== tien ich cho CombatListener

    /** Wrath: cong don stack (gioi han toc do 6 lan/giay). */
    public void addWrath(SuitState st, long now) {
        if (now - st.wrathLastGain < 160) return;
        st.wrathLastGain = now;
        st.wrathLastHit = now;
        int max = plugin.settings().combat().wrathMaxStacks();
        if (st.wrathStacks < max) st.wrathStacks++;
    }
}
