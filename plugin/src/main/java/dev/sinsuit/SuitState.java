package dev.sinsuit;

import java.util.UUID;
import org.bukkit.inventory.ItemStack;

public class SuitState {
    private final UUID playerId;
    private Sin activeSin;
    private boolean transforming;
    private boolean henshinActive;
    private ItemStack savedBelt;
    private int savedBeltSlot;
    private double wrathStacks;
    private long lastSkillTime;
    private double bonusDamageMultiplier = 1.0;
    private double bonusDefenseMultiplier = 1.0;

    public SuitState(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID getPlayerId() { return playerId; }
    public Sin getActiveSin() { return activeSin; }
    public void setActiveSin(Sin activeSin) { this.activeSin = activeSin; }
    public boolean isTransforming() { return transforming; }
    public void setTransforming(boolean transforming) { this.transforming = transforming; }
    public boolean isHenshinActive() { return henshinActive; }
    public void setHenshinActive(boolean henshinActive) { this.henshinActive = henshinActive; }
    public ItemStack getSavedBelt() { return savedBelt; }
    public void setSavedBelt(ItemStack savedBelt) { this.savedBelt = savedBelt; }
    public int getSavedBeltSlot() { return savedBeltSlot; }
    public void setSavedBeltSlot(int savedBeltSlot) { this.savedBeltSlot = savedBeltSlot; }
    public double getWrathStacks() { return wrathStacks; }
    public void setWrathStacks(double wrathStacks) { this.wrathStacks = wrathStacks; }
    public long getLastSkillTime() { return lastSkillTime; }
    public void setLastSkillTime(long lastSkillTime) { this.lastSkillTime = lastSkillTime; }
    public double getBonusDamageMultiplier() { return bonusDamageMultiplier; }
    public void setBonusDamageMultiplier(double bonusDamageMultiplier) { this.bonusDamageMultiplier = bonusDamageMultiplier; }
    public double getBonusDefenseMultiplier() { return bonusDefenseMultiplier; }
    public void setBonusDefenseMultiplier(double bonusDefenseMultiplier) { this.bonusDefenseMultiplier = bonusDefenseMultiplier; }
}
