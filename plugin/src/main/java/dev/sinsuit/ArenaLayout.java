package dev.sinsuit;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.util.HashSet;
import java.util.Set;

/**
 * Hinh hoc san dau: khoi tru ban kinh r, tu y=cy-1 toi y=cy+h. Cac vi tri xep theo y TANG DAN
 * (xay tu duoi len; phuc hoi duyet nguoc tu tren xuong de nguoi choi van dung tren san toi cuoi).
 */
final class ArenaLayout {
    final World world;
    final int cx, cy, cz, r, h, wallH;
    final int[] xs, ys, zs;
    final int count;
    private final Set<Integer> pillars = new HashSet<>();

    ArenaLayout(World world, int cx, int cy, int cz, int r, int h, int wallH) {
        this.world = world;
        this.cx = cx; this.cy = cy; this.cz = cz;
        this.r = r; this.h = h; this.wallH = wallH;

        int w = 2 * r + 1;
        int[] tx = new int[w * w * (h + 2)], ty = new int[tx.length], tz = new int[tx.length];
        int n = 0;
        for (int y = cy - 1; y <= cy + h; y++) {
            for (int x = cx - r; x <= cx + r; x++) {
                for (int z = cz - r; z <= cz + r; z++) {
                    int dx = x - cx, dz = z - cz;
                    if (dx * dx + dz * dz <= r * r) { tx[n] = x; ty[n] = y; tz[n] = z; n++; }
                }
            }
        }
        this.count = n;
        this.xs = java.util.Arrays.copyOf(tx, n);
        this.ys = java.util.Arrays.copyOf(ty, n);
        this.zs = java.util.Arrays.copyOf(tz, n);

        // 8 tru da, moi tru day 2x2
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            int px = (int) Math.round(Math.cos(a) * (r - 3));
            int pz = (int) Math.round(Math.sin(a) * (r - 3));
            for (int ox = 0; ox <= 1; ox++) for (int oz = 0; oz <= 1; oz++) pillars.add(key(px + ox, pz + oz));
        }
    }

    private static int key(int dx, int dz) { return (dx + 512) * 1024 + (dz + 512); }

    /** Vat lieu can dat o vi tri i (null = giu nguyen). */
    Material target(int i, BlockData original, BossDef.Theme th) {
        int dx = xs[i] - cx, dz = zs[i] - cz, dy = ys[i] - cy;
        int d2 = dx * dx + dz * dz;
        boolean ring = d2 >= (r - 1) * (r - 1);

        if (dy == h) return Material.BARRIER;                       // nap tran vo hinh (chong bay thoat)
        if (dy == -1) return original.getMaterial().isSolid() ? null : th.foundation();
        if (dy == 0) {
            if (ring) return th.wall();
            if (d2 <= 4) return th.accent();                        // an hieu trung tam
            if (d2 >= 36 && d2 <= 40) return th.accent();           // vong trang tri
            return ((dx + dz) & 1) == 0 ? th.floorA() : th.floorB();
        }
        if (ring) return dy <= wallH ? th.wall() : Material.BARRIER;
        if (dy <= wallH - 1 && pillars.contains(key(dx, dz))) {
            return dy == wallH - 1 ? th.light() : th.pillar();
        }
        return Material.AIR;
    }

    boolean contains(Location l) {
        if (l.getWorld() != world) return false;
        double dx = l.getX() - (cx + 0.5), dz = l.getZ() - (cz + 0.5);
        return dx * dx + dz * dz <= (r + 1.0) * (r + 1.0) && l.getY() >= cy - 1 && l.getY() <= cy + h + 1;
    }

    Location top() { return new Location(world, cx + 0.5, cy + 1, cz + 0.5); }

    /** Cho dung an toan o cot trung tam, tinh tu dia hinh GOC. */
    Location landing(ArenaSnapshot snap) {
        int best = cy + h + 1;
        for (int y = cy + 1; y < cy + h - 1; y++) {
            if (solidAt(snap, cx, y, cz) || solidAt(snap, cx, y + 1, cz)) continue;
            best = y;
            break;
        }
        return new Location(world, cx + 0.5, best, cz + 0.5);
    }

    private boolean solidAt(ArenaSnapshot snap, int x, int y, int z) {
        for (int i = 0; i < count; i++) {
            if (xs[i] == x && ys[i] == y && zs[i] == z) return snap.get(i).getMaterial().isSolid();
        }
        return false;
    }
}
