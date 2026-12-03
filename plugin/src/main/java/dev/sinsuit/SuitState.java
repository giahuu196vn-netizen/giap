package dev.sinsuit;

import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** Trang thai runtime cua 1 nguoi choi dang henshin. Chi truy cap tren main thread. */
public final class SuitState {
    public final Sin sin;
    public final long startedAt = System.currentTimeMillis();

    /** true trong luc chay chuoi henshin (bat tu). */
    public volatile boolean transforming = true;
    /** true khi giap da duoc khoac. */
    public volatile boolean equipped = false;

    public ItemStack[] originalArmor;
    public BukkitTask sequenceTask;
    public long expiresAt = 0L;

    // ---- chung ----
    public int swarm = 0;
    public long skillReadyAt = 0L;
    public long invulnUntil = 0L;
    public long mirrorUntil = 0L;
    public Location auraLast;
    public long auraTick = 0L;

    // ---- Sloth ----
    public Location lastPos;
    public long idleSince = System.currentTimeMillis();
    public boolean sleeping = false;
    public long awakenUntil = 0L;
    public double awakenMult = 1.0;
    public long exhaustUntil = 0L;

    // ---- Wrath ----
    public int wrathStacks = 0;
    public long wrathLastHit = 0L;
    public long wrathLastGain = 0L;

    // ---- Void ----
    public double voidCharge = 0.0;

    public SuitState(Sin sin) {
        this.sin = sin;
    }

    public boolean isAwakened(long now) {
        return now < awakenUntil;
    }
}
