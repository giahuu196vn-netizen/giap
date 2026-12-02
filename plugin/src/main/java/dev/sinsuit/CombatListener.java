package dev.sinsuit;

import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Toan bo can bang chien dau: giam sat thuong (Sonic Boom, bay dan), hap thu, perk rieng,
 * chan debuff tuc thoi, cleave (don lan) de don dep 10-20 Warden.
 */
public final class CombatListener implements Listener {
    private final SinSuitPlugin plugin;

    public CombatListener(SinSuitPlugin plugin) {
        this.plugin = plugin;
    }

    // ================================================================== SAT THUONG

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        SkillService skills = plugin.skills();
        // sat thuong do chinh plugin gay ra (AoE, cleave, phan don): khong ap perk lan nua
        if (!skills.isInternal() && e instanceof EntityDamageByEntityEvent be) outgoing(be);
        if (e.getEntity() instanceof Player p) {
            SuitState st = plugin.manager().state(p);
            if (st != null) incoming(e, p, st);
        }
    }

    // ---------------------------------------------------------------- sat thuong nhan vao

    private void incoming(EntityDamageEvent e, Player p, SuitState st) {
        long now = System.currentTimeMillis();
        if (st.transforming || now < st.invulnUntil) { // bat tu luc dang bien / lao
            e.setCancelled(true);
            return;
        }
        if (!st.equipped) return;

        Settings s = plugin.settings();
        Settings.Combat cb = s.combat();
        SinStats stats = s.stats().get(st.sin);
        double raw = e.getDamage();

        double f = stats.damageTaken();
        if (e.getCause() == EntityDamageEvent.DamageCause.SONIC_BOOM) f *= cb.sonicBoomMult(); // Sonic Boom bo qua giap
        // chong bay dan: cang nhieu ke dich quanh nguoi, moi don cang bi giam
        f *= Math.max(cb.swarmMinFactor(), 1.0 - st.swarm * cb.swarmPerEnemy());

        Settings.Drawbacks dr = s.drawbacks();
        // ---- NHUOC DIEM theo tung Dai Toi ----
        switch (st.sin) {
            case SLOTH -> { if (now < st.exhaustUntil) f *= dr.slothExhaustTaken(); }
            case ENVY -> { if (e.getCause() == EntityDamageEvent.DamageCause.SONIC_BOOM) f *= dr.envySonicExtra(); } // am thanh khong phan chieu duoc
            case PRIDE -> { if (lowHp(p, dr.prideLowHp())) f *= dr.prideLowTaken(); }
            default -> { }
        }
        boolean mirrored = now < st.mirrorUntil;
        if (mirrored) f *= 0.1;
        if (st.sin == Sin.PRIDE) f *= 0.85;

        double dmg = Math.min(raw * f, cb.maxHit());
        if (st.sin == Sin.VOID) dmg = Math.min(dmg, cb.voidHitCap());
        double prevented = Math.max(0, raw - dmg);
        e.setDamage(dmg);

        // doi sat thuong bi chan thanh hap thu (trai tim vang - khong phai potion nen khong rac HUD)
        if (prevented > 0) plugin.skills().absorb(p, prevented * cb.absorbPct());

        // dan ve phia ke tan cong (neu la sinh vat)
        LivingEntity attacker = e instanceof EntityDamageByEntityEvent be ? resolveAttacker(be.getDamager()) : null;

        switch (st.sin) {
            case ENVY -> {
                double pct = mirrored ? 1.0 : cb.envyReflect();
                if (attacker != null && !(attacker instanceof Player) && pct > 0) {
                    plugin.skills().hit(p, attacker, raw * pct);
                    attacker.getWorld().spawnParticle(Particle.ENCHANTED_HIT, attacker.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.2);
                }
            }
            case WRATH -> plugin.skills().addWrath(st, now); // bi danh cung lam gian du hon
            case VOID -> st.voidCharge = Math.min(120, st.voidCharge + prevented * 0.3);
            case LUST -> {
                if (attacker != null && !(attacker instanceof Player)) {
                    attacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                    attacker.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 60, 1));
                }
            }
            case SLOTH -> {
                if (st.sleeping) { // bi danh luc dang ngu say -> thuc tinh ngay
                    plugin.skills().awaken(p, st, now - st.idleSince);
                    st.idleSince = now;
                }
            }
            default -> { }
        }

        if (s.debug()) {
            plugin.getLogger().info("[dmg] " + p.getName() + " cause=" + e.getCause() + " raw=" + String.format("%.1f", raw)
                    + " -> " + String.format("%.1f", dmg) + " swarm=" + st.swarm);
        }
    }

    // ---------------------------------------------------------------- sat thuong gay ra

    private void outgoing(EntityDamageByEntityEvent e) {
        Player p = resolvePlayer(e.getDamager());
        if (p == null) return;
        SuitState st = plugin.manager().suit(p);
        if (st == null) return;
        if (!(e.getEntity() instanceof LivingEntity victim) || victim == p) return;

        long now = System.currentTimeMillis();
        Settings s = plugin.settings();
        Settings.Combat cb = s.combat();
        SinStats stats = s.stats().get(st.sin);
        SkillService skills = plugin.skills();
        Settings.Drawbacks dr = s.drawbacks();

        double mult = switch (st.sin) {
            case SLOTH -> st.isAwakened(now) ? st.awakenMult : (now < st.exhaustUntil ? dr.slothExhaustDmg() : 1.0);
            case GREED -> 1.0;
            case WRATH -> 1.0 + st.wrathStacks * cb.wrathStackBonus();
            case ENVY -> { // can doi thu de manh: dung mot minh rat yeu, bi vay dong moi bung phat
                double crowd = Math.min(1.0, st.swarm / (double) dr.envyCrowd());
                yield dr.envyAlone() + (1.0 - dr.envyAlone()) * crowd;
            }
            case GLUTTONY -> 1.0;
            case LUST -> 1.0;
            case PRIDE -> {
                var mh = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                if (mh == null) yield 1.0;
                if (p.getHealth() >= mh.getValue() * 0.8) yield 1.30;
                yield lowHp(p, dr.prideLowHp()) ? dr.prideLowDmg() : 1.0; // kieu hanh sup do khi bi thuong nang
            }
            case VOID -> 1.0;
        };
        double dmg = e.getDamage() * mult;
        if (st.sin == Sin.VOID && st.voidCharge > 0) { // nha nang luong da hap thu vao don danh
            dmg += st.voidCharge;
            st.voidCharge = 0;
            victim.getWorld().spawnParticle(Particle.REVERSE_PORTAL, victim.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.6);
        }
        e.setDamage(dmg);

        // Wrath: cong don stack, du 10 stack thi cleave toan luc
        double cleavePct = stats.cleave();
        if (st.sin == Sin.WRATH) {
            skills.addWrath(st, now);
            if (st.wrathStacks >= 10) cleavePct = Math.max(cleavePct, 1.0);
        }

        // hut mau
        double lifesteal = stats.lifesteal();
        if (st.sin == Sin.GLUTTONY) {
            int near = 0;
            for (Entity n : p.getNearbyEntities(6, 6, 6)) if (n instanceof Enemy) near++;
            lifesteal = Math.min(0.30, lifesteal + 0.02 * near); // cang dong dich cang hut manh
        }
        if (lifesteal > 0) skills.heal(p, dmg * lifesteal);

        // cleave: don danh lan sang ke dich ke ben -> don dep bay Warden
        if (cleavePct > 0 && cb.cleaveMaxTargets() > 0) {
            int done = 0;
            double r = cb.cleaveRadius();
            for (Entity n : victim.getNearbyEntities(r, r, r)) {
                if (done >= cb.cleaveMaxTargets()) break;
                if (n instanceof LivingEntity le && n instanceof Enemy && n != p && !le.isDead()) {
                    skills.hit(p, le, dmg * cleavePct);
                    done++;
                }
            }
        }
    }

    // ================================================================== KILL (Greed)

    @EventHandler(ignoreCancelled = true)
    public void onKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        SuitState st = plugin.manager().suit(killer);
        if (st == null) return;
        switch (st.sin) {
            case GREED -> {
                e.setDroppedExp(e.getDroppedExp() * 2 + 10);
                plugin.skills().absorb(killer, 6);
                e.getEntity().getWorld().playSound(e.getEntity().getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.7f);
            }
            case GLUTTONY -> plugin.skills().heal(killer, 10);
            case WRATH -> plugin.skills().addWrath(st, System.currentTimeMillis());
            default -> { }
        }
    }

    // ================================================================== CHAN DEBUFF / HUNGER

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        SuitState st = plugin.manager().state(p);
        if (st == null) return;
        if (e.getCause() == EntityPotionEffectEvent.Cause.PLUGIN) return; // effect do chinh plugin them (an HUD)
        if (e.getAction() == EntityPotionEffectEvent.Action.REMOVED || e.getAction() == EntityPotionEffectEvent.Action.CLEARED) return;
        PotionEffect now = e.getNewEffect();
        if (now != null && plugin.settings().debuffs().blocked().contains(now.getType())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (!plugin.settings().combat().cancelHunger()) return;
        if (e.getEntity() instanceof Player p && plugin.manager().suit(p) != null && e.getFoodLevel() < p.getFoodLevel()) {
            e.setCancelled(true);
        }
    }

    // ================================================================== helpers

    private static boolean lowHp(Player p, double pct) {
        var mh = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        return mh != null && p.getHealth() < mh.getValue() * pct;
    }

    private static Player resolvePlayer(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    private static LivingEntity resolveAttacker(Entity damager) {
        if (damager instanceof LivingEntity le) return le;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof LivingEntity le) return le;
        return null;
    }
}
