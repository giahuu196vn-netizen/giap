package dev.sinsuit;

import com.google.common.collect.ImmutableMultimap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.Optional;

/**
 * Tao + nhan dien vat pham. Moi dinh danh dua tren PDC (khop 100% voi recipe data pack
 * qua custom_data.PublicBukkitValues) va moi hinh anh dua tren item_model/equippable cua Resource Pack.
 *
 * ID dong bo voi Resource Pack (namespace "sinsuit"):
 *   item_model  : sinsuit:henshin_belt | sinsuit:core_<sin> | sinsuit:<sin>_<helmet|chestplate|leggings|boots>
 *   equippable  : sinsuit:<sin>   (assets/sinsuit/equipment/<sin>.json)
 */
public final class Items {
    public static final String NS = "sinsuit";
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final NamespacedKey kItem;
    private final NamespacedKey kSin;

    public Items(SinSuitPlugin plugin) {
        this.kItem = new NamespacedKey(NS, "item");   // sinsuit:item = belt | core | armor
        this.kSin = new NamespacedKey(NS, "sin");     // sinsuit:sin  = sloth...
    }

    // ------------------------------------------------------------------ tao vat pham

    public ItemStack belt() {
        ItemStack it = new ItemStack(Material.LEATHER);
        ItemMeta m = it.getItemMeta();
        m.displayName(name("<gradient:#ffd36b:#b8860b><bold>Henshin Belt</bold></gradient>"));
        m.lore(List.of(
                name("<gray>Đặt vào <white>tay phụ</white> (F) để trang bị."),
                name("<gray>Cầm một <gold>Core</gold> ở tay chính rồi <white>chuột phải</white> để biến hình."),
                name("<dark_gray>Shift + chuột phải bằng Core: giải biến.")));
        m.setItemModel(new NamespacedKey(NS, "henshin_belt"));
        m.setMaxStackSize(1);
        m.setEnchantmentGlintOverride(true);
        m.getPersistentDataContainer().set(kItem, PersistentDataType.STRING, "belt");
        it.setItemMeta(m);
        return it;
    }

    public ItemStack core(Sin sin) {
        ItemStack it = new ItemStack(Material.ECHO_SHARD);
        ItemMeta m = it.getItemMeta();
        m.displayName(name("<gradient:" + sin.hex1() + ":" + sin.hex2() + "><bold>Core " + sin.display() + "</bold></gradient>"));
        m.lore(List.of(
                name("<gray>Đại Tội: <color:" + sin.hex2() + ">" + sin.display() + "</color>"),
                name("<gray>Đặc quyền: <white>" + sin.perkName()),
                name("<dark_gray>Cầm tay chính + chuột phải (Belt ở tay phụ)")));
        m.setItemModel(new NamespacedKey(NS, "core_" + sin.id()));
        m.setMaxStackSize(1);
        m.setEnchantmentGlintOverride(true);
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        pdc.set(kItem, PersistentDataType.STRING, "core");
        pdc.set(kSin, PersistentDataType.STRING, sin.id());
        it.setItemMeta(m);
        return it;
    }

    /** Sigil khieu chien: chuot phai vao 1 khoi dat de trieu hoi boss cua Dai Toi do. */
    public ItemStack sigil(Sin sin) {
        ItemStack it = new ItemStack(Material.TOTEM_OF_UNDYING);
        ItemMeta m = it.getItemMeta();
        m.displayName(name("<gradient:" + sin.hex1() + ":" + sin.hex2() + "><bold>Sigil Khiêu Chiến · " + sin.display() + "</bold></gradient>"));
        m.lore(List.of(
                name("<gray>Boss: <color:" + sin.hex2() + ">" + BossDef.of(sin).name() + "</color>"),
                name("<gray>Chuột phải vào <white>một khối đất</white> để dựng đấu trường."),
                name("<dark_gray>Nên mặc giáp Henshin trước khi khiêu chiến.")));
        m.setItemModel(new NamespacedKey(NS, "sigil_" + sin.id()));
        m.setMaxStackSize(16);
        m.setEnchantmentGlintOverride(true);
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        pdc.set(kItem, PersistentDataType.STRING, "sigil");
        pdc.set(kSin, PersistentDataType.STRING, sin.id());
        it.setItemMeta(m);
        return it;
    }

    public Optional<Sin> sigilSin(ItemStack it) {
        if (!"sigil".equals(tag(it, kItem))) return Optional.empty();
        return Sin.byId(tag(it, kSin));
    }

    public ItemStack armorPiece(Sin sin, EquipmentSlot slot) {
        String part;
        Material mat;
        switch (slot) {
            case HEAD -> { part = "helmet"; mat = Material.NETHERITE_HELMET; }
            case CHEST -> { part = "chestplate"; mat = Material.NETHERITE_CHESTPLATE; }
            case LEGS -> { part = "leggings"; mat = Material.NETHERITE_LEGGINGS; }
            case FEET -> { part = "boots"; mat = Material.NETHERITE_BOOTS; }
            default -> throw new IllegalArgumentException("Not an armor slot: " + slot);
        }
        ItemStack it = new ItemStack(mat);
        ItemMeta m = it.getItemMeta();
        m.displayName(name("<gradient:" + sin.hex1() + ":" + sin.hex2() + "><bold>" + sin.suitName() + "</bold></gradient> <dark_gray>[" + part + "]"));
        m.lore(List.of(name("<gray>Đại Tội: <color:" + sin.hex2() + ">" + sin.display() + "</color>"),
                name("<dark_gray>Gắn chặt với Henshin - không thể tháo.")));
        // Hien thi do Resource Pack quyet dinh (equippable.asset_id + item_model); chi so do plugin cap qua Attribute.
        m.setItemModel(new NamespacedKey(NS, sin.id() + "_" + part));
        EquippableComponent eq = m.getEquippable();
        eq.setSlot(slot);
        eq.setModel(new NamespacedKey(NS, sin.id()));
        m.setEquippable(eq);
        m.setAttributeModifiers(ImmutableMultimap.of());   // xoa attribute mac dinh cua netherite
        m.setUnbreakable(true);
        m.addEnchant(Enchantment.BINDING_CURSE, 1, true);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ARMOR_TRIM);
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        pdc.set(kItem, PersistentDataType.STRING, "armor");
        pdc.set(kSin, PersistentDataType.STRING, sin.id());
        it.setItemMeta(m);
        return it;
    }

    /** Thu tu cua setArmorContents: boots, leggings, chestplate, helmet. */
    public ItemStack[] fullSuit(Sin sin) {
        return new ItemStack[]{
                armorPiece(sin, EquipmentSlot.FEET),
                armorPiece(sin, EquipmentSlot.LEGS),
                armorPiece(sin, EquipmentSlot.CHEST),
                armorPiece(sin, EquipmentSlot.HEAD)};
    }

    // ------------------------------------------------------------------ nhan dien

    private String tag(ItemStack it, NamespacedKey key) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    public boolean isBelt(ItemStack it) { return "belt".equals(tag(it, kItem)); }

    public boolean isArmor(ItemStack it) { return "armor".equals(tag(it, kItem)); }

    public Optional<Sin> coreSin(ItemStack it) {
        if (!"core".equals(tag(it, kItem))) return Optional.empty();
        return Sin.byId(tag(it, kSin));
    }

    private static Component name(String mini) {
        return MM.deserialize(mini).decoration(TextDecoration.ITALIC, false);
    }
}
