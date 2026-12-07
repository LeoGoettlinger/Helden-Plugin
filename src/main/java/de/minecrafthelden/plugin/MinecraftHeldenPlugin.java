package de.minecrafthelden.plugin;

import de.minecrafthelden.plugin.commands.*;
import de.minecrafthelden.plugin.listeners.*;
import de.minecrafthelden.plugin.manager.*;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class MinecraftHeldenPlugin extends JavaPlugin {

    private static MinecraftHeldenPlugin instance;

    private SpielerManager      spielerManager;
    private ActionBarManager    actionBarManager;
    private CombatManager       combatManager;
    private ItemLimitManager    itemLimitManager;
    private CountdownManager    countdownManager;
    private NametagManager      nametagManager;
    private DuelManager         duelManager;
    private TeamDuelManager     teamDuelManager;
    private AusgeschiedenManager ausgeschiedenManager;   // NEU

    private File configDatei;
    private volatile long configLetzteAenderung = 0;

    // ── Config Watcher ────────────────────────────────────────────────────────

    public void ladeConfigNeu() {
        reloadConfig();
        configLetzteAenderung = configDatei.lastModified();
        if (nametagManager   != null) nametagManager.aktualisiereAlle();
        if (actionBarManager != null) actionBarManager.aktualisiereAlle();
        getLogger().info("[Config] config.yml neu eingelesen.");
    }

    private void starteConfigWatcher() {
        new BukkitRunnable() {
            @Override public void run() {
                if (!configDatei.exists()) return;
                long geaendert = configDatei.lastModified();
                if (geaendert > configLetzteAenderung) {
                    new BukkitRunnable() {
                        @Override public void run() { ladeConfigNeu(); }
                    }.runTask(MinecraftHeldenPlugin.this);
                }
            }
        }.runTaskTimerAsynchronously(this, 40L, 40L);
    }

    // ── onEnable ─────────────────────────────────────────────────────────────

    @Override
    public void onEnable() {
        instance = this;

        configDatei = new File(getDataFolder(), "config.yml");
        boolean configNeu = !configDatei.exists();
        saveDefaultConfig();

        aktualisiereConfig(configNeu);

        configLetzteAenderung = configDatei.lastModified();
        starteConfigWatcher();

        getLogger().info("╔══════════════════════════════╗");
        getLogger().info("║  MinecraftHelden v" + getDescription().getVersion());
        getLogger().info("║  by " + String.join(", ", getDescription().getAuthors()));
        getLogger().info("╚══════════════════════════════╝");

        this.spielerManager      = new SpielerManager(this);
        this.ausgeschiedenManager = new AusgeschiedenManager(this);   // VOR anderen Managern!
        this.combatManager       = new CombatManager(this);
        this.itemLimitManager    = new ItemLimitManager(this);
        this.countdownManager    = new CountdownManager(this);
        this.nametagManager      = new NametagManager(this);
        this.duelManager         = new DuelManager(this);
        this.teamDuelManager     = new TeamDuelManager(this);
        this.actionBarManager    = new ActionBarManager(this);

        getServer().getPluginManager().registerEvents(new PlayerDeathListener(this),   this);
        getServer().getPluginManager().registerEvents(new PlayerJoinListener(this),    this);
        getServer().getPluginManager().registerEvents(new PlayerRespawnListener(this), this);
        getServer().getPluginManager().registerEvents(new CombatListener(this),        this);
        getServer().getPluginManager().registerEvents(new CombatCommandListener(this), this);
        getServer().getPluginManager().registerEvents(new ItemLimitListener(this),     this);
        getServer().getPluginManager().registerEvents(new DuelListener(this),          this);

        registerCmd("mh",          new MHCommand(this));
        registerCmd("leben",       new LebenCommand(this));
        registerCmd("helden",      new HeldenCommand(this));
        registerCmd("linkedheart", new LinkedHeartCommand(this));
        registerCmd("countdown",   new CountdownCommand(this));
        registerCmd("nametag",     new NametagCommand(this));
        registerCmd("duels",       new DuelsCommand(this));
        registerCmd("readme",      new ReadmeCommand(this));
        registerCmd("regeln",      new RegelnCommand(this));
        registerCmd("combat",      new CombatCommand(this));
        registerCmd("stats",       new StatsCommand(this));

        actionBarManager.start();
        nametagManager.aktualisiereAlle();

        getLogger().info("Plugin gestartet!");
    }

    private void registerCmd(String name, Object executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) return;
        if (executor instanceof org.bukkit.command.CommandExecutor ce) cmd.setExecutor(ce);
        if (executor instanceof org.bukkit.command.TabCompleter tc) cmd.setTabCompleter(tc);
    }

    public void saveConfigMitTimestamp() {
        saveConfig();
        configLetzteAenderung = configDatei.lastModified();
    }

    // ── Config-Migration ──────────────────────────────────────────────────────

    private void aktualisiereConfig(boolean configNeu) {
        InputStream defaultStream = getResource("config.yml");
        if (defaultStream == null) {
            getLogger().warning("[Config-Migration] Keine Default-config.yml in der JAR gefunden!");
            return;
        }

        YamlConfiguration defaultCfg;
        try (InputStreamReader reader = new InputStreamReader(defaultStream, StandardCharsets.UTF_8)) {
            defaultCfg = YamlConfiguration.loadConfiguration(reader);
        } catch (IOException e) {
            getLogger().severe("[Config-Migration] Default-config.yml konnte nicht gelesen werden: " + e.getMessage());
            return;
        }

        if (configNeu) {
            getLogger().info("[Config-Migration] Neue config.yml erstellt.");
            return;
        }

        reloadConfig();
        org.bukkit.configuration.file.FileConfiguration cfg = getConfig();
        int ergaenzt = 0;

        for (String key : defaultCfg.getKeys(true)) {
            if (key.startsWith("readme") || key.startsWith("regeln")) continue;
            if (defaultCfg.isConfigurationSection(key)) continue;
            if (!cfg.contains(key)) {
                cfg.set(key, defaultCfg.get(key));
                ergaenzt++;
                getLogger().info("[Config-Migration] Neuer Key ergänzt: " + key);
            }
        }

        List<?> neuesReadme = defaultCfg.getList("readme");
        List<?> altesReadme = cfg.getList("readme");
        if (!java.util.Objects.equals(neuesReadme, altesReadme)) {
            cfg.set("readme", neuesReadme);
            getLogger().info("[Config-Migration] readme aktualisiert.");
            ergaenzt++;
        }

        if (ergaenzt > 0) {
            saveConfigMitTimestamp();
            getLogger().info("[Config-Migration] " + ergaenzt + " Änderung(en) gespeichert.");
        } else {
            getLogger().info("[Config-Migration] Config ist aktuell, keine Änderungen nötig.");
        }

        reloadConfig();
        configLetzteAenderung = configDatei.lastModified();
    }

    // ── onDisable ────────────────────────────────────────────────────────────

    @Override
    public void onDisable() {
        if (countdownManager     != null) countdownManager.stoppen();
        if (teamDuelManager     != null) teamDuelManager.stop();
        if (duelManager         != null) duelManager.stop();
        if (combatManager        != null) combatManager.stop();
        if (actionBarManager     != null) actionBarManager.stop();
        if (ausgeschiedenManager != null) ausgeschiedenManager.stop();
        if (nametagManager      != null) nametagManager.stop();
        if (spielerManager       != null) { spielerManager.stopWatcher(); spielerManager.speichern(); }
        getLogger().info("Plugin gestoppt.");
    }

    // ── Getter ────────────────────────────────────────────────────────────────

    public static MinecraftHeldenPlugin getInstance()          { return instance; }
    public SpielerManager      getSpielerManager()             { return spielerManager; }
    public ActionBarManager    getActionBarManager()           { return actionBarManager; }
    public CombatManager       getCombatManager()              { return combatManager; }
    public ItemLimitManager    getItemLimitManager()           { return itemLimitManager; }
    public CountdownManager    getCountdownManager()           { return countdownManager; }
    public NametagManager      getNametagManager()             { return nametagManager; }
    public DuelManager         getDuelManager()                { return duelManager; }
    public TeamDuelManager     getTeamDuelManager()            { return teamDuelManager; }
    public AusgeschiedenManager getAusgeschiedenManager()      { return ausgeschiedenManager; }
}