package dev.sinsuit;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Seven selectable Sins. VOID remains as a compatibility value for old saves/config only. */
public enum Sin {
    SLOTH("sloth", "Lười Biếng", "Giáp Ngủ Say", "Thức tỉnh bùng nổ", 0x6C7A93, 0xB07CFF,
            Particle.ASH, Particle.CLOUD, Material.DEEPSLATE, 1.0),
    GREED("greed", "Tham Lam", "Giáp Kim Tham", "Cướp đoạt vô đáy", 0xD4A017, 0xFFE27A,
            Particle.WAX_ON, Particle.END_ROD, Material.GOLD_BLOCK, 1.0),
    WRATH("wrath", "Phẫn Nộ", "Giáp Huyết Nộ", "Cuồng nộ tích lũy", 0xB3121B, 0xFF6A1F,
            Particle.FLAME, Particle.LAVA, Material.MAGMA_BLOCK, 0.8),
    ENVY("envy", "Ghen Tị", "Giáp Lục Kính", "Phản chiếu đố kỵ", 0x1F9E5A, 0x9CFFC4,
            Particle.SPORE_BLOSSOM_AIR, Particle.WARPED_SPORE, Material.EMERALD_BLOCK, 1.0),
    GLUTTONY("gluttony", "Tham Ăn", "Giáp Thực Vương", "Nuốt chửng", 0xC26A1B, 0xFFC25A,
            Particle.DRIPPING_HONEY, Particle.CRIMSON_SPORE, Material.HONEYCOMB_BLOCK, 1.2),
    LUST("lust", "Dục Vọng", "Giáp Nhung Yêu", "Mê hoặc", 0xC2185B, 0xFF8AD0,
            Particle.HEART, Particle.CHERRY_LEAVES, Material.PINK_CONCRETE, 1.0),
    PRIDE("pride", "Kiêu Hãnh", "Giáp Vương Giả", "Uy áp quân vương", 0x7B3FE4, 0xF3E9FF,
            Particle.END_ROD, Particle.ENCHANT, Material.AMETHYST_BLOCK, 1.1),
    /** Legacy-only: existing persisted Void suits still clean up safely; it is no longer obtainable. */
    VOID("void", "Hư Vô", "Giáp Tuyệt Vọng", "Hấp thụ hư không", 0x3A2A5E, 0x9B6BFF,
            Particle.REVERSE_PORTAL, Particle.SCULK_SOUL, Material.CRYING_OBSIDIAN, 1.3);

    private final String id;
    private final String display;
    private final String suitName;
    private final String perkName;
    private final int rgb1;
    private final int rgb2;
    private final Particle mainParticle;
    private final Particle accentParticle;
    private final Material debris;
    private final double tempo;

    Sin(String id, String display, String suitName, String perkName, int rgb1, int rgb2,
        Particle main, Particle accent, Material debris, double tempo) {
        this.id = id;
        this.display = display;
        this.suitName = suitName;
        this.perkName = perkName;
        this.rgb1 = rgb1;
        this.rgb2 = rgb2;
        this.mainParticle = main;
        this.accentParticle = accent;
        this.debris = debris;
        this.tempo = tempo;
    }

    public String id() { return id; }
    public String display() { return display; }
    public String suitName() { return suitName; }
    public String perkName() { return perkName; }
    public Color color1() { return Color.fromRGB(rgb1); }
    public Color color2() { return Color.fromRGB(rgb2); }
    public String hex1() { return String.format("#%06X", rgb1); }
    public String hex2() { return String.format("#%06X", rgb2); }
    public Particle mainParticle() { return mainParticle; }
    public Particle accentParticle() { return accentParticle; }
    public Material debris() { return debris; }
    public double tempo() { return tempo * (this == VOID ? 1.0 : 1.2); }

    private static final List<Sin> SELECTABLE = Arrays.stream(values()).filter(s -> s != VOID).toList();
    private static final List<String> IDS = SELECTABLE.stream().map(Sin::id).toList();
    public static List<Sin> selectableValues() { return SELECTABLE; }
    public static List<String> ids() { return IDS; }

    public static Optional<Sin> byId(String s) {
        if (s == null) return Optional.empty();
        String k = s.toLowerCase(Locale.ROOT);
        return SELECTABLE.stream().filter(sin -> sin.id.equals(k)).findFirst();
    }
}
