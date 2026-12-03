package dev.sinsuit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class HenshinManager {
    private final SinSuitPlugin plugin;
    private final Map<UUID, SuitState> states = new HashMap<>();
    private final Map<UUID, HenshinSequence> activeSequences = new HashMap<>();

    public HenshinManager(SinSuitPlugin plugin) {
        this.plugin = plugin;
    }

    public SuitState getState(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), SuitState::new);
    }

    public boolean isBeltItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.getPersistentDataContainer().has(Items.BELT_KEY, PersistentDataType.STRING);
    }

    public Sin getCoreSin(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        String sinId = meta.getPersistentDataContainer().get(Items.CORE_KEY, PersistentDataType.STRING);
        return Sin.fromId(sinId);
    }

    public void startHenshin(Player player, Sin sin) {
        SuitState state = getState(player);
        if (state.isTransforming() || state.isHenshinActive()) {
            player.sendMessage(ChatColor.RED + "Bạn đang trong trạng thái biến hình hoặc đã biến thân!");
            return;
        }

        // Lưu Belt đang ở tay phải (slot 0..8) hoặc tìm Belt để giữ nguyên không làm mất
        PlayerInventory inv = player.getInventory();
        ItemStack held = inv.getItemInMainHand();
        int beltSlot = -1;
        ItemStack beltStack = null;

        if (isBeltItem(held)) {
            beltSlot = inv.getHeldItemSlot();
            beltStack = held.clone();
        } else {
            for (int i = 0; i < 9; i++) {
                ItemStack slotItem = inv.getItem(i);
                if (isBeltItem(slotItem)) {
                    beltSlot = i;
                    beltStack = slotItem.clone();
                    break;
                }
            }
        }

        state.setTransforming(true);
        state.setActiveSin(sin);
        state.setSavedBelt(beltStack);
        state.setSavedBeltSlot(beltSlot);

        // Giữ Belt cố định ở tay phải trong suốt quá trình biến hình
        if (beltStack != null && beltSlot >= 0) {
            inv.setHeldItemSlot(beltSlot);
            inv.setItem(beltSlot, beltStack);
        }

        HenshinSequence seq = new HenshinSequence(plugin, player, sin, () -> finishHenshin(player, sin));
        activeSequences.put(player.getUniqueId(), seq);
        seq.start();
    }

    private void finishHenshin(Player player, Sin sin) {
        activeSequences.remove(player.getUniqueId());
        SuitState state = getState(player);
        PlayerInventory inv = player.getInventory();

        // Đảm bảo Belt vẫn nằm nguyên ở tay phải
        if (state.getSavedBelt() != null && state.getSavedBeltSlot() >= 0) {
            inv.setHeldItemSlot(state.getSavedBeltSlot());
            inv.setItem(state.getSavedBeltSlot(), state.getSavedBelt().clone());
        }

        // Trang bị bộ giáp Đại Tội mạnh hơn bản cũ
        inv.setHelmet(Items.createArmorPiece(sin, "helmet"));
        inv.setChestplate(Items.createArmorPiece(sin, "chestplate"));
        inv.setLeggings(Items.createArmorPiece(sin, "leggings"));
        inv.setBoots(Items.createArmorPiece(sin, "boots"));

        applySinBuffs(player, sin, state);

        state.setTransforming(false);
        state.setHenshinActive(true);
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.5f, 1.0f);
        player.sendMessage(ChatColor.GOLD + "Biến hình thành công: " + ChatColor.YELLOW + sin.getDisplayName()
                + ChatColor.GRAY + " (Cầm Core + Ngồi + Chuột phải để hủy biến thân)");
    }

    public void cancelOrUnhénshin(Player player, boolean returnBeltToMainHand) {
        SuitState state = getState(player);
        HenshinSequence seq = activeSequences.remove(player.getUniqueId());
        if (seq != null) {
            seq.cancel();
        }

        PlayerInventory inv = player.getInventory();
        inv.setHelmet(null);
        inv.setChestplate(null);
        inv.setLeggings(null);
        inv.setBoots(null);

        removeSinBuffs(player);

        // Tự trả Belt vào tay phải khi hủy biến thân
        if (state.getSavedBelt() != null) {
            ItemStack beltCopy = state.getSavedBelt().clone();
            if (returnBeltToMainHand) {
                int targetSlot = state.getSavedBeltSlot() >= 0 ? state.getSavedBeltSlot() : inv.getHeldItemSlot();
                ItemStack currentInSlot = inv.getItem(targetSlot);
                if (currentInSlot != null && currentInSlot.getType() != Material.AIR && !isBeltItem(currentInSlot)) {
                    inv.addItem(currentInSlot);
                }
                inv.setHeldItemSlot(targetSlot);
                inv.setItem(targetSlot, beltCopy);
            } else {
                inv.addItem(beltCopy);
            }
        }

        state.setHenshinActive(false);
        state.setTransforming(false);
        state.setActiveSin(null);
        state.setSavedBelt(null);
        state.setWrathStacks(0);
        state.setBonusDamageMultiplier(1.0);
        state.setBonusDefenseMultiplier(1.0);

        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.3f, 0.9f);
        player.sendMessage(ChatColor.AQUA + "Đã hủy biến thân và trả Belt về tay phải.");
    }

    private void applySinBuffs(Player player, Sin sin, SuitState state) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(40.0); // Buff máu cơ bản gấp đôi bản thường
            player.setHealth(Math.min(player.getHealth() + 20.0, maxHealth.getValue()));
        }

        AttributeInstance moveSpeed = player.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
        if (moveSpeed != null) {
            double baseSpeed = 0.10;
            if (sin == Sin.LUST || sin == Sin.GREED) baseSpeed = 0.135;
            if (sin == Sin.SLOTH) baseSpeed = 0.085;
            moveSpeed.setBaseValue(baseSpeed);
        }

        switch (sin) {
            case PRIDE -> { state.setBonusDamageMultiplier(1.45); state.setBonusDefenseMultiplier(1.25); }
            case WRATH -> { state.setBonusDamageMultiplier(1.35); state.setBonusDefenseMultiplier(1.20); }
            case GREED -> { state.setBonusDamageMultiplier(1.30); state.setBonusDefenseMultiplier(1.25); }
            case ENVY -> { state.setBonusDamageMultiplier(1.35); state.setBonusDefenseMultiplier(1.20); }
            case LUST -> { state.setBonusDamageMultiplier(1.30); state.setBonusDefenseMultiplier(1.15); }
            case GLUTTONY -> { state.setBonusDamageMultiplier(1.25); state.setBonusDefenseMultiplier(1.45); }
            case SLOTH -> { state.setBonusDamageMultiplier(1.30); state.setBonusDefenseMultiplier(1.55); }
        }
    }

    private void removeSinBuffs(Player player) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(20.0);
            if (player.getHealth() > 20.0) {
                player.setHealth(20.0);
            }
        }
        AttributeInstance moveSpeed = player.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
        if (moveSpeed != null) {
            moveSpeed.setBaseValue(0.10);
        }
    }
}
