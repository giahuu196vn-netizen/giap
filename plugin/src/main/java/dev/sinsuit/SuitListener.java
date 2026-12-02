package dev.sinsuit;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/** Kich hoat henshin, khoa giap/belt, ky nang Shift+F, don dep khi chet/thoat/doi the gioi. */
public final class SuitListener implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final SinSuitPlugin plugin;

    public SuitListener(SinSuitPlugin plugin) {
        this.plugin = plugin;
    }

    // ================================================================== kich hoat

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        Optional<Sin> core = plugin.items().coreSin(p.getInventory().getItemInMainHand());
        if (core.isEmpty()) return;
        e.setCancelled(true);

        SuitState st = plugin.manager().state(p);
        if (st != null) { // da bien hinh: Shift + chuot phai = giai bien
            if (st.equipped && p.isSneaking()) plugin.manager().revert(p, true);
            return;
        }
        if (!p.hasPermission("sinsuit.use")) {
            p.sendMessage(MM.deserialize("<red>Bạn không có quyền dùng Henshin."));
            return;
        }
        if (plugin.settings().henshin().requireBelt() && !plugin.items().isBelt(p.getInventory().getItemInOffHand())) {
            p.sendActionBar(MM.deserialize("<red>Hãy đặt <gold>Henshin Belt</gold> vào tay phụ (F) trước."));
            return;
        }
        String err = plugin.manager().tryStart(p, core.get(), false);
        if (err != null) p.sendActionBar(MM.deserialize(err));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        SuitState st = plugin.manager().state(p);
        if (st == null) return;
        e.setCancelled(true); // belt o tay phu bi khoa
        if (st.equipped && p.isSneaking()) plugin.skills().cast(p, st);
    }

    // ================================================================== khoa giap / belt

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!plugin.manager().busy(p)) return;
        Items items = plugin.items();
        boolean own = e.getClickedInventory() != null && e.getClickedInventory().getType() == InventoryType.PLAYER;
        boolean locked = items.isArmor(e.getCurrentItem()) || items.isArmor(e.getCursor())
                || e.getClick() == ClickType.SWAP_OFFHAND
                || (own && (e.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.ARMOR || e.getSlot() == 40));
        if (locked) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p && plugin.manager().busy(p) && plugin.items().isArmor(e.getOldCursor())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (!plugin.manager().busy(p)) return;
        ItemStack it = e.getItemDrop().getItemStack();
        if (plugin.items().isArmor(it) || plugin.items().isBelt(it)) e.setCancelled(true);
    }

    // ================================================================== vong doi

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (plugin.manager().busy(p)) {
            plugin.manager().handleDeath(p, e.getDrops(), e.getKeepInventory());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.manager().cancelTransform(e.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.manager().onJoin(e.getPlayer());
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Settings.Henshin h = plugin.settings().henshin();
        Player p = e.getPlayer();
        if (plugin.manager().busy(p) && !h.worlds().isEmpty() && !h.worlds().contains(p.getWorld().getName())) {
            plugin.manager().cancelTransform(p);
        }
    }
}
