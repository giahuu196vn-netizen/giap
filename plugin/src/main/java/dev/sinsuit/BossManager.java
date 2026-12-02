package dev.sinsuit;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** Dieu phoi cac tran boss: kiem tra dieu kien, tao san, truy van, khoi phuc sau crash. */
public final class BossManager {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final SinSuitPlugin plugin;
    private final Map<UUID, BossFight> fights = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    private final NamespacedKey bossKey;
    private final NamespacedKey minionKey;
    private final Path dir;

    public BossManager(SinSuitPlugin plugin) {
        this.plugin = plugin;
        this.bossKey = new NamespacedKey(plugin, "boss_fight");
        this.minionKey = new NamespacedKey(plugin, "boss_minion");
        this.dir = plugin.getDataFolder().toPath().resolve("arenas");
    }

    NamespacedKey bossKey() { return bossKey; }
    NamespacedKey minionKey() { return minionKey; }

    // ================================================================== khieu chien

    /** @return null neu thanh cong, nguoc lai la ly do (MiniMessage). */
    public String challenge(Player p, Block clicked, Sin sin, boolean admin) {
        Settings.Boss cfg = plugin.settings().boss();
        World w = clicked.getWorld();
        if (fightOfParticipant(p.getUniqueId()) != null) return "<red>Bạn đang trong một trận boss.";
        if (!admin) {
            Long until = cooldowns.get(p.getUniqueId());
            long now = System.currentTimeMillis();
            if (until != null && now < until) return "<red>Hồi khiêu chiến: <white>" + ((until - now) / 1000 + 1) + "s";
            if (cfg.requireSuit() && plugin.manager().suit(p) == null) return "<red>Phải mặc giáp Henshin mới được khiêu chiến.";
        }
        int cx = clicked.getX(), cy = clicked.getY(), cz = clicked.getZ();
        if (cy - 1 < w.getMinHeight() || cy + cfg.height() >= w.getMaxHeight()) return "<red>Độ cao không đủ chỗ dựng đấu trường.";
        for (BossFight f : fights.values()) {
            double dx = f.layout.cx - cx, dz = f.layout.cz - cz;
            if (f.layout.world == w && Math.sqrt(dx * dx + dz * dz) < f.layout.r + cfg.radius() + 4)
                return "<red>Quá gần một đấu trường khác.";
        }

        ArenaLayout layout = new ArenaLayout(w, cx, cy, cz, cfg.radius(), cfg.height(), cfg.wallHeight());
        // khong dung vao ruong/bien/lo nung... vi phuc hoi khong khoi phuc duoc noi dung
        for (int i = 0; i < layout.count; i++) {
            Block b = w.getBlockAt(layout.xs[i], layout.ys[i], layout.zs[i]);
            if (b.getState(false) instanceof TileState) {
                return "<red>Khu vực có khối chứa dữ liệu (rương/biển/lò...) tại <white>" + b.getX() + " " + b.getY() + " " + b.getZ()
                        + "</white>. Hãy chọn nơi trống hơn.";
            }
        }

        Set<UUID> players = new HashSet<>();
        players.add(p.getUniqueId());
        for (Player o : w.getPlayers()) {
            if (o != p && o.getGameMode() != org.bukkit.GameMode.SPECTATOR && o.getLocation().distance(p.getLocation()) <= cfg.joinRadius()) {
                players.add(o.getUniqueId());
            }
        }

        ArenaSnapshot snap = ArenaSnapshot.capture(layout);
        BossFight fight = new BossFight(plugin, this, sin, layout, snap, players);
        try {
            snap.save(dir.resolve(fight.id + ".snap"), layout);   // truoc khi dung vao bat ky khoi nao
        } catch (IOException e) {
            plugin.getLogger().severe("Khong luu duoc snapshot san dau: " + e);
            return "<red>Không lưu được bản sao địa hình, huỷ khiêu chiến.";
        }
        fights.put(fight.id, fight);
        cooldowns.put(p.getUniqueId(), System.currentTimeMillis() + cfg.challengeCooldownSec() * 1000L);
        fight.begin();
        return null;
    }

    // ================================================================== truy van

    public BossFight fightOfParticipant(UUID u) {
        for (BossFight f : fights.values()) if (f.isParticipant(u)) return f;
        return null;
    }

    /** Boss hoac minion -> tran dau tuong ung (nhan qua PDC). */
    public BossFight byEntity(Entity e) {
        String s = e.getPersistentDataContainer().get(bossKey, PersistentDataType.STRING);
        if (s == null) return null;
        try {
            return fights.get(UUID.fromString(s));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public boolean isMinion(Entity e) {
        return e.getPersistentDataContainer().has(minionKey, PersistentDataType.BYTE);
    }

    public boolean inArena(Location l) {
        for (BossFight f : fights.values()) if (f.layout.contains(l)) return true;
        return false;
    }

    public List<BossFight> all() { return new ArrayList<>(fights.values()); }

    void finished(BossFight f) {
        fights.remove(f.id);
        try {
            Files.deleteIfExists(dir.resolve(f.id + ".snap"));
        } catch (IOException e) {
            plugin.getLogger().warning("Khong xoa duoc snapshot: " + e);
        }
    }

    // ================================================================== tat / crash recovery

    public int abortAll() {
        List<BossFight> list = new ArrayList<>(fights.values());
        for (BossFight f : list) f.abortNow();
        return list.size();
    }

    /** Goi khi bat plugin: phuc hoi moi san dau con sot (server tung crash/tat khi dang danh). */
    public void recover() {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path f : s.filter(x -> x.getFileName().toString().endsWith(".snap")).toList()) {
                try {
                    ArenaSnapshot.Loaded l = ArenaSnapshot.load(f);
                    if (l == null) {
                        plugin.getLogger().warning("Bo qua snapshot khong dung duoc (the gioi mat?): " + f.getFileName());
                        continue;
                    }
                    ArenaLayout lay = l.layout();
                    for (int i = lay.count - 1; i >= 0; i--) {
                        lay.world.getBlockAt(lay.xs[i], lay.ys[i], lay.zs[i]).setBlockData(l.snapshot().get(i), false);
                    }
                    BoundingBox box = new BoundingBox(lay.cx - lay.r, lay.cy - 2, lay.cz - lay.r, lay.cx + lay.r + 1, lay.cy + lay.h + 2, lay.cz + lay.r + 1);
                    for (Entity e : lay.world.getNearbyEntities(box)) {
                        if (e.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING)) e.remove();
                    }
                    Files.deleteIfExists(f);
                    plugin.getLogger().info("Da phuc hoi san dau con sot tai " + lay.cx + "," + lay.cy + "," + lay.cz);
                } catch (IOException | RuntimeException ex) {
                    plugin.getLogger().severe("Phuc hoi snapshot " + f.getFileName() + " that bai: " + ex);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Khong doc duoc thu muc arenas: " + e);
        }
    }

    public void shutdown() {
        abortAll();
    }
}
