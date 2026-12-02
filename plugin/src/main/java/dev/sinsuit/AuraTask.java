package dev.sinsuit;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Aura khi di chuyen. DUY NHAT 1 task toan cuc (khong co task/nguoi choi) nen khong the ro ri:
 * nguoi choi thoat/chet/giai bien -> bi go khoi map states -> task tu dong bo qua.
 * Gioi han: tan suat (interval-ticks), so particle/nguoi, chi phat day du khi dang di chuyen.
 */
public final class AuraTask {
    private final SinSuitPlugin plugin;
    private BukkitTask task;

    public AuraTask(SinSuitPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        int iv = plugin.settings().aura().intervalTicks();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::run, iv, iv);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    private void run() {
        Settings.Aura cfg = plugin.settings().aura();
        double minSq = cfg.minMoveDelta() * cfg.minMoveDelta();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        long nowMs = System.currentTimeMillis();

        for (Map.Entry<UUID, SuitState> e : plugin.manager().allStates()) {
            SuitState st = e.getValue();
            if (!st.equipped) continue;
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !p.isOnline() || p.isDead() || p.isInvisible()) continue;

            Location loc = p.getLocation();
            boolean moving = st.auraLast != null && st.auraLast.getWorld() == loc.getWorld()
                    && st.auraLast.distanceSquared(loc) > minSq;
            Vector vel = moving ? loc.toVector().subtract(st.auraLast.toVector()) : new Vector();
            st.auraLast = loc;
            st.auraTick++;

            int budget = cfg.maxParticles();
            if (!moving) {
                if (rnd.nextDouble() > cfg.idleChance()) continue;
                budget = Math.max(2, budget / 4);
            } else if (p.isSprinting() || p.isGliding()) {
                budget = (int) (budget * 1.4);
            }
            emit(p, st, loc, vel, new Fx.Budget(budget), nowMs);
        }
    }

    private void emit(Player p, SuitState st, Location loc, Vector vel, Fx.Budget b, long nowMs) {
        World w = loc.getWorld();
        Sin sin = st.sin;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Location body = loc.clone().add(0, 1.0, 0);
        Location feet = loc.clone().add(0, 0.15, 0);
        Location trail = feet.clone().subtract(vel.clone().multiply(1.5)); // lui lai phia sau
        Color c1 = sin.color1(), c2 = sin.color2();

        // nen chung: vet bui mau chu dao phia sau chan
        Fx.dust(w, trail, c1, 1.3f, 3, 0.25, b);

        switch (sin) {
            case SLOTH -> {
                boolean awake = st.isAwakened(nowMs);
                if (awake) { // trang thai thuc tinh: tia tim sac net
                    spawn(w, Particle.ELECTRIC_SPARK, body, 3, 0.4, 0.8, 0.4, 0.15, b);
                    Fx.dust(w, body, c2, 1.5f, 3, 0.5, b);
                    spawn(w, Particle.END_ROD, trail, 1, 0.2, 0.2, 0.2, 0.02, b);
                } else {
                    spawn(w, Particle.ASH, body, 3, 0.45, 0.8, 0.45, 0.0, b);
                    spawn(w, Particle.CLOUD, trail, 1, 0.2, 0.1, 0.2, 0.0, b);
                }
            }
            case GREED -> {
                spawn(w, Particle.WAX_ON, body, 2, 0.45, 0.8, 0.45, 0.0, b);
                Fx.dust(w, body, c2, 1.2f, 2, 0.5, b);
                if (r.nextInt(4) == 0 && b.take(1) > 0)
                    w.spawnParticle(Particle.ITEM, trail, 1, 0.2, 0.1, 0.2, 0.03, new ItemStack(Material.GOLD_NUGGET));
            }
            case WRATH -> {
                spawn(w, Particle.FLAME, trail, 3, 0.2, 0.1, 0.2, 0.02, b);
                if (r.nextInt(3) == 0) spawn(w, Particle.LAVA, body, 1, 0.4, 0.8, 0.4, 0.0, b);
                Fx.dust(w, body, c2, 1.2f, 2, 0.5, b);
                if (st.wrathStacks >= 6) spawn(w, Particle.SMOKE, body.clone().add(0, 0.9, 0), 2, 0.3, 0.2, 0.3, 0.02, b);
            }
            case ENVY -> { // xoan oc doi quanh than
                double a = st.auraTick * 0.55;
                for (int i = 0; i < 2; i++) {
                    double ang = a + i * Math.PI;
                    double y = 0.2 + ((st.auraTick * 0.15 + i) % 1.8);
                    Location pt = loc.clone().add(Math.cos(ang) * 0.8, y, Math.sin(ang) * 0.8);
                    Fx.dust(w, pt, c2, 1.1f, 1, 0.02, b);
                }
                spawn(w, Particle.SPORE_BLOSSOM_AIR, body, 2, 0.5, 0.8, 0.5, 0.0, b);
                spawn(w, Particle.WARPED_SPORE, trail, 1, 0.2, 0.1, 0.2, 0.0, b);
            }
            case GLUTTONY -> {
                Fx.dust(w, body, c2, 1.4f, 3, 0.5, b);
                spawn(w, Particle.DRIPPING_HONEY, body.clone().add(0, 0.9, 0), 1, 0.4, 0.1, 0.4, 0.0, b);
                spawn(w, Particle.CRIMSON_SPORE, trail, 2, 0.25, 0.1, 0.25, 0.0, b);
            }
            case LUST -> {
                if (r.nextInt(3) == 0) spawn(w, Particle.HEART, body.clone().add(0, 0.8, 0), 1, 0.4, 0.3, 0.4, 0.0, b);
                spawn(w, Particle.CHERRY_LEAVES, body.clone().add(0, 0.8, 0), 2, 0.5, 0.4, 0.5, 0.0, b);
                Fx.dust(w, body, c2, 1.2f, 2, 0.5, b);
            }
            case PRIDE -> { // vong hao quang quay tren dau
                double a = st.auraTick * 0.4;
                for (int i = 0; i < 3; i++) {
                    double ang = a + i * (2 * Math.PI / 3);
                    Location pt = loc.clone().add(Math.cos(ang) * 0.5, 2.35, Math.sin(ang) * 0.5);
                    spawn(w, Particle.END_ROD, pt, 1, 0, 0, 0, 0.0, b);
                }
                Fx.dust(w, body, c2, 1.2f, 2, 0.5, b);
                spawn(w, Particle.ENCHANT, body, 2, 0.5, 0.9, 0.5, 0.4, b);
            }
            case VOID -> { // bi hut nguoc vao than: nhu ho den
                Vector d = Fx.randomUnit();
                Location from = body.clone().add(d.clone().multiply(1.6));
                if (b.take(2) > 0) w.spawnParticle(Particle.REVERSE_PORTAL, from, 0, -d.getX(), -d.getY(), -d.getZ(), 0.5);
                spawn(w, Particle.SCULK_SOUL, trail, 1, 0.2, 0.2, 0.2, 0.01, b);
                Fx.dust(w, body, c1, 1.6f, 3, 0.5, b);
                Fx.dust(w, body, c2, 0.9f, 1, 0.5, b);
            }
        }
    }

    private static void spawn(World w, Particle p, Location l, int count, double dx, double dy, double dz,
                              double speed, Fx.Budget b) {
        int n = b.take(count);
        if (n > 0) w.spawnParticle(p, l, n, dx, dy, dz, speed);
    }
}
