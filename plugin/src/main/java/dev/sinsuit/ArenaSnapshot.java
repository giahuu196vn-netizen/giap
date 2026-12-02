package dev.sinsuit;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Anh chup dia hinh truoc khi xay. Luu ra dia (gzip) de phuc hoi duoc ca khi server crash/tat dot ngot.
 * Dinh dang: world-uuid, cx, cy, cz, r, h, wallH, palette(size + chuoi BlockData), ids(short moi vi tri).
 */
final class ArenaSnapshot {
    private final List<BlockData> palette;
    private final int[] ids;

    private ArenaSnapshot(List<BlockData> palette, int[] ids) {
        this.palette = palette;
        this.ids = ids;
    }

    static ArenaSnapshot capture(ArenaLayout l) {
        List<BlockData> palette = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        int[] ids = new int[l.count];
        for (int i = 0; i < l.count; i++) {
            BlockData bd = l.world.getBlockAt(l.xs[i], l.ys[i], l.zs[i]).getBlockData();
            String key = bd.getAsString();
            Integer id = index.get(key);
            if (id == null) {
                id = palette.size();
                palette.add(bd);
                index.put(key, id);
            }
            ids[i] = id;
        }
        return new ArenaSnapshot(palette, ids);
    }

    BlockData get(int i) { return palette.get(ids[i]); }

    // ------------------------------------------------------------------ dia

    void save(Path file, ArenaLayout l) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp)))) {
            out.writeUTF(l.world.getUID().toString());
            out.writeInt(l.cx); out.writeInt(l.cy); out.writeInt(l.cz);
            out.writeInt(l.r); out.writeInt(l.h); out.writeInt(l.wallH);
            out.writeInt(palette.size());
            for (BlockData bd : palette) out.writeUTF(bd.getAsString());
            out.writeInt(ids.length);
            for (int id : ids) out.writeShort(id);
        }
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
    }

    record Loaded(ArenaLayout layout, ArenaSnapshot snapshot) {}

    /** @return null neu the gioi khong con hoac file hong. */
    static Loaded load(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(file)))) {
            UUID wid = UUID.fromString(in.readUTF());
            World w = Bukkit.getWorld(wid);
            int cx = in.readInt(), cy = in.readInt(), cz = in.readInt();
            int r = in.readInt(), h = in.readInt(), wallH = in.readInt();
            int ps = in.readInt();
            List<BlockData> palette = new ArrayList<>(ps);
            for (int i = 0; i < ps; i++) palette.add(Bukkit.createBlockData(in.readUTF()));
            int n = in.readInt();
            int[] ids = new int[n];
            for (int i = 0; i < n; i++) ids[i] = in.readUnsignedShort();
            if (w == null) return null;
            ArenaLayout l = new ArenaLayout(w, cx, cy, cz, r, h, wallH);
            if (l.count != n) return null;
            return new Loaded(l, new ArenaSnapshot(palette, ids));
        }
    }
}
