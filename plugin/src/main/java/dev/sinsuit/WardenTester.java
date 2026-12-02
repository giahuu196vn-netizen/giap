package dev.sinsuit;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.persistence.PersistentDataType;

/** Spawn / don dep Warden de test (danh dau bang PDC nen chi xoa dung Warden do plugin tao). */
public final class WardenTester {
    private final SinSuitPlugin plugin;
    private final NamespacedKey tag;

    public WardenTester(SinSuitPlugin plugin) {
        this.plugin = plugin;
        this.tag = new NamespacedKey(plugin, "test_warden");
    }

    /** @return so Warden da spawn. */
    public int spawn(Player p, int requested) {
        Settings.Test cfg = plugin.settings().test();
        int n = Math.max(1, Math.min(requested, cfg.maxWardens()));
        World w = p.getWorld();
        Location c = p.getLocation();
        int inner = Math.min(n, 10);
        int outer = n - inner;
        int spawned = 0;
        for (int i = 0; i < n; i++) {
            boolean isInner = i < inner;
            int idx = isInner ? i : i - inner;
            int count = isInner ? inner : outer;
            double radius = cfg.radius() * (isInner ? 1.0 : 1.6);
            double ang = (2 * Math.PI * idx / Math.max(1, count)) + (isInner ? 0 : Math.PI / Math.max(1, count));
            Location at = c.clone().add(Math.cos(ang) * radius, 0, Math.sin(ang) * radius);
            // tim cho trong (toi da leo len 4 block)
            for (int up = 0; up < 5 && !(at.getBlock().isPassable() && at.clone().add(0, 1, 0).getBlock().isPassable()
                    && at.clone().add(0, 2, 0).getBlock().isPassable()); up++) {
                at.add(0, 1, 0);
            }
            try {
                w.spawn(at, Warden.class, wd -> {
                    wd.setPersistent(false);
                    wd.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
                    wd.setAnger(p, cfg.anger());
                    wd.setTarget(p);
                });
                spawned++;
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Khong spawn duoc Warden #" + i + ": " + ex.getMessage());
            }
        }
        return spawned;
    }

    public int clear() {
        int removed = 0;
        for (World w : plugin.getServer().getWorlds()) {
            for (Entity e : w.getEntitiesByClass(Warden.class)) {
                if (e.getPersistentDataContainer().has(tag, PersistentDataType.BYTE)) {
                    e.remove();
                    removed++;
                }
            }
        }
        return removed;
    }
}
