package dev.sinsuit;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.EnumMap;
import java.util.Map;

/** Dinh nghia tinh cua tung boss: loai sinh vat, minion, ten, va bo vat lieu san dau. */
public record BossDef(Sin sin, EntityType type, EntityType minion, String name, Theme theme) {

    public record Theme(Material floorA, Material floorB, Material accent, Material wall,
                        Material pillar, Material light, Material foundation) {}

    private static final Map<Sin, BossDef> DEFS = new EnumMap<>(Sin.class);

    static {
        put(new BossDef(Sin.SLOTH, EntityType.IRON_GOLEM, EntityType.HUSK, "Kẻ Ngủ Say Ngàn Năm",
                new Theme(Material.DEEPSLATE_TILES, Material.POLISHED_DEEPSLATE, Material.SOUL_SAND,
                        Material.DEEPSLATE_BRICKS, Material.POLISHED_BLACKSTONE, Material.SOUL_LANTERN, Material.DEEPSLATE)));
        put(new BossDef(Sin.GREED, EntityType.PIGLIN_BRUTE, EntityType.PIGLIN_BRUTE, "Vua Tham Lam Aurum",
                new Theme(Material.GOLD_BLOCK, Material.POLISHED_BLACKSTONE, Material.RAW_GOLD_BLOCK,
                        Material.POLISHED_BLACKSTONE_BRICKS, Material.CHISELED_POLISHED_BLACKSTONE, Material.LANTERN, Material.BLACKSTONE)));
        put(new BossDef(Sin.WRATH, EntityType.RAVAGER, EntityType.WITHER_SKELETON, "Quỷ Huyết Nộ Ignar",
                new Theme(Material.RED_NETHER_BRICKS, Material.NETHER_BRICKS, Material.MAGMA_BLOCK,
                        Material.NETHER_BRICKS, Material.CRIMSON_STEM, Material.SHROOMLIGHT, Material.NETHERRACK)));
        put(new BossDef(Sin.ENVY, EntityType.VINDICATOR, EntityType.VINDICATOR, "Bóng Gương Ghen Tị",
                new Theme(Material.MOSS_BLOCK, Material.MOSSY_STONE_BRICKS, Material.EMERALD_BLOCK,
                        Material.MOSSY_STONE_BRICKS, Material.WAXED_OXIDIZED_CUT_COPPER, Material.VERDANT_FROGLIGHT, Material.STONE)));
        put(new BossDef(Sin.GLUTTONY, EntityType.ZOGLIN, EntityType.ZOMBIE, "Thực Vương Vô Đáy",
                new Theme(Material.HONEYCOMB_BLOCK, Material.ORANGE_TERRACOTTA, Material.HONEY_BLOCK,
                        Material.BROWN_TERRACOTTA, Material.STRIPPED_OAK_LOG, Material.OCHRE_FROGLIGHT, Material.TERRACOTTA)));
        put(new BossDef(Sin.LUST, EntityType.EVOKER, EntityType.VEX, "Nữ Hoàng Nhung Đỏ",
                new Theme(Material.PINK_CONCRETE, Material.MAGENTA_CONCRETE, Material.RED_WOOL,
                        Material.CHERRY_PLANKS, Material.CHERRY_LOG, Material.PEARLESCENT_FROGLIGHT, Material.PINK_TERRACOTTA)));
        put(new BossDef(Sin.PRIDE, EntityType.WITHER_SKELETON, EntityType.SKELETON, "Quân Vương Tuyệt Đối",
                new Theme(Material.QUARTZ_BLOCK, Material.AMETHYST_BLOCK, Material.GOLD_BLOCK,
                        Material.PURPUR_BLOCK, Material.PURPUR_PILLAR, Material.SEA_LANTERN, Material.QUARTZ_BRICKS)));
        put(new BossDef(Sin.VOID, EntityType.ENDERMAN, EntityType.ENDERMITE, "Hư Vô Kẻ Gặt",
                new Theme(Material.OBSIDIAN, Material.BLACKSTONE, Material.CRYING_OBSIDIAN,
                        Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.END_ROD, Material.END_STONE)));
    }

    private static void put(BossDef d) { DEFS.put(d.sin(), d); }

    public static BossDef of(Sin sin) { return DEFS.get(sin); }
}
