package dev.sinsuit;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PiglinAbstract;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mot tran danh boss: xay san -> trieu hoi -> chien dau (3 phase) -> ket thuc -> phuc hoi dia hinh.
 * Chay bang DUNG 1 task lap 1 tick, tu huy khi xong.
 */
final class BossFight implements Runnable {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    enum Stage { BUILD, SUMMON, FIGHT, WAIT, RESTORE, DONE }

    final SinSuitPlugin plugin;
    final BossManager mgr;
    final UUID id = UUID.randomUUID();
    final Sin sin;
    final BossDef def;
    final ArenaLayout layout;
    final ArenaSnapshot snap;
    final World world;
    final Set<UUID> participants = new HashSet<>();
    final Set<UUID> minions = new HashSet<>();

    Stage stage = Stage.BUILD;
    private int idx = 0;
    private int t = 0;
    private int timer = 0;
    private boolean victory = false;

    LivingEntity boss;
    private BossBar bar;
    private double divisor = 1.0;
    private double maxPhysHp = 1.0;
    private long invulnUntil = 0L;
    long mirrorUntil = 0L;
    private int cd = 100;
    private int phase = 1;
    private double dmgMult = 1.0;
    private final long startedAt = System.currentTimeMillis();
    private BukkitTask task;

    BossFight(SinSuitPlugin plugin, BossManager mgr, Sin sin, ArenaLayout layout, ArenaSnapshot snap, Set<UUID> players) {
        this.plugin = plugin;
        this.mgr = mgr;
        this.sin = sin;
        this.def = BossDef.of(sin);
        this.layout = layout;
        this.snap = snap;
        this.world = layout.world;
        this.participants.addAll(players);
    }

    // ================================================================== khoi dong

    void begin() {
        Settings.Boss cfg = plugin.settings().boss();
        for (int cx = (layout.cx - layout.r) >> 4; cx <= (layout.cx + layout.r) >> 4; cx++)
            for (int cz = (layout.cz - layout.r) >> 4; cz <= (layout.cz + layout.r) >> 4; cz++)
                world.addPluginChunkTicket(cx, cz, plugin);

        // dua nguoi tham gia ve tam, tran quanh; nguoi ngoai cuoc dang trong khu vuc bi day ra
        List<Player> ps = players();
        for (int i = 0; i < ps.size(); i++) {
            double a = 2 * Math.PI * i / Math.max(1, ps.size());
            Location l = layout.top().add(Math.cos(a) * 2.0, 0, Math.sin(a) * 2.0);
            l.setYaw((float) Math.toDegrees(a) + 90f);
            ps.get(i).teleport(l);
        }
        for (Player p : world.getPlayers()) {
            if (!participants.contains(p.getUniqueId()) && layout.contains(p.getLocation())) pushOut(p);
        }
        Title title = Title.title(
                MM.deserialize("<gradient:" + sin.hex1() + ":" + sin.hex2() + "><bold>KHIÊU CHIẾN</bold></gradient>"),
                MM.deserialize("<color:" + sin.hex2() + ">" + def.name()),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(500)));
        for (Player p : ps) {
            p.showTitle(title);
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 0.6f);
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this, 1L, 1L);
    }

    private void pushOut(Player p) {
        double dx = p.getX() - (layout.cx + 0.5), dz = p.getZ() - (layout.cz + 0.5);
        double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        double x = layout.cx + 0.5 + dx / len * (layout.r + 4), z = layout.cz + 0.5 + dz / len * (layout.r + 4);
        int y = world.getHighestBlockYAt((int) x, (int) z) + 1;
        p.teleport(new Location(world, x, y, z));
        p.sendMessage(MM.deserialize("<red>Đấu trường đang được dựng ở đây."));
    }

    // ================================================================== vong lap

    @Override
    public void run() {
        t++;
        try {
            switch (stage) {
                case BUILD -> tickBuild();
                case SUMMON -> tickSummon();
                case FIGHT -> { if (t % 5 == 0) tickFight(); }
                case WAIT -> tickWait();
                case RESTORE -> tickRestore();
                case DONE -> { }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Boss fight loi, tien hanh phuc hoi san: " + ex);
            ex.printStackTrace();
            if (stage != Stage.RESTORE && stage != Stage.DONE) {
                killEntities();
                toWait(false, 20, "Có lỗi xảy ra.");
            }
        }
    }

    private void tickBuild() {
        int end = Math.min(layout.count, idx + plugin.settings().boss().buildPerTick());
        for (; idx < end; idx++) {
            var m = layout.target(idx, snap.get(idx), def.theme());
            if (m != null) world.getBlockAt(layout.xs[idx], layout.ys[idx], layout.zs[idx]).setBlockData(m.createBlockData(), false);
        }
        if (t % 4 == 0) {
            world.spawnParticle(Particle.DUST, layout.top().add(0, 1, 0), 30, layout.r * 0.5, 1.5, layout.r * 0.5, 0, Fx.dust(sin.color1(), 2f));
            world.playSound(layout.top(), Sound.BLOCK_STONE_PLACE, 2f, 0.6f);
        }
        if (idx >= layout.count) {
            stage = Stage.SUMMON;
            timer = plugin.settings().boss().summonDelayTicks();
            world.playSound(layout.top(), Sound.BLOCK_END_PORTAL_SPAWN, 2f, 0.7f);
        }
    }

    private void tickSummon() {
        Location c = layout.top();
        Fx.Budget b = new Fx.Budget(120);
        double prog = 1.0 - (double) timer / Math.max(1, plugin.settings().boss().summonDelayTicks());
        Fx.ring(world, c.clone().add(0, 0.1, 0), 7 * (1 - prog) + 1, 40, t * 0.2, sin.color1(), 1.8f, b);
        Fx.ring(world, c.clone().add(0, 0.1, 0), 3 * (1 - prog) + 0.5, 20, -t * 0.3, sin.color2(), 1.4f, b);
        world.spawnParticle(sin.mainParticle(), c.clone().add(0, 1, 0), 4, 1.5, 1.5, 1.5, 0.02);
        if (timer % 20 == 0) world.playSound(c, Sound.ENTITY_WARDEN_HEARTBEAT, 2f, (float) (0.5 + prog));
        if (--timer <= 0) spawnBoss();
    }

    // ================================================================== trieu hoi boss

    private void spawnBoss() {
        Settings.BossStats bs = plugin.settings().bossStats().get(sin);
        Location sp = layout.top().add(0, 0.2, 0);
        world.strikeLightningEffect(sp);
        world.playSound(sp, Sound.ENTITY_ENDER_DRAGON_GROWL, 3f, 0.6f);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, sp, 2, 1, 0.5, 1, 0);

        boss = (LivingEntity) world.spawnEntity(sp, def.type());
        boss.customName(MM.deserialize("<gradient:" + sin.hex1() + ":" + sin.hex2() + "><bold>" + def.name() + "</bold></gradient>"));
        boss.setCustomNameVisible(true);
        boss.setRemoveWhenFarAway(false);
        boss.setCanPickupItems(false);
        boss.getPersistentDataContainer().set(mgr.bossKey(), PersistentDataType.STRING, id.toString());
        if (boss instanceof PiglinAbstract pa) pa.setImmuneToZombification(true);
        if (boss instanceof Hoglin hg) hg.setImmuneToZombification(true);

        double real = Math.min(1024.0, bs.health());
        divisor = Math.max(1.0, bs.health() / 1024.0);
        base(boss, Attribute.MAX_HEALTH, real);
        boss.setHealth(real);
        maxPhysHp = real;
        base(boss, Attribute.ARMOR, bs.armor());
        base(boss, Attribute.KNOCKBACK_RESISTANCE, 1.0);
        base(boss, Attribute.FOLLOW_RANGE, 64);
        base(boss, Attribute.SCALE, bs.scale());
        AttributeInstance ms = boss.getAttribute(Attribute.MOVEMENT_SPEED);
        if (ms != null) ms.setBaseValue(ms.getBaseValue() * bs.speed());
        base(boss, Attribute.ATTACK_DAMAGE, bs.damage());
        if (sin == Sin.WRATH) boss.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, true, false, false));

        bar = BossBar.bossBar(boss.customName(), 1f, barColor(), BossBar.Overlay.NOTCHED_10);
        for (Player p : players()) p.showBossBar(bar);
        stage = Stage.FIGHT;
        cd = 80;
    }

    private BossBar.Color barColor() {
        return switch (sin) {
            case SLOTH -> BossBar.Color.WHITE;
            case GREED, GLUTTONY -> BossBar.Color.YELLOW;
            case WRATH -> BossBar.Color.RED;
            case ENVY -> BossBar.Color.GREEN;
            case LUST -> BossBar.Color.PINK;
            case PRIDE, VOID -> BossBar.Color.PURPLE;
        };
    }

    private static void base(LivingEntity e, Attribute a, double v) {
        AttributeInstance ai = e.getAttribute(a);
        if (ai != null) ai.setBaseValue(v);
    }

    // ================================================================== chien dau

    private void tickFight() {
        Settings.Boss cfg = plugin.settings().boss();
        List<Player> ps = alive();
        if (boss == null || !boss.isValid()) { fail("Boss biến mất."); return; }
        if (ps.isEmpty()) { fail("Tất cả đã gục ngã."); return; }
        if (System.currentTimeMillis() - startedAt > cfg.timeLimitSec() * 1000L) { fail("Hết giờ."); return; }

        // giu ranh gioi
        Location bl = boss.getLocation();
        if (!layout.contains(bl) || horiz(bl) > layout.r - 2) boss.teleport(layout.top());
        for (Player p : ps) {
            if (horiz(p.getLocation()) > layout.r - 1 || p.getY() > layout.cy + layout.h - 2) {
                Location in = layout.top().add((ThreadLocalRandom.current().nextDouble() - 0.5) * 4, 0, (ThreadLocalRandom.current().nextDouble() - 0.5) * 4);
                p.teleport(in);
            }
        }
        // thanh mau + phase
        double frac = Math.max(0, Math.min(1, boss.getHealth() / maxPhysHp));
        bar.progress((float) frac);
        updatePhase(frac);

        // nham muc tieu
        if (boss instanceof Mob m && (m.getTarget() == null || m.getTarget().isDead())) m.setTarget(ps.get(ThreadLocalRandom.current().nextInt(ps.size())));

        for (Iterator<UUID> it = minions.iterator(); it.hasNext();) {
            Entity e = Bukkit.getEntity(it.next());
            if (e == null || !e.isValid()) it.remove();
        }
        world.spawnParticle(sin.mainParticle(), boss.getLocation().add(0, 1.5, 0), 2, 0.6, 0.8, 0.6, 0.01);

        cd -= 5;
        if (cd <= 0 && System.currentTimeMillis() >= invulnUntil) useAbility(ps);
    }

    private void updatePhase(double frac) {
        int np = frac < 0.30 ? 3 : (frac < 0.60 ? 2 : 1);
        if (np <= phase) return;
        phase = np;
        for (Player p : players()) {
            p.showTitle(Title.title(Component.empty(),
                    MM.deserialize(np == 3 ? "<red><bold>CUỒNG NỘ!</bold></red>" : "<color:" + sin.hex2() + "><bold>PHASE 2</bold>"),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(300))));
            p.playSound(p.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1.2f, 0.7f);
        }
        world.strikeLightningEffect(boss.getLocation());
        if (np == 3) {
            dmgMult = 1.25;
            AttributeInstance ms = boss.getAttribute(Attribute.MOVEMENT_SPEED);
            if (ms != null) ms.setBaseValue(ms.getBaseValue() * 1.2);
        }
        summon(true);
    }

    // ================================================================== ky nang

    private void useAbility(List<Player> ps) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Settings.Boss cfg = plugin.settings().boss();
        double factor = phase == 1 ? 1.0 : (phase == 2 ? 0.75 : 0.55);
        cd = (int) (cfg.abilityCooldownSec() * 20 * factor);
        int roll = r.nextInt(100);
        if (roll < 18) shockwave();
        else if (roll < 30 && minions.size() < cfg.minionCap()) summon(false);
        else signature(ps);
    }

    private void signature(List<Player> ps) {
        switch (sin) {
            case SLOTH -> sloth();
            case GREED -> greed(ps);
            case WRATH -> wrath();
            case ENVY -> envy();
            case GLUTTONY -> gluttony(ps);
            case LUST -> lust(ps);
            case PRIDE -> pride(ps);
            case VOID -> voidStrike(ps);
        }
    }

    /** Chay 1 tac vu sau n tick, chi khi tran dau van dang dien ra. */
    private void later(int ticks, Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (stage == Stage.FIGHT && boss != null && boss.isValid()) r.run();
        }, ticks);
    }

    private void hurt(Player p, double mult) {
        if (p.isDead()) return;
        p.damage(plugin.settings().bossStats().get(sin).damage() * dmgMult * mult, boss);
    }

    private void knockFrom(Location from, Player p, double power, double up) {
        Vector v = p.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (v.lengthSquared() < 1e-4) v = Fx.randomUnit().setY(0);
        p.setVelocity(v.normalize().multiply(power).setY(up));
    }

    private void healBoss(double pctOfMax) {
        if (boss == null) return;
        boss.setHealth(Math.min(maxPhysHp, boss.getHealth() + maxPhysHp * pctOfMax));
    }

    private void telegraph(Location c, double radius, int ticks) {
        for (int i = 0; i <= ticks; i += 5) {
            int k = i;
            later(i, () -> {
                Fx.Budget b = new Fx.Budget(60);
                Fx.ring(world, c.clone().add(0, 0.15, 0), radius, 28, k * 0.2, sin.color1(), 1.6f, b);
                if (k == 0) world.playSound(c, Sound.BLOCK_NOTE_BLOCK_BASS, 2f, 0.6f);
            });
        }
    }

    // ---- chung ----

    private void shockwave() {
        Location c = boss.getLocation();
        telegraph(c, 7, 20);
        later(22, () -> {
            Location l = boss.getLocation();
            world.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.7f);
            world.spawnParticle(Particle.EXPLOSION_EMITTER, l, 1);
            for (Player p : alive()) if (p.getLocation().distance(l) <= 7.5) { hurt(p, 1.0); knockFrom(l, p, 1.6, 0.5); }
        });
    }

    private void summon(boolean force) {
        Settings.Boss cfg = plugin.settings().boss();
        int room = cfg.minionCap() - minions.size();
        if (room <= 0 && !force) return;
        int n = Math.min(Math.max(1, room), 2 + phase);
        for (int i = 0; i < n; i++) {
            double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            Location l = boss.getLocation().add(Math.cos(a) * 3, 0.2, Math.sin(a) * 3);
            Entity e = world.spawnEntity(l, def.minion());
            if (!(e instanceof LivingEntity le)) { e.remove(); continue; }
            le.setRemoveWhenFarAway(false);
            le.getPersistentDataContainer().set(mgr.bossKey(), PersistentDataType.STRING, id.toString());
            le.getPersistentDataContainer().set(mgr.minionKey(), PersistentDataType.BYTE, (byte) 1);
            if (le instanceof PiglinAbstract pa) pa.setImmuneToZombification(true);
            base(le, Attribute.MAX_HEALTH, 50);
            le.setHealth(50);
            List<Player> ps = alive();
            if (le instanceof Mob m && !ps.isEmpty()) m.setTarget(ps.get(ThreadLocalRandom.current().nextInt(ps.size())));
            minions.add(le.getUniqueId());
            world.spawnParticle(sin.mainParticle(), l.add(0, 1, 0), 15, 0.4, 0.6, 0.4, 0.05);
        }
        world.playSound(boss.getLocation(), Sound.ENTITY_EVOKER_PREPARE_SUMMON, 2f, 0.7f);
    }

    // ---- rieng tung Dai Toi ----

    /** Ngu say: bat tu 5s, hoi mau, roi thuc tinh gay song xung kich lon. */
    private void sloth() {
        invulnUntil = System.currentTimeMillis() + 5000;
        cd = 140;
        healBoss(0.04);
        boss.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 10, true, false, false));
        for (int i = 0; i < 5; i++) {
            later(i * 20, () -> {
                world.spawnParticle(Particle.ASH, boss.getLocation().add(0, 3, 0), 12, 1, 0.3, 1, 0);
                world.playSound(boss.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, 0.4f);
            });
        }
        later(100, () -> {
            boss.removePotionEffect(PotionEffectType.SLOWNESS);
            Location l = boss.getLocation();
            world.strikeLightningEffect(l);
            world.playSound(l, Sound.ENTITY_WARDEN_SONIC_BOOM, 3f, 0.6f);
            world.spawnParticle(Particle.SONIC_BOOM, l.clone().add(0, 1.5, 0), 1);
            for (Player p : alive()) if (p.getLocation().distance(l) <= 11) { hurt(p, 1.6); knockFrom(l, p, 2.2, 0.7); }
        });
    }

    /** Mua vang: danh dau vi tri nguoi choi, dap xuong gay dame va hut cap XP de hoi mau. */
    private void greed(List<Player> ps) {
        int n = Math.min(ps.size() + 1, 4);
        for (int i = 0; i < n; i++) {
            Location c = ps.get(i % ps.size()).getLocation().clone();
            c.setY(layout.cy + 1);
            telegraph(c, 3, 30);
            later(32, () -> {
                world.playSound(c, Sound.BLOCK_ANVIL_LAND, 2f, 0.6f);
                world.spawnParticle(Particle.ITEM, c.clone().add(0, 1, 0), 40, 1.5, 1.0, 1.5, 0.1, new org.bukkit.inventory.ItemStack(org.bukkit.Material.GOLD_INGOT));
                for (Player p : alive()) if (p.getLocation().distance(c) <= 3.2) {
                    hurt(p, 1.3);
                    if (p.getLevel() >= 2) { p.giveExpLevels(-2); healBoss(0.02); }
                }
            });
        }
    }

    /** Tru lua: nhieu cot lua ngau nhien trong san. */
    private void wrath() {
        for (int i = 0; i < 6; i++) {
            double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            double d = ThreadLocalRandom.current().nextDouble(2, layout.r - 3);
            Location c = layout.top().add(Math.cos(a) * d, 0, Math.sin(a) * d);
            telegraph(c, 2.5, 30);
            later(32, () -> {
                world.playSound(c, Sound.ENTITY_BLAZE_SHOOT, 2f, 0.5f);
                world.spawnParticle(Particle.FLAME, c.clone().add(0, 2, 0), 80, 0.5, 2.5, 0.5, 0.05);
                world.spawnParticle(Particle.LAVA, c.clone().add(0, 1, 0), 15, 1, 1, 1, 0);
                for (Player p : alive()) if (p.getLocation().distance(c) <= 2.7) { hurt(p, 1.4); p.setFireTicks(80); }
            });
        }
    }

    /** Guong phan chieu 5s: boss it bi thuong va doi nguoc sat thuong len ke danh. */
    private void envy() {
        mirrorUntil = System.currentTimeMillis() + 5000;
        world.playSound(boss.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 2f, 1.5f);
        for (int i = 0; i < 10; i++) {
            later(i * 10, () -> {
                Fx.Budget b = new Fx.Budget(60);
                Fx.ring(world, boss.getLocation().add(0, 1.2, 0), 1.8, 24, 0, sin.color2(), 1.5f, b);
                world.spawnParticle(Particle.ENCHANTED_HIT, boss.getLocation().add(0, 1.5, 0), 12, 0.8, 1, 0.8, 0.2);
            });
        }
    }

    /** Nuot chung: hut nguoi choi vao, cap xuong, hoi mau theo so nan nhan. */
    private void gluttony(List<Player> ps) {
        telegraph(boss.getLocation(), 5, 25);
        for (int i = 0; i < 4; i++) {
            later(i * 6, () -> {
                Location l = boss.getLocation();
                for (Player p : alive()) {
                    Vector v = l.toVector().subtract(p.getLocation().toVector()).setY(0);
                    if (v.lengthSquared() > 4) p.setVelocity(v.normalize().multiply(0.9).setY(0.2));
                }
                world.playSound(l, Sound.ENTITY_GENERIC_EAT, 2f, 0.5f);
            });
        }
        later(26, () -> {
            Location l = boss.getLocation();
            world.playSound(l, Sound.ENTITY_WARDEN_ROAR, 2f, 1.3f);
            world.spawnParticle(Particle.DRIPPING_HONEY, l.clone().add(0, 2, 0), 40, 2, 1, 2, 0);
            for (Player p : alive()) if (p.getLocation().distance(l) <= 5) { hurt(p, 1.3); healBoss(0.03); }
        });
    }

    /** Me hoac: keo nguoi choi lai gan, sau do bung dame hinh tim. */
    private void lust(List<Player> ps) {
        telegraph(boss.getLocation(), 6, 25);
        for (int i = 0; i < 5; i++) {
            later(i * 5, () -> {
                Location l = boss.getLocation();
                world.spawnParticle(Particle.HEART, l.clone().add(0, 2.5, 0), 10, 2, 1, 2, 0);
                for (Player p : alive()) {
                    Vector v = l.toVector().subtract(p.getLocation().toVector()).setY(0);
                    if (v.lengthSquared() > 9) p.setVelocity(v.normalize().multiply(0.8).setY(0.15));
                }
            });
        }
        later(27, () -> {
            Location l = boss.getLocation();
            world.playSound(l, Sound.ENTITY_ALLAY_DEATH, 2f, 0.5f);
            world.spawnParticle(Particle.CHERRY_LEAVES, l.clone().add(0, 2, 0), 80, 3, 1.5, 3, 0);
            for (Player p : alive()) if (p.getLocation().distance(l) <= 6) { hurt(p, 1.2); knockFrom(l, p, 1.4, 0.4); }
        });
    }

    /** Phan xu: sam sét giang xuong dau tung nguoi choi sau khi bao hieu. */
    private void pride(List<Player> ps) {
        for (Player target : ps) {
            Location c = target.getLocation().clone();
            c.setY(layout.cy + 1);
            telegraph(c, 2.5, 25);
            later(27, () -> {
                world.strikeLightningEffect(c);
                world.spawnParticle(Particle.END_ROD, c.clone().add(0, 3, 0), 40, 0.3, 3, 0.3, 0.02);
                for (Player p : alive()) if (p.getLocation().distance(c) <= 2.7) hurt(p, 1.6);
            });
        }
    }

    /** Hu vo giang: dich chuyen ra sau luc nguoi choi roi dap xuong. */
    private void voidStrike(List<Player> ps) {
        Player t = ps.get(ThreadLocalRandom.current().nextInt(ps.size()));
        Location from = boss.getLocation();
        Vector back = t.getLocation().getDirection().setY(0);
        if (back.lengthSquared() < 1e-4) back = new Vector(0, 0, 1);
        Location dest = t.getLocation().subtract(back.normalize().multiply(2.5));
        dest.setY(layout.cy + 1);
        world.spawnParticle(Particle.REVERSE_PORTAL, from.clone().add(0, 1, 0), 60, 0.5, 1, 0.5, 0.6);
        boss.teleport(dest);
        world.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 2f, 0.5f);
        telegraph(dest, 4, 10);
        later(12, () -> {
            Location l = boss.getLocation();
            world.playSound(l, Sound.ENTITY_WARDEN_SONIC_BOOM, 2f, 1.4f);
            world.spawnParticle(Particle.SCULK_SOUL, l.clone().add(0, 1, 0), 40, 1.5, 1, 1.5, 0.05);
            for (Player p : alive()) if (p.getLocation().distance(l) <= 4.2) { hurt(p, 1.5); knockFrom(l, p, 1.5, 0.5); }
        });
    }

    // ================================================================== su kien tu listener

    /** Goi tu EntityDamageEvent cua boss. */
    void onBossDamaged(EntityDamageEvent e) {
        if (stage != Stage.FIGHT || System.currentTimeMillis() < invulnUntil) {
            e.setCancelled(true);
            return;
        }
        double dmg = e.getDamage();
        if (System.currentTimeMillis() < mirrorUntil) {
            if (e instanceof EntityDamageByEntityEvent be) {
                Player p = be.getDamager() instanceof Player pl ? pl
                        : (be.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player pl2 ? pl2 : null);
                if (p != null) p.damage(Math.min(40, dmg * 0.4), boss);
            }
            dmg *= 0.3;
        }
        e.setDamage(dmg / divisor);
    }

    void onBossDeath() {
        if (stage != Stage.FIGHT) return;
        Settings.Boss cfg = plugin.settings().boss();
        Location l = boss.getLocation();
        killMinions();
        List<Player> ps = players();
        for (Player p : ps) {
            p.giveExp(cfg.rewardXp() / Math.max(1, ps.size()));
            p.showTitle(Title.title(MM.deserialize("<gradient:#ffd36b:#ff6a1f><bold>CHIẾN THẮNG!</bold></gradient>"),
                    MM.deserialize("<gray>Bạn đã đánh bại <color:" + sin.hex2() + ">" + def.name()),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(3000), Duration.ofMillis(800))));
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 1f);
        }
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1.5, 0), 120, 1.5, 1.5, 1.5, 0.5);
        rollLoot(l, cfg);
        toWait(true, cfg.restoreDelaySec() * 20, null);
    }

    /**
     * Loot ngau nhien (bang trong-so o config). Core chi la ngoc hiem: ti le rieng (mac dinh 1%).
     * Belt va Sigil KHONG roi tu boss - chi cap bang lenh /sinsuit give.
     */
    private void rollLoot(Location l, Settings.Boss cfg) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        List<Settings.LootEntry> table = cfg.loot();
        int total = 0;
        for (Settings.LootEntry e : table) total += e.weight();
        int rolls = r.nextInt(cfg.lootRollsMin(), Math.max(cfg.lootRollsMin(), cfg.lootRollsMax()) + 1);
        for (int i = 0; i < rolls && total > 0; i++) {
            int pick = r.nextInt(total);
            for (Settings.LootEntry e : table) {
                pick -= e.weight();
                if (pick < 0) {
                    int amt = r.nextInt(e.min(), e.max() + 1);
                    world.dropItemNaturally(l, new org.bukkit.inventory.ItemStack(e.material(), amt));
                    break;
                }
            }
        }
        if (r.nextDouble() < cfg.rewardCoreChance()) {
            world.dropItemNaturally(l, plugin.items().core(sin));
            for (Player p : players()) p.sendMessage(MM.deserialize("<gradient:" + sin.hex1() + ":" + sin.hex2()
                    + "><bold>Ngọc biến hình " + sin.display() + " đã rơi ra!</bold></gradient>"));
            world.spawnParticle(Particle.END_ROD, l.clone().add(0, 1, 0), 60, 0.4, 1.2, 0.4, 0.15);
        }
    }

    void onMinionDeath(UUID id) { minions.remove(id); }

    void removeParticipant(UUID id) { participants.remove(id); }

    // ================================================================== ket thuc / phuc hoi

    private void fail(String reason) {
        killEntities();
        for (Player p : players()) {
            p.sendMessage(MM.deserialize("<red>Khiêu chiến thất bại: " + reason));
            p.showTitle(Title.title(MM.deserialize("<red><bold>THẤT BẠI</bold>"), Component.text(reason),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(500))));
        }
        toWait(false, 100, null);
    }

    private void toWait(boolean win, int ticks, String msg) {
        victory = win;
        stage = Stage.WAIT;
        timer = ticks;
        if (bar != null) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        if (msg != null) for (Player p : players()) p.sendMessage(MM.deserialize("<red>" + msg));
    }

    private void tickWait() {
        if (t % 20 == 0) {
            for (Player p : players()) {
                p.sendActionBar(MM.deserialize("<gray>Đấu trường sẽ phục hồi sau <white>" + Math.max(0, timer / 20) + "s</white>"
                        + (victory ? " <green>— nhặt chiến lợi phẩm!" : "")));
            }
        }
        timer--;
        if (timer <= 0) {
            teleportOut();
            stage = Stage.RESTORE;
            idx = layout.count - 1;
        }
    }

    /** Dua moi nguoi dang o trong khu vuc ve cho dung an toan (tinh theo dia hinh goc). */
    void teleportOut() {
        Location land = layout.landing(snap);
        for (Player p : world.getPlayers()) {
            if (layout.contains(p.getLocation())) {
                p.teleport(land);
                p.setFallDistance(0f);
            }
        }
    }

    private void tickRestore() {
        int end = Math.max(-1, idx - plugin.settings().boss().restorePerTick());
        for (; idx > end; idx--) {
            BlockData bd = snap.get(idx);
            world.getBlockAt(layout.xs[idx], layout.ys[idx], layout.zs[idx]).setBlockData(bd, false);
        }
        if (t % 5 == 0) world.playSound(layout.top(), Sound.BLOCK_STONE_BREAK, 1.5f, 0.7f);
        if (idx < 0) {
            for (Player p : players()) p.sendMessage(MM.deserialize("<green>Đấu trường đã được phục hồi nguyên trạng."));
            finish();
        }
    }

    /** Dung ngay (tat server / lenh abort): don thuc the, phuc hoi dong bo toan bo. */
    void abortNow() {
        if (stage == Stage.DONE) return;
        if (task != null) task.cancel();
        killEntities();
        if (bar != null) for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
        if (stage != Stage.RESTORE || idx >= 0) {
            if (stage == Stage.BUILD) idx = Math.min(idx, layout.count) - 1; else idx = layout.count - 1;
            teleportOut();
            for (; idx >= 0; idx--) {
                world.getBlockAt(layout.xs[idx], layout.ys[idx], layout.zs[idx]).setBlockData(snap.get(idx), false);
            }
        }
        finish();
    }

    private void finish() {
        stage = Stage.DONE;
        if (task != null) task.cancel();
        for (int cx = (layout.cx - layout.r) >> 4; cx <= (layout.cx + layout.r) >> 4; cx++)
            for (int cz = (layout.cz - layout.r) >> 4; cz <= (layout.cz + layout.r) >> 4; cz++)
                world.removePluginChunkTicket(cx, cz, plugin);
        mgr.finished(this);
    }

    // ================================================================== tien ich

    private void killMinions() {
        for (UUID u : new ArrayList<>(minions)) {
            Entity e = Bukkit.getEntity(u);
            if (e != null) e.remove();
        }
        minions.clear();
    }

    private void killEntities() {
        killMinions();
        if (boss != null && boss.isValid()) boss.remove();
    }

    private double horiz(Location l) {
        double dx = l.getX() - (layout.cx + 0.5), dz = l.getZ() - (layout.cz + 0.5);
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Nguoi tham gia dang online. */
    List<Player> players() {
        List<Player> out = new ArrayList<>();
        for (UUID u : participants) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.isOnline()) out.add(p);
        }
        return out;
    }

    /** Nguoi tham gia con song va dang o trong san. */
    List<Player> alive() {
        List<Player> out = new ArrayList<>();
        for (Player p : players()) {
            if (!p.isDead() && p.getWorld() == world && p.getGameMode() != GameMode.SPECTATOR && layout.contains(p.getLocation())) out.add(p);
        }
        return out;
    }

    boolean isParticipant(UUID u) { return participants.contains(u); }
}
