package dev.sinsuit;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/** Tien ich ve particle. Moi ham ton "budget" de khong vuot tran particle/tick. */
public final class Fx {
    private Fx() {}

    /** Bo dem particle cho 1 tick. */
    public static final class Budget {
        private int left;
        public Budget(int max) { this.left = max; }
        public int take(int want) {
            int n = Math.min(want, left);
            left -= n;
            return n;
        }
        public boolean has() { return left > 0; }
    }

    public static Particle.DustOptions dust(Color c, float size) {
        return new Particle.DustOptions(c, size);
    }

    public static void dust(World w, Location l, Color c, float size, int count, double spread, Budget b) {
        int n = b.take(count);
        if (n > 0) w.spawnParticle(Particle.DUST, l, n, spread, spread, spread, 0, dust(c, size));
    }

    /** Hat bay ra ngoai theo huong (count=0 => offset la van toc). */
    public static void ray(World w, Location l, Particle p, Vector dir, double speed, Budget b) {
        if (b.take(1) > 0) w.spawnParticle(p, l, 0, dir.getX(), dir.getY(), dir.getZ(), speed);
    }

    public static void ring(World w, Location center, double radius, int points, double phase,
                            Color c, float size, Budget b) {
        int n = b.take(points);
        if (n <= 0) return;
        double step = 2 * Math.PI / n;
        Particle.DustOptions opt = dust(c, size);
        for (int i = 0; i < n; i++) {
            double a = phase + i * step;
            w.spawnParticle(Particle.DUST, center.getX() + Math.cos(a) * radius, center.getY(),
                    center.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0, opt);
        }
    }

    public static void line(World w, Location from, Vector dir, double length, double step,
                            Color c1, Color c2, float size, Particle accent, Budget b) {
        Vector d = dir.clone().normalize();
        Particle.DustOptions o1 = dust(c1, size);
        Particle.DustOptions o2 = dust(c2, size * 0.8f);
        int idx = 0;
        for (double t = 0; t <= length; t += step, idx++) {
            if (!b.has()) return;
            Location p = from.clone().add(d.getX() * t, d.getY() * t, d.getZ() * t);
            b.take(1);
            w.spawnParticle(Particle.DUST, p, 1, 0.05, 0.05, 0.05, 0, (idx & 1) == 0 ? o1 : o2);
            if (accent != null && idx % 4 == 0 && b.take(1) > 0) w.spawnParticle(accent, p, 1, 0, 0, 0, 0);
        }
    }

    public static Vector randomUnit() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double z = r.nextDouble(-1, 1);
        double a = r.nextDouble(0, 2 * Math.PI);
        double s = Math.sqrt(1 - z * z);
        return new Vector(s * Math.cos(a), z, s * Math.sin(a));
    }

    public static double easeOut(double t) {
        double u = 1 - Math.min(1, Math.max(0, t));
        return 1 - u * u * u;
    }
}
