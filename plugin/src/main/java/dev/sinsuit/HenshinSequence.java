package dev.sinsuit;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Chuoi henshin 3 giai doan (cam hung tu video tham chieu):
 *   1) Khoa nhip & Tu luc      : cac vong nang luong hoi tu + nhip tim.
 *   2) Xe khong gian / 4 chieu : ngoi sao 4 canh (trai-phai-tren-duoi), tia xuyen tam, song xung kich.
 *   3) Bung no & Khoac giap    : chop sang, vu no, manh vo, giap duoc cap, am thanh xac nhan.
 * Sloth co doan LANG IM (hold) truoc khi bung no gap doi -> tuong phan "ngu say -> thuc tinh".
 */
final class HenshinSequence implements Runnable {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final SinSuitPlugin plugin;
    private final HenshinManager manager;
    private final Player player;
    private final SuitState st;
    private final Sin sin;
    private final World world;

    private final int p1, hold, p2, p3;
    private final Location anchor;
    private final Vector right;
    private int t = 0;
    private boolean equipped = false;
    private boolean done = false;
    private boolean wasGravity;

    HenshinSequence(SinSuitPlugin plugin, HenshinManager manager, Player player, SuitState st) {
        this.plugin = plugin;
        this.manager = manager;
        this.player = player;
        this.st = st;
        this.sin = st.sin;
        Settings.Henshin cfg = plugin.settings().henshin();
        double tempo = sin.tempo();
        this.p1 = (int) Math.round(cfg.phase1() * tempo);
        this.hold = sin == Sin.SLOTH ? cfg.slothHold() : 0;
        this.p2 = (int) Math.round(cfg.phase2() * tempo);
        this.p3 = (int) Math.round(cfg.phase3() * tempo);
        this.anchor = player.getLocation().clone();
        this.world = anchor.getWorld();
        Vector fwd = anchor.getDirection().setY(0);
        if (fwd.lengthSquared() < 1e-6) fwd = new Vector(0, 0, 1);
        fwd.normalize();
        this.right = new Vector(-fwd.getZ(), 0, fwd.getX());
    }

    void start() {
        wasGravity = player.hasGravity();
        player.setGravity(false);
        player.setVelocity(new Vector(0, 0, 0));
        player.setFallDistance(0f);
        // khoa di chuyen: effect an icon + an particle, bi go ngay khi ket thuc/huy
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 400, 9, true, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 400, 200, true, false, false));
        st.sequenceTask = Bukkit.getScheduler().runTaskTimer(plugin, this, 0L, 1L);
    }

    /** Huy chuoi (player thoat/chet/lenh revert). An toan khi goi nhieu lan. */
    void abort() {
        if (done) return;
        done = true;
        if (st.sequenceTask != null) st.sequenceTask.cancel();
        unlock();
    }

    private void unlock() {
        player.setGravity(wasGravity);
        player.removePotionEffect(PotionEffectType.SLOWNESS);
        player.removePotionEffect(PotionEffectType.JUMP_BOOST);
    }

    @Override
    public void run() {
        if (done) return;
        if (!player.isOnline() || player.isDead()) {
            manager.cancelTransform(player);
            return;
        }
        Fx.Budget b = new Fx.Budget(plugin.settings().henshin().maxParticles());

        // giu nguoi choi dung yen tai diem neo (+hover sau khi xe khong gian)
        Location hold0 = anchor.clone();
        if (t >= p1 + hold) hold0.add(0, 0.8, 0);
        Location cur = player.getLocation();
        if (cur.distanceSquared(hold0) > 0.25) {
            hold0.setYaw(cur.getYaw());
            hold0.setPitch(cur.getPitch());
            player.teleport(hold0);
        }
        player.setVelocity(new Vector(0, 0, 0));
        player.setFallDistance(0f);

        int endP1 = p1;
        int endHold = p1 + hold;
        int endP2 = endHold + p2;
        int endP3 = endP2 + p3;

        if (t < endP1) phase1(t, b);
        else if (t < endHold) holdPhase(t - endP1, b);
        else if (t < endP2) phase2(t - endHold, b);
        else if (t < endP3) phase3(t - endP2, b);
        else {
            finish();
            return;
        }
        t++;
    }

    // ================================================================== GIAI DOAN 1

    private void phase1(int k, Fx.Budget b) {
        double prog = (double) k / p1;
        Location body = anchor.clone();
        boolean sloth = sin == Sin.SLOTH;
        if (k == 0) {
            world.playSound(anchor, Sound.BLOCK_BEACON_ACTIVATE, 1.4f, sloth ? 0.5f : 0.7f);
            world.playSound(anchor, Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, sloth ? 0.5f : 0.8f);
        }
        // nhip tim tang dan (Sloth: rat cham va uể oải)
        int beatEvery = sloth ? 10 : Math.max(3, (int) (9 - 6 * prog));
        if (k % beatEvery == 0 && k > 0) {
            world.playSound(anchor, Sound.ENTITY_WARDEN_HEARTBEAT, 1.2f, (float) ((sloth ? 0.45 : 0.7) + 0.5 * prog));
        }
        double r = 3.4 * (1 - Fx.easeOut(prog)) + 0.45;
        int rings = sloth ? 1 : 3;
        for (int i = 0; i < rings; i++) {
            Location c = body.clone().add(0, 0.1 + i * 0.95, 0);
            double phase = k * (sloth ? 0.12 : 0.38) * (i % 2 == 0 ? 1 : -1);
            Fx.ring(world, c, r + i * 0.12, sloth ? 10 : 18, phase,
                    i == 1 ? sin.color2() : sin.color1(), 1.2f, b);
        }
        if (b.take(2) > 0) {
            world.spawnParticle(sin.mainParticle(), body.clone().add(0, 1, 0), 2, 0.6, 0.8, 0.6, sloth ? 0.002 : 0.02);
        }
        if (sloth) { // uể oải: tro + khoi lang lang rơi xuống
            if (b.take(3) > 0) world.spawnParticle(Particle.ASH, body.clone().add(0, 2.2, 0), 3, 0.7, 0.2, 0.7, 0);
        } else if (prog > 0.5 && b.take(3) > 0) { // tia nang luong bi hut ve than
            for (int i = 0; i < 3; i++) {
                Vector d = Fx.randomUnit();
                Location from = body.clone().add(0, 1, 0).add(d.clone().multiply(4));
                world.spawnParticle(sin.accentParticle(), from, 0, -d.getX(), -d.getY(), -d.getZ(), 0.35);
            }
        }
    }

    /** Rieng Sloth: khoang lang im ngat het am thanh va hieu ung, chi con nhip tim thua. */
    private void holdPhase(int k, Fx.Budget b) {
        if (k == 0) {
            world.playSound(anchor, Sound.ENTITY_WARDEN_HEARTBEAT, 2f, 0.4f);
            player.showTitle(Title.title(Component.empty(), MM.deserialize("<dark_gray><italic>...zzz..."),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(100))));
        }
        if (k == hold - 4) world.playSound(anchor, Sound.ENTITY_WARDEN_HEARTBEAT, 2.5f, 0.3f);
        if (b.take(1) > 0 && k % 3 == 0) {
            world.spawnParticle(Particle.ASH, anchor.clone().add(0, 1.2, 0), 1, 0.3, 0.5, 0.3, 0);
        }
    }

    // ================================================================== GIAI DOAN 2

    private void phase2(int k, Fx.Budget b) {
        double prog = (double) k / p2;
        boolean sloth = sin == Sin.SLOTH;
        Location core = anchor.clone().add(0, 1.8, 0); // vi tri hover
        if (k == 0) {
            world.playSound(anchor, Sound.ENTITY_WARDEN_SONIC_BOOM, 2.2f, sloth ? 0.6f : 0.9f);
            world.playSound(anchor, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, sloth ? 2.5f : 1.5f, 1.4f);
            world.spawnParticle(Particle.SONIC_BOOM, core, 1);
            if (sloth) world.strikeLightningEffect(anchor);
        }
        if (k % 4 == 0) world.playSound(anchor, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.6f, (float) (0.8 + prog));

        double maxLen = (sloth ? 24 : 15) * Fx.easeOut(Math.min(1.0, prog * 1.6));
        float size = sloth ? 1.9f : 1.5f;
        // ngoi sao 4 canh: trai - phai - tren - duoi  (Sloth them 4 tia cheo)
        Vector up = new Vector(0, 1, 0);
        Fx.line(world, core, right, maxLen, 0.6, sin.color1(), sin.color2(), size, sin.accentParticle(), b);
        Fx.line(world, core, right.clone().multiply(-1), maxLen, 0.6, sin.color1(), sin.color2(), size, sin.accentParticle(), b);
        Fx.line(world, core, up, maxLen, 0.6, sin.color2(), sin.color1(), size, Particle.END_ROD, b);
        Fx.line(world, core, up.clone().multiply(-1), Math.min(maxLen, 2.0), 0.6, sin.color2(), sin.color1(), size, null, b);
        if (sloth) {
            Vector d1 = right.clone().add(up).normalize();
            Vector d2 = right.clone().multiply(-1).add(up).normalize();
            Fx.line(world, core, d1, maxLen * 0.8, 0.8, sin.color2(), sin.color1(), size, null, b);
            Fx.line(world, core, d2, maxLen * 0.8, 0.8, sin.color2(), sin.color1(), size, null, b);
        }
        // vong cham quay quanh than (nhu video)
        Fx.ring(world, core.clone().add(0, -0.3, 0), 1.7, 14, k * 0.5, sin.color2(), 1.0f, b);
        // song xung kich lan tren mat dat
        double wave = prog * (sloth ? 20 : 15);
        Fx.ring(world, anchor.clone().add(0, 0.15, 0), wave, Math.min(72, (int) (wave * 5) + 12), 0, sin.color1(), 1.6f, b);
        if (wave > 3) Fx.ring(world, anchor.clone().add(0, 0.15, 0), wave * 0.65, 40, 0.4, sin.color2(), 1.2f, b);
        // tia sang toa deu
        int rays = sloth ? 14 : 9;
        for (int i = 0; i < rays; i++) {
            Fx.ray(world, core, i % 2 == 0 ? Particle.END_ROD : sin.accentParticle(), Fx.randomUnit(), 0.9, b);
        }
        // anh hoang: nguoi choi noi len
        if (k % 2 == 0) Fx.dust(world, core, sin.color2(), 2.2f, 6, 0.9, b);
        signature(k, prog, b);
    }

    // ================================================================== GIAI DOAN 3

    private void phase3(int k, Fx.Budget b) {
        double prog = (double) k / p3;
        Location core = anchor.clone().add(0, 1.8, 0);
        if (k == 0) {
            // CHOP + KHOAC GIAP
            equipped = true;
            manager.equipSuit(player, st);
            world.spawnParticle(Particle.EXPLOSION_EMITTER, core, 1);
            flash(core);
            world.playSound(anchor, Sound.ENTITY_GENERIC_EXPLODE, 2.5f, 0.7f);
            world.playSound(anchor, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 1.3f);
            world.playSound(anchor, Sound.BLOCK_ANVIL_LAND, 1.5f, 0.5f);
            // cau bung no
            for (int i = 0; i < 70 && b.has(); i++) {
                Vector d = Fx.randomUnit();
                Particle p = (i % 3 == 0) ? Particle.END_ROD : (i % 3 == 1 ? sin.accentParticle() : sin.mainParticle());
                Fx.ray(world, core, p, d, 1.1, b);
            }
            // manh vo (nhu video: mang den/khoi vo)
            debris(core, b);
        }
        double wave = 3 + Fx.easeOut(prog) * 20;
        Fx.ring(world, anchor.clone().add(0, 0.2, 0), wave, Math.min(80, (int) (wave * 4) + 16), 0, sin.color1(), 2.0f, b);
        Fx.ring(world, anchor.clone().add(0, 1.2, 0), wave * 0.7, 50, 0.3, sin.color2(), 1.6f, b);
        if (k % 3 == 0) Fx.dust(world, core, sin.color1(), 2.4f, 10, 1.3, b);
        signature(k, prog, b);
    }

    // ================================================================== DAU AN RIENG TUNG DAI TOI

    private void signature(int k, double prog, Fx.Budget b) {
        Location c = anchor.clone();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        switch (sin) {
            case SLOTH -> { // tia tim nhoi len tu mat dat sau khi thuc tinh
                if (b.take(2) > 0) world.spawnParticle(Particle.ELECTRIC_SPARK, c.clone().add(0, 1, 0), 2, 1.5, 1.2, 1.5, 0.3);
            }
            case GREED -> { // mua vang
                if (b.take(3) > 0) {
                    world.spawnParticle(Particle.ITEM, c.clone().add(0, 3.2, 0), 3, 1.8, 0.2, 1.8, 0.02, new ItemStack(Material.GOLD_NUGGET));
                }
            }
            case WRATH -> { // tru lua
                if (b.take(6) > 0) {
                    world.spawnParticle(Particle.FLAME, c.clone().add(0, 0.3, 0), 6, 0.5, 0.2, 0.5, 0.15);
                    world.spawnParticle(Particle.LAVA, c.clone().add(0, 1, 0), 2, 1.0, 0.6, 1.0, 0);
                }
            }
            case ENVY -> { // xoan oc doi
                for (int s = 0; s < 2; s++) {
                    double a = k * 0.45 + s * Math.PI;
                    double y = (k * 0.12) % 3.0;
                    Location p = c.clone().add(Math.cos(a) * 1.4, y, Math.sin(a) * 1.4);
                    if (b.take(2) > 0) world.spawnParticle(Particle.DUST, p, 2, 0.05, 0.05, 0.05, 0, Fx.dust(sin.color2(), 1.3f));
                }
            }
            case GLUTTONY -> { // hai ham khep lai
                double r = 4.0 * (1 - Math.min(1, prog * 1.3));
                Fx.ring(world, c.clone().add(0, 1.0, 0), r + 0.6, 22, k * 0.3, sin.color1(), 1.5f, b);
                if (b.take(2) > 0) world.spawnParticle(Particle.DRIPPING_HONEY, c.clone().add(0, 2.4, 0), 2, 1.2, 0.2, 1.2, 0);
            }
            case LUST -> { // tim & canh hoa xoay
                if (rnd.nextInt(3) == 0 && b.take(2) > 0) {
                    world.spawnParticle(Particle.HEART, c.clone().add(0, 1.6, 0), 2, 1.1, 0.8, 1.1, 0);
                }
                if (b.take(3) > 0) world.spawnParticle(Particle.CHERRY_LEAVES, c.clone().add(0, 3, 0), 3, 2.0, 0.4, 2.0, 0);
            }
            case PRIDE -> { // vuong mien anh sang tren dau + tru sang
                Fx.ring(world, c.clone().add(0, 2.6, 0), 0.6, 8, k * 0.2, sin.color2(), 1.0f, b);
                if (b.take(2) > 0) world.spawnParticle(Particle.END_ROD, c.clone().add(0, 4 + rnd.nextDouble() * 6, 0), 2, 0.15, 1.5, 0.15, 0.0);
            }
            case VOID -> { // hut nguoc vao tam: sup do
                for (int i = 0; i < 3 && b.has(); i++) {
                    Vector d = Fx.randomUnit();
                    Location from = c.clone().add(0, 1.6, 0).add(d.clone().multiply(5));
                    b.take(1);
                    world.spawnParticle(Particle.REVERSE_PORTAL, from, 0, -d.getX(), -d.getY(), -d.getZ(), 0.6);
                }
                if (b.take(2) > 0) world.spawnParticle(Particle.SCULK_SOUL, c.clone().add(0, 1.2, 0), 2, 0.8, 1.0, 0.8, 0.02);
            }
        }
    }

    // ================================================================== KET THUC

    private void finish() {
        if (done) return;
        done = true;
        if (st.sequenceTask != null) st.sequenceTask.cancel();
        unlock();
        world.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.3f, 1.0f);
        world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 0.5f);
        player.showTitle(Title.title(
                MM.deserialize("<gradient:" + sin.hex1() + ":" + sin.hex2() + "><bold>HENSHIN</bold></gradient>"),
                MM.deserialize("<color:" + sin.hex2() + ">" + sin.display() + "</color> <gray>— " + sin.perkName()),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1500), Duration.ofMillis(500))));
        manager.completeTransform(player, st);
    }

    boolean equippedYet() { return equipped; }

    /** Manh vo vat lieu bay tung (BLOCK particle). */
    private void debris(Location at, Fx.Budget b) {
        int n = b.take(24);
        if (n > 0) world.spawnParticle(Particle.BLOCK, at, n, 1.4, 1.2, 1.4, 0.6, sin.debris().createBlockData());
    }

    /** FLASH doi data type giua cac phien ban (Void -> Color). Thu ca hai, that bai thi bo qua. */
    private void flash(Location at) {
        try {
            world.spawnParticle(Particle.FLASH, at, 1, 0, 0, 0, 0, sin.color2());
        } catch (IllegalArgumentException e) {
            try {
                world.spawnParticle(Particle.FLASH, at, 1);
            } catch (IllegalArgumentException ignored) {
                // phien ban nay khong ho tro -> EXPLOSION_EMITTER van ve du
            }
        }
    }
}
