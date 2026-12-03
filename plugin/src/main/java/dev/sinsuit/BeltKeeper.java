package dev.sinsuit;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** Temporarily moves the off-hand belt out of sight while its suit is equipped. */
final class BeltKeeper {
    private final SinSuitPlugin plugin;
    private final NamespacedKey key;
    private BukkitTask task;

    BeltKeeper(SinSuitPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "stashed_belt");
    }

    void start() {
        stopTask();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    void stop() {
        stopTask();
        // Restore before the manager reverts suits during plugin shutdown.
        for (Player player : Bukkit.getOnlinePlayers()) restore(player);
    }

    private void stopTask() {
        if (task != null) task.cancel();
        task = null;
    }

    private void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            SuitState state = plugin.manager().state(player);
            if (state != null && state.equipped) hide(player);
            else if (state == null) restore(player);
        }
    }

    private void hide(Player player) {
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (!plugin.items().isBelt(offhand)) return;
        if (!player.getPersistentDataContainer().has(key, PersistentDataType.BYTE_ARRAY)) {
            player.getPersistentDataContainer().set(key, PersistentDataType.BYTE_ARRAY,
                    ItemStack.serializeItemsAsBytes(new ItemStack[]{offhand.clone()}));
        }
        player.getInventory().setItemInOffHand(null);
    }

    private void restore(Player player) {
        byte[] data = player.getPersistentDataContainer().get(key, PersistentDataType.BYTE_ARRAY);
        if (data == null) return;
        ItemStack belt;
        try {
            ItemStack[] items = ItemStack.deserializeItemsFromBytes(data);
            belt = items.length == 0 ? null : items[0];
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not restore stashed Henshin Belt for " + player.getName() + ": " + ex.getMessage());
            return;
        }
        player.getPersistentDataContainer().remove(key);
        if (belt == null || belt.getType().isAir()) return;
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (offhand == null || offhand.getType().isAir()) {
            player.getInventory().setItemInOffHand(belt);
            return;
        }
        var leftovers = player.getInventory().addItem(belt);
        leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
    }
}
