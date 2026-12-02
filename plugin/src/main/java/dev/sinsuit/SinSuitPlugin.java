package dev.sinsuit;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/** Entry point. Giu cac service va cau hinh bat bien (Settings) - reload thay the nguyen khoi. */
public final class SinSuitPlugin extends JavaPlugin {
    private volatile Settings settings;
    private Items items;
    private HenshinManager manager;
    private SkillService skills;
    private AuraTask aura;
    private WardenTester wardens;
    private BossManager bosses;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.settings = Settings.load(getConfig());
        this.items = new Items(this);
        this.skills = new SkillService(this);
        this.manager = new HenshinManager(this);
        this.aura = new AuraTask(this);
        this.wardens = new WardenTester(this);
        this.bosses = new BossManager(this);
        bosses.recover();   // phuc hoi san dau con sot sau crash

        getServer().getPluginManager().registerEvents(new SuitListener(this), this);
        getServer().getPluginManager().registerEvents(new CombatListener(this), this);
        getServer().getPluginManager().registerEvents(new BossListener(this), this);

        SinCommand cmd = new SinCommand(this);
        PluginCommand pc = getCommand("sinsuit");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        manager.startTicker();
        aura.start();
        getLogger().info("SinSuit bat: 8 Dai Toi san sang (Java " + Runtime.version().feature() + ").");
    }

    @Override
    public void onDisable() {
        if (aura != null) aura.stop();
        if (bosses != null) bosses.shutdown();     // phuc hoi dong bo moi san dau dang mo
        if (manager != null) manager.shutdown();   // go giap + attribute moi nguoi choi
        getServer().getScheduler().cancelTasks(this);
    }

    public void reload() {
        reloadConfig();
        this.settings = Settings.load(getConfig());
        manager.startTicker();
        aura.start();
        manager.reapplyAll();
    }

    public Settings settings() { return settings; }
    public Items items() { return items; }
    public HenshinManager manager() { return manager; }
    public SkillService skills() { return skills; }
    public WardenTester wardens() { return wardens; }
    public BossManager bosses() { return bosses; }
}
