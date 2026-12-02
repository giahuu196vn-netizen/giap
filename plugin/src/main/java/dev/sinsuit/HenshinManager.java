package dev.sinsuit;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.advancement.Advancement;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vong doi Henshin: bat dau -> khoac giap -> tick duy tri -> giai bien.
 * Moi API Bukkit chi goi tren main thread; map dung ConcurrentHashMap de an toan khi doc tu noi khac.
 */
public final class HenshinManager {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final SinSuitPlugin plugin;
    private final Map<UUID, SuitState> states = new ConcurrentHashMap<>();
    private final Map<UUID, HenshinSequence> sequences = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
    private final NamespacedKey stashKey;
    private BukkitTask tickTask;

    /** Cac key attribute modifier do plugin quan ly (de go sach, ke ca sau crash). */
    private static final List<String> MOD_KEYS = List.of(
            "max_health", "armor", "toughness", "attack_damage", "attack_speed", "move_speed",
            "knockback_res", "safe_fall", "step_height", "jump_strength", "reach", "awaken_speed");

    public HenshinManager(SinSuitPlugin plugin) {
        this.plugin = plugin;
        this.stashKey = new NamespacedKey(plugin, "stashed_armor");
    }

    // ================================================================== truy van

    public SuitState state(Player p) { return states.get(p.getUniqueId()); }

    /** Dang mac giap (khong tinh luc dang chay chuoi). */
    public SuitState suit(Player p) {
        SuitState s = states.get(p.getUniqueId());
        return s != null && s.equipped ? s : null;
    }

    /** Dang trong chuoi henshin hoac da mac giap. */
    public boolean busy(Player p) { return states.containsKey(p.getUniqueId()); }

    public Iterable<Map.Entry<UUID, SuitState>> allStates() { return states.entrySet(); }

    // ================================================================== bat dau henshin

    /** @return null neu thanh cong, nguoc lai la ly do (da la thong diep hien cho nguoi choi). */
    public String tryStart(Player p, Sin sin, boolean force) {
        Settings s = plugin.settings();
        if (busy(p)) return "<red>Bạn đang biến hình rồi.";
        if (p.isDead()) return "<red>Không thể biến hình lúc này.";
        if (!force) {
            Settings.Henshin h = s.henshin();
            if (!h.worlds().isEmpty() && !h.worlds().contains(p.getWorld().getName()))
                return "<red>Thế giới này không cho phép Henshin.";
            if (p.isInsideVehicle()) return "<red>Hãy xuống phương tiện trước.";
            if (p.isGliding() && !h.allowGliding()) return "<red>Không thể biến hình khi đang lượn.";
            if (p.isSwimming()) return "<red>Không thể biến hình khi đang bơi.";
            long now = System.currentTimeMillis();
            Long until = cooldowns.get(p.getUniqueId());
            if (!s.debug() && until != null && now < until)
                return "<red>Hồi chiêu: <white>" + ((until - now) / 1000 + 1) + "s";
        }
        SuitState st = new SuitState(sin);
        states.put(p.getUniqueId(), st);
        HenshinSequence seq = new HenshinSequence(plugin, this, p, st);
        sequences.put(p.getUniqueId(), seq);
        seq.start();
        return null;
    }

    // ================================================================== khoac giap (goi tu phase 3)

    void equipSuit(Player p, SuitState st) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] original = inv.getArmorContents();
        st.originalArmor = original;
        stash(p, original);                       // luu vao PDC nguoi choi -> khoi phuc duoc sau crash
        inv.setArmorContents(plugin.items().fullSuit(st.sin));
        applyAttributes(p, st.sin);
        st.equipped = true;
        st.transforming = false;
        st.idleSince = System.currentTimeMillis();
        st.lastPos = p.getLocation().clone();
        Settings.Henshin h = plugin.settings().henshin();
        if (h.durationSec() > 0) st.expiresAt = System.currentTimeMillis() + h.durationSec() * 1000L;
        // don sach debuff (mau da duoc hoi day trong applyAttributes)
        for (PotionEffect pe : p.getActivePotionEffects()) {
            if (plugin.settings().debuffs().blocked().contains(pe.getType())) p.removePotionEffect(pe.getType());
        }
        p.setFireTicks(0);
        refreshHidden(p);
    }

    /** Goi khi chuoi ket thuc thanh cong. */
    void completeTransform(Player p, SuitState st) {
        sequences.remove(p.getUniqueId());
        st.sequenceTask = null;
        cooldowns.put(p.getUniqueId(), System.currentTimeMillis() + plugin.settings().henshin().cooldownSec() * 1000L);
        if (plugin.settings().henshin().grantAdvancement()) grantAdvancement(p);
        p.sendActionBar(MM.deserialize("<color:" + st.sin.hex2() + ">" + st.sin.suitName()
                + "</color> <gray>| <white>Shift+F</white> = tuyệt kỹ <gray>| <white>Shift+Chuột phải (Core)</white> = giải biến"));
    }

    private void grantAdvancement(Player p) {
        Advancement adv = Bukkit.getAdvancement(new NamespacedKey("sinsuit", "henshin"));
        if (adv == null) return;
        var progress = p.getAdvancementProgress(adv);
        for (String c : progress.getRemainingCriteria()) progress.awardCriteria(c);
    }

    // ================================================================== huy / giai bien

    /** Huy chuoi giua chung (thoat game, chet, lenh). Neu da khoac giap thi giai bien luon. */
    public void cancelTransform(Player p) {
        HenshinSequence seq = sequences.remove(p.getUniqueId());
        if (seq != null) seq.abort();
        SuitState st = states.get(p.getUniqueId());
        if (st != null && st.equipped) {
            revert(p, false);
        } else {
            states.remove(p.getUniqueId());
        }
    }

    /**
     * Giai bien: tra lai giap goc, go attribute, don hidden effect, huy moi tham chieu.
     * @param fx true = phat hieu ung (khi nguoi choi con song)
     */
    public void revert(Player p, boolean fx) {
        UUID id = p.getUniqueId();
        HenshinSequence seq = sequences.remove(id);
        if (seq != null) seq.abort();
        SuitState st = states.remove(id);
        if (st != null && st.sequenceTask != null) st.sequenceTask.cancel();

        removeAttributes(p);
        removeHidden(p);
        p.setGravity(true);
        p.setAbsorptionAmount(0);
        ItemStack[] original = st != null ? st.originalArmor : null;
        if (original == null) original = loadStash(p);
        if (original != null || hasSuitPieces(p)) {
            p.getInventory().setArmorContents(original != null ? original : new ItemStack[4]);
        }
        clearStash(p);
        clampHealth(p);
        if (fx && p.isOnline() && !p.isDead()) {
            var loc = p.getLocation().add(0, 1, 0);
            Sin sin = st != null ? st.sin : Sin.VOID;
            loc.getWorld().spawnParticle(Particle.DUST, loc, 60, 0.6, 0.9, 0.6, 0, Fx.dust(sin.color1(), 1.6f));
            loc.getWorld().spawnParticle(Particle.END_ROD, loc, 20, 0.5, 0.8, 0.5, 0.1);
            loc.getWorld().playSound(loc, Sound.BLOCK_BEACON_DEACTIVATE, 1.2f, 0.8f);
            p.sendActionBar(Component.text("Đã giải biến."));
        }
    }

    /** Chet: tra giap goc vao drops (hoac vao kho neu keepInventory) roi don state. */
    public void handleDeath(Player p, List<ItemStack> drops, boolean keepInventory) {
        SuitState st = states.get(p.getUniqueId());
        if (st == null) return;
        ItemStack[] original = st.originalArmor != null ? st.originalArmor : loadStash(p);
        drops.removeIf(it -> plugin.items().isArmor(it));
        if (original != null) {
            if (keepInventory) {
                p.getInventory().setArmorContents(original);
            } else {
                for (ItemStack it : original) if (it != null && !it.getType().isAir()) drops.add(it);
            }
        }
        clearStash(p);
        HenshinSequence seq = sequences.remove(p.getUniqueId());
        if (seq != null) seq.abort();
        states.remove(p.getUniqueId());
        removeAttributes(p);
        removeHidden(p);
        p.setGravity(true);
    }

    /** Khi plugin tat: go giap moi nguoi, huy task. */
    public void shutdown() {
        if (tickTask != null) tickTask.cancel();
        for (Player p : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            if (states.containsKey(p.getUniqueId())) revert(p, false);
        }
        states.clear();
        sequences.clear();
    }

    /** Dong bo lai attribute sau /sinsuit reload. */
    public void reapplyAll() {
        for (var e : states.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && e.getValue().equipped) applyAttributes(p, e.getValue().sin);
        }
    }

    // ================================================================== join / don rac

    /** Nguoi choi vao lai: go attribute/giap "mo coi" (sau crash hoac tat server luc dang bien). */
    public void onJoin(Player p) {
        if (states.containsKey(p.getUniqueId())) return;
        removeAttributes(p);
        removeHidden(p);
        ItemStack[] stash = loadStash(p);
        PlayerInventory inv = p.getInventory();
        if (stash != null) {
            inv.setArmorContents(stash);
            clearStash(p);
        } else if (hasSuitPieces(p)) {
            ItemStack[] armor = inv.getArmorContents();
            for (int i = 0; i < armor.length; i++) if (plugin.items().isArmor(armor[i])) armor[i] = null;
            inv.setArmorContents(armor);
        }
        // go ban sao giap con sot trong kho
        ItemStack[] contents = inv.getStorageContents();
        for (int i = 0; i < contents.length; i++) if (plugin.items().isArmor(contents[i])) contents[i] = null;
        inv.setStorageContents(contents);
        clampHealth(p);
        p.setGravity(true);
    }

    private boolean hasSuitPieces(Player p) {
        for (ItemStack it : p.getInventory().getArmorContents()) if (plugin.items().isArmor(it)) return true;
        return false;
    }

    // ================================================================== stash giap goc (PDC)

    private void stash(Player p, ItemStack[] armor) {
        ItemStack[] safe = new ItemStack[armor.length];
        for (int i = 0; i < armor.length; i++) safe[i] = armor[i] == null ? new ItemStack(Material.AIR) : armor[i];
        p.getPersistentDataContainer().set(stashKey, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(safe));
    }

    private ItemStack[] loadStash(Player p) {
        byte[] data = p.getPersistentDataContainer().get(stashKey, PersistentDataType.BYTE_ARRAY);
        if (data == null) return null;
        try {
            return ItemStack.deserializeItemsFromBytes(data);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Khong doc duoc stash giap cua " + p.getName() + ": " + e.getMessage());
            return null;
        }
    }

    private void clearStash(Player p) {
        p.getPersistentDataContainer().remove(stashKey);
    }

    // ================================================================== attribute

    void applyAttributes(Player p, Sin sin) {
        SinStats s = plugin.settings().stats().get(sin);
        mod(p, Attribute.MAX_HEALTH, "max_health", s.health(), AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.ARMOR, "armor", s.armor(), AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.ARMOR_TOUGHNESS, "toughness", s.toughness(), AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.ATTACK_DAMAGE, "attack_damage", s.attackDamage(), AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.ATTACK_SPEED, "attack_speed", s.attackSpeed(), AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.MOVEMENT_SPEED, "move_speed", s.moveSpeed(), AttributeModifier.Operation.ADD_SCALAR);
        mod(p, Attribute.KNOCKBACK_RESISTANCE, "knockback_res", s.knockbackResistance(), AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.SAFE_FALL_DISTANCE, "safe_fall", 12, AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.STEP_HEIGHT, "step_height", 0.4, AttributeModifier.Operation.ADD_NUMBER);
        mod(p, Attribute.JUMP_STRENGTH, "jump_strength", 0.25, AttributeModifier.Operation.ADD_SCALAR);
        mod(p, Attribute.ENTITY_INTERACTION_RANGE, "reach", 1.0, AttributeModifier.Operation.ADD_NUMBER);
        // dong bo mau day (max health vua tang)
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh != null) p.setHealth(mh.getValue());
    }

    /** Them/doi modifier tam (vd. toc do thuc tinh cua Sloth). */
    public void setTempModifier(Player p, Attribute attr, String key, double amount, AttributeModifier.Operation op) {
        mod(p, attr, key, amount, op);
    }

    public void removeTempModifier(Player p, Attribute attr, String key) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst != null) inst.removeModifier(new NamespacedKey(plugin, key));
    }

    private void mod(Player p, Attribute attr, String key, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        NamespacedKey nk = new NamespacedKey(plugin, key);
        inst.removeModifier(nk);
        if (amount == 0) return;
        inst.addModifier(new AttributeModifier(nk, amount, op, EquipmentSlotGroup.ANY));
    }

    private void removeAttributes(Player p) {
        Attribute[] attrs = {Attribute.MAX_HEALTH, Attribute.ARMOR, Attribute.ARMOR_TOUGHNESS, Attribute.ATTACK_DAMAGE,
                Attribute.ATTACK_SPEED, Attribute.MOVEMENT_SPEED, Attribute.KNOCKBACK_RESISTANCE,
                Attribute.SAFE_FALL_DISTANCE, Attribute.STEP_HEIGHT, Attribute.JUMP_STRENGTH,
                Attribute.ENTITY_INTERACTION_RANGE};
        for (Attribute a : attrs) {
            AttributeInstance inst = p.getAttribute(a);
            if (inst == null) continue;
            for (String k : MOD_KEYS) inst.removeModifier(new NamespacedKey(plugin, k));
        }
    }

    private void clampHealth(Player p) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh != null && p.getHealth() > mh.getValue()) p.setHealth(mh.getValue());
    }

    // ================================================================== hidden effect (khong rac HUD)

    private void refreshHidden(Player p) {
        Settings.Hidden h = plugin.settings().hidden();
        if (h.nightVision()) hidden(p, PotionEffectType.NIGHT_VISION);
        if (h.fireResistance()) hidden(p, PotionEffectType.FIRE_RESISTANCE);
        if (h.waterBreathing()) hidden(p, PotionEffectType.WATER_BREATHING);
    }

    /** ambient=true, particles=false, icon=false => khong icon, khong hat, khong rung man hinh. */
    private void hidden(Player p, PotionEffectType type) {
        PotionEffect cur = p.getPotionEffect(type);
        if (cur == null || cur.getDuration() < 300) {
            p.addPotionEffect(new PotionEffect(type, 900, 0, true, false, false));
        }
    }

    private void removeHidden(Player p) {
        p.removePotionEffect(PotionEffectType.NIGHT_VISION);
        p.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
        p.removePotionEffect(PotionEffectType.WATER_BREATHING);
    }

    // ================================================================== tick duy tri (1 task toan cuc)

    public void startTicker() {
        int interval = plugin.settings().debuffs().intervalTicks();
        if (tickTask != null) tickTask.cancel();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    private void tick() {
        if (states.isEmpty()) return;
        Settings s = plugin.settings();
        long now = System.currentTimeMillis();
        double dt = s.debuffs().intervalTicks() / 20.0;
        List<Player> expired = new ArrayList<>();
        List<UUID> gone = new ArrayList<>();

        for (var e : states.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            SuitState st = e.getValue();
            if (p == null || !p.isOnline()) { gone.add(e.getKey()); continue; }
            if (!st.equipped || p.isDead()) continue;
            if (st.expiresAt > 0 && now >= st.expiresAt) { expired.add(p); continue; }

            // 1) don debuff (backup cho EntityPotionEffectEvent)
            for (PotionEffect pe : p.getActivePotionEffects()) {
                if (s.debuffs().blocked().contains(pe.getType())) p.removePotionEffect(pe.getType());
            }
            if (p.getFireTicks() > 0) p.setFireTicks(0);
            refreshHidden(p);
            if (s.hidden().fullFood()) { p.setFoodLevel(20); p.setSaturation(20f); }

            // 2) hoi mau nen
            SinStats stats = s.stats().get(st.sin);
            double regen = stats.regenPerSecond() * dt * (st.sleeping ? 2.0 : 1.0);
            AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
            if (regen > 0 && mh != null && p.getHealth() < mh.getValue()) {
                p.setHealth(Math.min(mh.getValue(), p.getHealth() + regen));
            }

            // 3) dem ke dich quanh nguoi (cache cho giam sat thuong bay dan)
            st.swarm = countEnemies(p, s.combat().swarmRadius());

            // 4) co che rieng
            plugin.skills().tickPassive(p, st, now);
        }
        for (UUID id : gone) {
            SuitState st = states.get(id);
            if (st != null && st.sequenceTask != null) st.sequenceTask.cancel();
            states.remove(id);
            sequences.remove(id);
        }
        for (Player p : expired) revert(p, true);
    }

    public static int countEnemies(Player p, double radius) {
        int n = 0;
        for (Entity en : p.getNearbyEntities(radius, radius, radius)) {
            if (en instanceof Enemy && !en.isDead()) n++;
        }
        return n;
    }
}
