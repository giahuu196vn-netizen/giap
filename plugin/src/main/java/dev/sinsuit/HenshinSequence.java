package dev.sinsuit;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

public class HenshinSequence extends BukkitRunnable {
    private static final int TOTAL_TICKS = 340; // ~17s (dài hơn nhịp ~15s trong video)

    private final SinSuitPlugin plugin;
    private final Player player;
    private final Sin sin;
    private final Runnable onComplete;
    private final List<BlockDisplay> activeDisplays = new ArrayList<>();
    private int tick = 0;

    public HenshinSequence(SinSuitPlugin plugin, Player player, Sin sin, Runnable onComplete) {
        this.plugin = plugin;
        this.player = player;
        this.sin = sin;
        this.onComplete = onComplete;
    }

    public void start() {
        spawnStarCoreDisplay();
        runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cancel() {
        clearDisplays();
        super.cancel();
    }

    private void clearDisplays() {
        for (BlockDisplay display : activeDisplays) {
            if (display != null && display.isValid()) {
                display.remove();
            }
        }
        activeDisplays.clear();
    }

    private void spawnStarCoreDisplay() {
        Location center = player.getLocation().add(0, 1.1, 0);
        World world = center.getWorld();
        if (world == null) return;

        BlockDisplay core = world.spawn(center, BlockDisplay.class, bd -> {
            bd.setBillboard(Display.Billboard.CENTER);
            bd.setTeleportDuration(1);
            bd.setInterpolationDuration(2);
            bd.setBlock(org.bukkit.Material.GLOWSTONE.createBlockData());
            bd.setTransformation(new Transformation(
                    new Vector3f(-0.15f, -0.15f, -0.15f),
                    new AxisAngle4f(),
                    new Vector3f(0.3f, 0.3f, 0.3f),
                    new AxisAngle4f()
            ));
        });
        activeDisplays.add(core);
    }

    @Override
    public void run() {
        if (!player.isOnline() || player.isDead() || tick >= TOTAL_TICKS) {
            clearDisplays();
            super.cancel();
            if (player.isOnline() && !player.isDead() && onComplete != null) {
                onComplete.run();
            }
            return;
        }

        World world = player.getWorld();
        Location origin = player.getLocation().add(0, 1.0, 0);
        Particle.DustOptions primaryDust = new Particle.DustOptions(sin.getPrimaryColor(), 2.2f);
        Particle.DustOptions secondaryDust = new Particle.DustOptions(sin.getSecondaryColor(), 1.8f);
        Particle.DustOptions darkCoreDust = new Particle.DustOptions(Color.fromRGB(15, 10, 20), 2.5f);

        // 00:00 - 00:01.5 (tick 0..30): Sét / tia năng lượng giáng xuống mặt đất quanh người chơi
        if (tick < 30) {
            if (tick % 6 == 0) {
                world.playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.4f, 1.1f);
                for (int i = 0; i < 4; i++) {
                    double angle = (Math.PI * 0.5 * i) + (tick * 0.15);
                    Location strikeLoc = player.getLocation().add(Math.cos(angle) * 3.2, 0, Math.sin(angle) * 3.2);
                    world.strikeLightningEffect(strikeLoc);
                }
            }
            spawnRing(world, player.getLocation().add(0, 0.2, 0), 2.5, 24, primaryDust);
        }

        // 00:02 - 00:04 (tick 30..80): Cầu xoáy bóng tối + năng lượng & tâm sao 4 cánh bùng sáng
        if (tick >= 30 && tick < 80) {
            double radius = 2.4;
            for (int i = 0; i < 36; i++) {
                double theta = (2 * Math.PI * i / 36.0) + (tick * 0.22);
                double phi = Math.sin(tick * 0.1 + i) * 0.9;
                Vector offset = new Vector(
                        Math.cos(theta) * Math.cos(phi) * radius,
                        Math.sin(phi) * radius,
                        Math.sin(theta) * Math.cos(phi) * radius
                );
                world.spawnParticle(Particle.DUST, origin.clone().add(offset), 1, 0, 0, 0, 0,
                        (i % 2 == 0) ? darkCoreDust : primaryDust);
            }
            spawnStarCrossParticles(world, origin, 1.8 + ((tick - 30) * 0.03), primaryDust, secondaryDust);
            if (tick % 10 == 0) {
                world.playSound(origin, Sound.BLOCK_BEACON_AMBIENT, 1.5f, 1.4f);
            }
        }

        // 00:04 - 00:06 (tick 80..120): Các vệt chém ánh sáng lao ngang/chéo qua tâm
        if (tick >= 80 && tick < 120) {
            if (tick % 4 == 0) {
                world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.8f, 0.7f + ((tick % 12) * 0.05f));
                double baseAngle = tick * 0.65;
                for (int s = 0; s < 3; s++) {
                    double ang = baseAngle + (s * 2.1);
                    Vector dir = new Vector(Math.cos(ang), Math.sin(ang * 0.7) * 0.5, Math.sin(ang)).normalize();
                    for (double d = -5.5; d <= 5.5; d += 0.35) {
                        Location pLoc = origin.clone().add(dir.clone().multiply(d));
                        world.spawnParticle(Particle.DUST, pLoc, 1, 0, 0, 0, 0,
                                (s == 0) ? secondaryDust : primaryDust);
                    }
                }
            }
            spawnStarCrossParticles(world, origin, 3.2, primaryDust, secondaryDust);
        }

        // 00:06 - 00:13 (tick 120..260): Cột năng lượng khổng lồ, vòng hào quang & bùng nổ sóng xung kích
        if (tick >= 120 && tick < 260) {
            double pillarRadius = 2.0 + Math.sin(tick * 0.12) * 0.4;
            for (int y = 0; y <= 14; y += 1) {
                for (int a = 0; a < 8; a++) {
                    double ang = (Math.PI * 0.25 * a) + (tick * 0.18);
                    Location pLoc = player.getLocation().add(
                            Math.cos(ang) * pillarRadius,
                            y * 0.65,
                            Math.sin(ang) * pillarRadius
                    );
                    world.spawnParticle(Particle.DUST, pLoc, 1, 0, 0, 0, 0, primaryDust);
                }
            }

            if (tick == 180) {
                world.playSound(origin, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 0.8f);
                world.spawnParticle(Particle.EXPLOSION_EMITTER, origin, 2, 1.5, 1.0, 1.5, 0.1);
                spawnRing(world, origin, 4.5, 48, secondaryDust);
            }
        }

        // 00:13 - 00:17 (tick 260..340): Hạt năng lượng bay tỏa lên & ổn định hào quang Đại Tội
        if (tick >= 260) {
            world.spawnParticle(sin.getAccentParticle(), origin, 8, 1.4, 1.2, 1.4, 0.08);
            world.spawnParticle(Particle.DUST, origin, 10, 1.1, 1.0, 1.1, 0.04, primaryDust);
            if (tick == 260) {
                world.playSound(origin, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 1.0f);
            }
        }

        // Cập nhật BlockDisplay tâm sao theo tick
        for (BlockDisplay display : activeDisplays) {
            if (display != null && display.isValid()) {
                display.teleport(player.getLocation().add(0, 1.1, 0));
                float scale = (tick < 200)
                        ? 0.25f + (tick * 0.012f)
                        : Math.max(0.05f, 2.65f - ((tick - 200) * 0.02f));
                display.setTransformation(new Transformation(
                        new Vector3f(-scale * 0.5f, -scale * 0.5f, -scale * 0.5f),
                        new AxisAngle4f(tick * 0.15f, 0f, 0f, 1f),
                        new Vector3f(scale, scale, scale),
                        new AxisAngle4f()
                ));
            }
        }

        tick++;
    }

    private void spawnRing(World world, Location center, double radius, int points, Particle.DustOptions dust) {
        for (int i = 0; i < points; i++) {
            double angle = (2 * Math.PI * i) / points;
            Location loc = center.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            world.spawnParticle(Particle.DUST, loc, 1, 0, 0, 0, 0, dust);
        }
    }

    private void spawnStarCrossParticles(World world, Location center, double armLength,
                                         Particle.DustOptions primary, Particle.DustOptions secondary) {
        for (double d = -armLength; d <= armLength; d += 0.25) {
            double taper = 1.0 - Math.min(0.85, Math.abs(d) / (armLength + 0.1));
            if (taper > 0.35) {
                world.spawnParticle(Particle.DUST, center.clone().add(d, 0, 0), 1, 0, 0, 0, 0, secondary);
                world.spawnParticle(Particle.DUST, center.clone().add(0, d, 0), 1, 0, 0, 0, 0, secondary);
            }
            world.spawnParticle(Particle.DUST, center.clone().add(d, 0, 0), 1, 0, 0, 0, 0, primary);
            world.spawnParticle(Particle.DUST, center.clone().add(0, d, 0), 1, 0, 0, 0, 0, primary);
        }
    }
}
