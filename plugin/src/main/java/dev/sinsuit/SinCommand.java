package dev.sinsuit;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** /sinsuit <give|henshin|revert|warden|clearwardens|list|info|reload> */
public final class SinCommand implements CommandExecutor, TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final List<String> SUBS = List.of("give", "henshin", "revert", "warden", "clearwardens", "boss", "list", "info", "reload");

    private final SinSuitPlugin plugin;

    public SinCommand(SinSuitPlugin plugin) {
        this.plugin = plugin;
    }

    private void msg(CommandSender to, String mini) {
        to.sendMessage(MM.deserialize("<dark_gray>[<gradient:#ffd36b:#b8860b>SinSuit</gradient>]</dark_gray> " + mini));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (a.length == 0) { help(sender); return true; }
        String sub = a[0].toLowerCase(Locale.ROOT);

        if (sub.equals("list")) {
            for (Sin s : Sin.values()) {
                msg(sender, "<color:" + s.hex2() + ">" + s.id() + "</color> <gray>- " + s.display() + " | " + s.suitName() + " | " + s.perkName());
            }
            return true;
        }
        if (!sender.hasPermission("sinsuit.admin")) {
            msg(sender, "<red>Bạn cần quyền <white>sinsuit.admin</white>.");
            return true;
        }

        switch (sub) {
            case "give" -> give(sender, a);
            case "henshin" -> henshin(sender, a);
            case "revert" -> revert(sender, a);
            case "warden" -> warden(sender, a);
            case "boss" -> boss(sender, a);
            case "clearwardens" -> msg(sender, "Đã xoá <white>" + plugin.wardens().clear() + "</white> Warden test.");
            case "info" -> info(sender, a);
            case "reload" -> {
                plugin.reload();
                msg(sender, "<green>Đã reload config.");
            }
            default -> help(sender);
        }
        return true;
    }

    private void help(CommandSender s) {
        msg(s, "<gray>/sinsuit give belt|core|sigil|kit <sin|all> [player]");
        msg(s, "<gray>/sinsuit henshin <sin> [player] <dark_gray>(không cần Belt/Core)");
        msg(s, "<gray>/sinsuit revert [player]  <dark_gray>| <gray>/sinsuit info [player]");
        msg(s, "<gray>/sinsuit warden <1-20>  <dark_gray>| <gray>/sinsuit clearwardens");
        msg(s, "<gray>/sinsuit boss <sin|abort|list>  <dark_gray>(sin = dựng đấu trường ở khối bạn nhìn)");
        msg(s, "<gray>/sinsuit list  <dark_gray>| <gray>/sinsuit reload");
    }

    // ------------------------------------------------------------------ give

    private void give(CommandSender sender, String[] a) {
        if (a.length < 2) { help(sender); return; }
        String what = a[1].toLowerCase(Locale.ROOT);
        if (what.equals("belt")) {
            Player t = target(sender, a, 2);
            if (t == null) return;
            t.getInventory().addItem(plugin.items().belt());
            msg(sender, "Đã đưa <gold>Henshin Belt</gold> cho " + t.getName());
            return;
        }
        if (what.equals("core")) {
            if (a.length < 3) { msg(sender, "<red>Thiếu tên Đại Tội hoặc 'all'."); return; }
            Player t = target(sender, a, 3);
            if (t == null) return;
            if (a[2].equalsIgnoreCase("all")) {
                for (Sin s : Sin.values()) t.getInventory().addItem(plugin.items().core(s));
                msg(sender, "Đã đưa đủ 8 Core cho " + t.getName());
            } else {
                Optional<Sin> sin = Sin.byId(a[2]);
                if (sin.isEmpty()) { msg(sender, "<red>Không có Đại Tội: " + a[2]); return; }
                t.getInventory().addItem(plugin.items().core(sin.get()));
                msg(sender, "Đã đưa Core " + sin.get().display() + " cho " + t.getName());
            }
            return;
        }
        if (what.equals("sigil")) {
            if (a.length < 3) { msg(sender, "<red>Thiếu tên Đại Tội hoặc 'all'."); return; }
            Player t = target(sender, a, 3);
            if (t == null) return;
            if (a[2].equalsIgnoreCase("all")) {
                for (Sin s : Sin.values()) t.getInventory().addItem(plugin.items().sigil(s));
                msg(sender, "Đã đưa đủ 8 Sigil cho " + t.getName());
            } else {
                Optional<Sin> sin = Sin.byId(a[2]);
                if (sin.isEmpty()) { msg(sender, "<red>Không có Đại Tội: " + a[2]); return; }
                t.getInventory().addItem(plugin.items().sigil(sin.get()));
                msg(sender, "Đã đưa Sigil " + sin.get().display() + " cho " + t.getName());
            }
            return;
        }
        if (what.equals("kit")) { // tien loi: belt + 8 core
            Player t = target(sender, a, 2);
            if (t == null) return;
            t.getInventory().addItem(plugin.items().belt());
            for (Sin s : Sin.values()) t.getInventory().addItem(plugin.items().core(s));
            for (Sin s : Sin.values()) t.getInventory().addItem(plugin.items().sigil(s));
            msg(sender, "Đã đưa bộ Belt + 8 Core + 8 Sigil cho " + t.getName());
            return;
        }
        help(sender);
    }

    // ------------------------------------------------------------------ henshin / revert / info

    private void henshin(CommandSender sender, String[] a) {
        if (a.length < 2) { help(sender); return; }
        Optional<Sin> sin = Sin.byId(a[1]);
        if (sin.isEmpty()) { msg(sender, "<red>Không có Đại Tội: " + a[1] + " <gray>(dùng /sinsuit list)"); return; }
        Player t = target(sender, a, 2);
        if (t == null) return;
        String err = plugin.manager().tryStart(t, sin.get(), true);
        if (err != null) msg(sender, err);
    }

    private void revert(CommandSender sender, String[] a) {
        Player t = target(sender, a, 1);
        if (t == null) return;
        if (!plugin.manager().busy(t)) { msg(sender, "<gray>" + t.getName() + " không đang biến hình."); return; }
        if (plugin.manager().suit(t) != null) plugin.manager().revert(t, true);
        else plugin.manager().cancelTransform(t);
        msg(sender, "Đã giải biến " + t.getName());
    }

    private void info(CommandSender sender, String[] a) {
        Player t = target(sender, a, 1);
        if (t == null) return;
        SuitState st = plugin.manager().state(t);
        if (st == null) { msg(sender, "<gray>" + t.getName() + " không đang biến hình."); return; }
        var mh = t.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        msg(sender, t.getName() + ": <color:" + st.sin.hex2() + ">" + st.sin.display() + "</color>"
                + " | equipped=" + st.equipped + " | HP " + String.format("%.0f", t.getHealth()) + "/"
                + (mh != null ? String.format("%.0f", mh.getValue()) : "?")
                + " | swarm=" + st.swarm + " | wrath=" + st.wrathStacks + " | voidCharge=" + String.format("%.0f", st.voidCharge));
    }

    private void boss(CommandSender sender, String[] a) {
        if (a.length < 2) { msg(sender, "<gray>/sinsuit boss <sin>  |  boss abort  |  boss list"); return; }
        String sub = a[1].toLowerCase(Locale.ROOT);
        if (sub.equals("abort")) {
            msg(sender, "Đã dừng và phục hồi <white>" + plugin.bosses().abortAll() + "</white> đấu trường.");
            return;
        }
        if (sub.equals("list")) {
            var list = plugin.bosses().all();
            if (list.isEmpty()) msg(sender, "<gray>Không có trận boss nào đang diễn ra.");
            for (BossFight f : list) {
                msg(sender, "<white>" + f.sin.id() + "</white> <gray>tại " + f.layout.cx + " " + f.layout.cy + " " + f.layout.cz
                        + " | stage=" + f.stage + " | người chơi=" + f.participants.size());
            }
            return;
        }
        if (!(sender instanceof Player p)) { msg(sender, "<red>Chỉ người chơi mới dùng được."); return; }
        Optional<Sin> sin = Sin.byId(sub);
        if (sin.isEmpty()) { msg(sender, "<red>Không có Đại Tội: " + sub); return; }
        var block = p.getTargetBlockExact(8);
        if (block == null) { msg(sender, "<red>Hãy nhìn vào một khối đất trong 8 block."); return; }
        String err = plugin.bosses().challenge(p, block, sin.get(), true);
        if (err != null) msg(sender, err);
    }

    private void warden(CommandSender sender, String[] a) {
        if (!(sender instanceof Player p)) { msg(sender, "<red>Chỉ người chơi mới dùng được."); return; }
        int n = 10;
        if (a.length > 1) {
            try { n = Integer.parseInt(a[1]); } catch (NumberFormatException ex) { msg(sender, "<red>Số lượng không hợp lệ."); return; }
        }
        int done = plugin.wardens().spawn(p, n);
        msg(sender, "Đã spawn <white>" + done + "</white> Warden quanh bạn (mục tiêu: bạn). Dọn: <gray>/sinsuit clearwardens");
    }

    private Player target(CommandSender sender, String[] a, int idx) {
        if (a.length > idx) {
            Player t = Bukkit.getPlayerExact(a[idx]);
            if (t == null) msg(sender, "<red>Không tìm thấy người chơi " + a[idx]);
            return t;
        }
        if (sender instanceof Player p) return p;
        msg(sender, "<red>Cần chỉ định người chơi.");
        return null;
    }

    // ------------------------------------------------------------------ tab

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            SUBS.stream().filter(s -> s.startsWith(a[0].toLowerCase(Locale.ROOT))).forEach(out::add);
        } else if (a.length == 2) {
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "give" -> Stream.of("belt", "core", "sigil", "kit").forEach(out::add);
                case "boss" -> { out.addAll(Sin.ids()); out.add("abort"); out.add("list"); }
                case "henshin" -> out.addAll(Sin.ids());
                case "warden" -> Stream.of("1", "5", "10", "15", "20").forEach(out::add);
                case "revert", "info" -> Bukkit.getOnlinePlayers().forEach(pl -> out.add(pl.getName()));
                default -> { }
            }
        } else if (a.length == 3 && a[0].equalsIgnoreCase("give") && (a[1].equalsIgnoreCase("core") || a[1].equalsIgnoreCase("sigil"))) {
            out.addAll(Sin.ids());
            out.add("all");
        } else if (a.length >= 3) {
            Bukkit.getOnlinePlayers().forEach(pl -> out.add(pl.getName()));
        }
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
