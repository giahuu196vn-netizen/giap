package dev.sinsuit;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/** Su kien lien quan boss: khieu chien bang Sigil, bao ve san dau, sat thuong len boss, chet/thoat. */
public final class BossListener implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final SinSuitPlugin plugin;

    public BossListener(SinSuitPlugin plugin) {
        this.plugin = plugin;
    }

    // ================================================================== khieu chien

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        Optional<Sin> sin = plugin.items().sigilSin(hand);
        if (sin.isEmpty()) return;
        e.setCancelled(true);
        if (!p.hasPermission("sinsuit.use")) {
            p.sendMessage(MM.deserialize("<red>Bạn không có quyền."));
            return;
        }
        String err = plugin.bosses().challenge(p, e.getClickedBlock(), sin.get(), false);
        if (err != null) {
            p.sendMessage(MM.deserialize(err));
            return;
        }
        hand.setAmount(hand.getAmount() - 1);   // tieu hao 1 Sigil khi khieu chien thanh cong
    }

    // ================================================================== sat thuong

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Entity en = e.getEntity();
        BossManager bm = plugin.bosses();
        if (en instanceof Player p) {
            BossFight pf = bm.fightOfParticipant(p.getUniqueId());
            // bat tu trong luc dung san va trieu hoi
            if (pf != null && (pf.stage == BossFight.Stage.BUILD || pf.stage == BossFight.Stage.SUMMON
                    || pf.stage == BossFight.Stage.WAIT || pf.stage == BossFight.Stage.RESTORE)) {
                e.setCancelled(true);
            }
            return;
        }
        BossFight f = bm.byEntity(en);
        if (f != null && !bm.isMinion(en)) f.onBossDamaged(e);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        BossManager bm = plugin.bosses();
        Entity en = e.getEntity();
        BossFight f = bm.byEntity(en);
        if (f == null) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        if (bm.isMinion(en)) f.onMinionDeath(en.getUniqueId());
        else if (f.boss != null && en.getUniqueId().equals(f.boss.getUniqueId())) f.onBossDeath();
    }

    /** Chay truoc SuitListener (HIGHEST) de keepInventory duoc doc dung. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent e) {
        BossFight f = plugin.bosses().fightOfParticipant(e.getEntity().getUniqueId());
        if (f == null || !plugin.settings().boss().keepInventory()) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        BossFight f = plugin.bosses().fightOfParticipant(e.getPlayer().getUniqueId());
        if (f != null) f.removeParticipant(e.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if ((c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || c == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT)
                && plugin.bosses().fightOfParticipant(e.getPlayer().getUniqueId()) != null) {
            e.setCancelled(true);
        }
    }

    // ================================================================== bao ve san dau

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (plugin.bosses().inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (plugin.bosses().inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.bosses().inArena(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (plugin.bosses().inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (plugin.bosses().inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (plugin.bosses().inArena(e.getToBlock().getLocation()) || plugin.bosses().inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> plugin.bosses().inArena(b.getLocation()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> plugin.bosses().inArena(b.getLocation()))) e.setCancelled(true);
    }

    /** Enderman nhat khoi, Ravager phah la... lam hong san dau. */
    @EventHandler(ignoreCancelled = true)
    public void onMobGrief(EntityChangeBlockEvent e) {
        if (plugin.bosses().byEntity(e.getEntity()) != null || plugin.bosses().inArena(e.getBlock().getLocation())) e.setCancelled(true);
    }
}
