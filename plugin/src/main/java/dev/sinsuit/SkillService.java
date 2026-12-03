package dev.sinsuit;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

public class SkillService {
    private final HenshinManager henshinManager;

    public SkillService(HenshinManager henshinManager) {
        this.henshinManager = henshinManager;
    }

    public void activateSinSkill(Player player) {
        SuitState state = henshinManager.getState(player);
        if (!state.isHenshinActive() || state.getActiveSin() == null) return;

        long now = System.currentTimeMillis();
        if (now - state.getLastSkillTime() < 2500L) {
            player.sendMessage("§cKỹ năng đang hồi chiêu!");
            return;
        }
        state.setLastSkillTime(now);

        Sin sin = state.getActiveSin();
        Location loc = player.getLocation();
        loc.getWorld().playSound(loc, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.3f, 1.2f);
        loc.getWorld().spawnParticle(sin.getAccentParticle(), loc.add(0, 1, 0), 45, 2.2, 1.2, 2.2, 0.12);

        switch (sin) {
            case PRIDE -> { // Bùng nổ ánh sáng: đẩy lùi & gây sát thương lớn quanh bản thân
                damageNearby(player, 6.0, 14.0 * state.getBonusDamageMultiplier(), true);
            }
            case WRATH -> { // Cuồng nộ: tăng stack nộ, chém diện rộng + tăng tốc đánh
                state.setWrathStacks(Math.min(10, state.getWrathStacks() + 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 120, 2, false, false));
                damageNearby(player, 5.0, (12.0 + state.getWrathStacks() * 2.0) * state.getBonusDamageMultiplier(), false);
            }
            case GREED -> { // Tham lam: kéo mục tiêu lại gần & hút máu
                pullAndDamageNearby(player, 8.0, 10.0 * state.getBonusDamageMultiplier());
                player.setHealth(Math.min(player.getAttribute(org.bukkit.attribute.Attribute.GENERIC_MAX_HEALTH).getValue(), player.getHealth() + 6.0));
            }
            case ENVY -> { // Đố kỵ: lướt tới trước 6 block & gây sát thương xuyên giáp
                Vector dir = player.getLocation().getDirection().normalize().multiply(6.0);
                player.setVelocity(dir.setY(Math.max(0.25, dir.getY())));
                damageNearby(player, 4.5, 13.0 * state.getBonusDamageMultiplier(), false);
            }
            case LUST -> { // Dục vọng: tạo vùng làm chậm/suy yếu & lướt cơ động
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 120, 2, false, false));
                for (Entity e : player.getNearbyEntities(5.5, 3.0, 5.5)) {
                    if (e instanceof LivingEntity living && !e.equals(player)) {
                        living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 2));
                        living.damage(10.5 * state.getBonusDamageMultiplier(), player);
                    }
                }
            }
            case GLUTTONY -> { // Tham ăn: hấp thụ & hồi phục mạnh
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 160, 2, false, false));
                damageNearby(player, 5.5, 11.5 * state.getBonusDamageMultiplier(), false);
            }
            case SLOTH -> { // Lười biếng: chấn động nặng làm choáng/chậm & dồn sát thương
                for (Entity e : player.getNearbyEntities(6.5, 3.5, 6.5)) {
                    if (e instanceof LivingEntity living && !e.equals(player)) {
                        living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 3));
                        living.damage(15.0 * state.getBonusDamageMultiplier(), player);
                    }
                }
            }
        }
    }

    private void damageNearby(Player player, double radius, double damage, boolean knockback) {
        for (Entity e : player.getNearbyEntities(radius, radius, radius)) {
            if (e instanceof LivingEntity living && !e.equals(player)) {
                living.damage(damage, player);
                if (knockback) {
                    Vector kb = living.getLocation().toVector().subtract(player.getLocation().toVector()).normalize().multiply(1.4);
                    kb.setY(0.5);
                    living.setVelocity(kb);
                }
            }
        }
    }

    private void pullAndDamageNearby(Player player, double radius, double damage) {
        for (Entity e : player.getNearbyEntities(radius, radius, radius)) {
            if (e instanceof LivingEntity living && !e.equals(player)) {
                Vector pull = player.getLocation().toVector().subtract(living.getLocation().toVector()).normalize().multiply(1.1);
                pull.setY(0.35);
                living.setVelocity(pull);
                living.damage(damage, player);
            }
        }
    }
}
