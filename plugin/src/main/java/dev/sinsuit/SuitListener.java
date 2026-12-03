package dev.sinsuit;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;

public class SuitListener implements Listener {
    private final HenshinManager henshinManager;

    public SuitListener(HenshinManager henshinManager) {
        this.henshinManager = henshinManager;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        SuitState state = henshinManager.getState(player);
        Sin coreSin = henshinManager.getCoreSin(event.getItem());

        // Đang biến thân + cầm đúng Core của Đại Tội hiện tại + đang ngồi (Sneak) + chuột phải -> Hủy biến thân & trả Belt
        if (state.isHenshinActive() && player.isSneaking() && coreSin != null && coreSin == state.getActiveSin()) {
            event.setCancelled(true);
            henshinManager.cancelOrUnhénshin(player, true);
            return;
        }

        // Đang cầm Belt và chuột phải để biến hình (nếu có PDC sin trên Belt hoặc dùng Core đang cầm)
        if (!state.isHenshinActive() && !state.isTransforming() && henshinManager.isBeltItem(event.getItem())) {
            Sin targetSin = coreSin != null ? coreSin : Sin.PRIDE;
            event.setCancelled(true);
            henshinManager.startHenshin(player, targetSin);
        }
    }

    @EventHandler
    public void onDropBelt(PlayerDropItemEvent event) {
        SuitState state = henshinManager.getState(event.getPlayer());
        if ((state.isTransforming() || state.isHenshinActive()) && henshinManager.isBeltItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        SuitState state = henshinManager.getState(player);
        if (state.isHenshinActive() && event.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.ARMOR) {
            event.setCancelled(true);
        }
    }
}
