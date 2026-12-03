package dev.sinsuit;

import org.bukkit.Color;
import org.bukkit.Particle;

public enum Sin {
    PRIDE("Kiêu Ngạo", Color.fromRGB(255, 215, 0), Color.fromRGB(255, 250, 200), Particle.END_ROD),
    WRATH("Phẫn Nộ", Color.fromRGB(220, 20, 60), Color.fromRGB(255, 90, 30), Particle.FLAME),
    GREED("Tham Lam", Color.fromRGB(255, 190, 0), Color.fromRGB(80, 255, 160), Particle.WAX_ON),
    ENVY("Đố Kỵ", Color.fromRGB(0, 230, 170), Color.fromRGB(120, 100, 255), Particle.SOUL_FIRE_FLAME),
    LUST("Dục Vọng", Color.fromRGB(255, 70, 160), Color.fromRGB(255, 170, 220), Particle.CHERRY_LEAVES),
    GLUTTONY("Tham Ăn", Color.fromRGB(150, 50, 220), Color.fromRGB(255, 120, 40), Particle.DRAGON_BREATH),
    SLOTH("Lười Biếng", Color.fromRGB(70, 140, 255), Color.fromRGB(170, 210, 255), Particle.SNOWFLAKE);

    private final String displayName;
    private final Color primaryColor;
    private final Color secondaryColor;
    private final Particle accentParticle;

    Sin(String displayName, Color primaryColor, Color secondaryColor, Particle accentParticle) {
        this.displayName = displayName;
        this.primaryColor = primaryColor;
        this.secondaryColor = secondaryColor;
        this.accentParticle = accentParticle;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Color getPrimaryColor() {
        return primaryColor;
    }

    public Color getSecondaryColor() {
        return secondaryColor;
    }

    public Particle getAccentParticle() {
        return accentParticle;
    }

    public static Sin fromId(String id) {
        if (id == null) return null;
        try {
            Sin sin = Sin.valueOf(id.trim().toUpperCase());
            return sin;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
