package dev.sinsuit;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

public class BossFight extends BukkitRunnable {
    private final SinSuitPlugin plugin;
    private final LivingEntity boss;
    private final Player target;
    private int phase = 1;
    private int step = 0;

    public BossFight(SinSuitPlugin plugin, LivingEntity boss, Player target) {
        this.plugin = plugin;
        this.boss = boss;
        this.target = target;
        if (boss.getAttribute(Attribute.GENERIC_MAX_HEALTH) != null) {
            boss.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(600.0);
            boss.setHealth(600.0);
        }
    }

    @Override
    public void run() {
        if (boss == null || boss.isDead() || !boss.isValid() || !target.isOnline() || target.isDead()) {
            cancel();
            return;
        }

        double hpRatio = boss.getHealth() / boss.getAttribute(Attribute.GENERIC_MAX_HEALTH).getValue();
        if (hpRatio <= 0.4 && phase < 3) {
            phase = 3;
            boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.5f, 0.8f);
        } else if (hpRatio <= 0.75 && phase < 2) {
            phase = 2;
            boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1.5f, 1.0f);
        }

        step++;
        Location bLoc = boss.getLocation();
        Location tLoc = target.getLocation();

        // Skill 1: Lao thẳng chém diện rộng
        if (step % 4 == 0) {
            Vector dash = tLoc.toVector().subtract(bLoc.toVector()).normalize().multiply(1.35);
            boss.setVelocity(dash.setY(0.35));
            bLoc.getWorld().spawnParticle(Particle.SWEEP_ATTACK, bLoc.clone().add(0, 1, 0), 12, 1.5, 0.8, 1.5, 0.1);
            if (bLoc.distance(tLoc) <= 3.5) {
                target.damage(10.0 + (phase * 4.0), boss);
            }
        }

        // Skill 2 (Phase 2+): Xung kích vòng lửa/bóng tối quanh Boss
        if (phase >= 2 && step % 6 == 0) {
            bLoc.getWorld().playSound(bLoc, Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.9f);
            bLoc.getWorld().spawnParticle(Particle.FLAME, bLoc.clone().add(0, 1, 0), 40, 3.0, 0.5, 3.0, 0.08);
            if (bLoc.distance(tLoc) <= 5.0) {
                target.damage(12.0 + (phase * 3.0), boss);
                target.setVelocity(tLoc.toVector().subtract(bLoc.toVector()).normalize().multiply(1.2).setY(0.45));
            }
        }

        // Skill 3 (Phase 3): Giáng sét & đòn dồn liên hoàn
        if (phase == 3 && step % 5 == 0) {
            tLoc.getWorld().strikeLightningEffect(tLoc);
            target.damage(14.0, boss);
        }
    }
}
