package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class SpielerManager {

    private final MinecraftHeldenPlugin plugin;
    private final File datei;

    private final Map<String, SpielerDaten> daten = new LinkedHashMap<>();

    private volatile long letzteAenderung   = 0L;
    private volatile boolean schreibtGerade = false;
    private BukkitTask watcherTask;

    public SpielerManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
        this.datei  = new File(plugin.getDataFolder(), "spieler.yml");
        ladeDatei();
        startWatcher();
    }

    // ── Datei laden ──────────────────────────────────────────────────────────

    public void ladeDatei() {
        if (!datei.exists()) {
            erstelleBeispielDatei();
            letzteAenderung = datei.lastModified();
            return;
        }

        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(datei);
        daten.clear();

        for (String name : cfg.getKeys(false)) {
            ConfigurationSection sec = cfg.getConfigurationSection(name);
            if (sec == null) continue;

            int start   = plugin.getConfig().getInt("start-herzen", 3);
            int duelDef = plugin.getConfig().getInt("duels.standard-anzahl", 2);
            SpielerDaten sd = new SpielerDaten(name, start, duelDef);

            String uuidStr = sec.getString("uuid", "");
            if (uuidStr != null && !uuidStr.isEmpty()) {
                try { sd.setUuid(UUID.fromString(uuidStr)); }
                catch (IllegalArgumentException ignored) {}
            }

            sd.setMaxHerzen(sec.getInt("max-herzen", start));
            sd.setHerzen(sec.getInt("herzen", start));
            sd.setAufLinkedHeart(sec.getBoolean("linked-heart", false));
            sd.setAusgeschieden(sec.getBoolean("ausgeschieden", false));
            sd.setLinkedHeartPartner(sec.getString("linked-heart-partner", ""));
            sd.setDuelAnzahl(sec.getInt("duel-anzahl", duelDef));
            sd.setBannBis(sec.getLong("bann-bis", 0L));   // NEU

            sec.getStringList("stats.kills").forEach(sd::addKillEintrag);
            sec.getStringList("stats.tode").forEach(sd::addTodEintrag);
            sec.getStringList("stats.duels").forEach(sd::addDuelEintrag);

            daten.put(name.toLowerCase(Locale.ROOT), sd);
        }

        letzteAenderung = datei.lastModified();
    }

    private void erstelleBeispielDatei() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("# Info", "Spielerdaten. UUID wird automatisch beim ersten Join gesetzt.");
        try {
            cfg.save(datei);
        } catch (IOException e) {
            plugin.getLogger().warning("spieler.yml konnte nicht erstellt werden: " + e.getMessage());
        }
    }

    // ── Datei speichern ──────────────────────────────────────────────────────

    public synchronized void speichern() {
        schreibtGerade = true;
        YamlConfiguration cfg = new YamlConfiguration();

        for (SpielerDaten sd : daten.values()) {
            String key = sd.getName();
            cfg.set(key + ".uuid",                 sd.getUuid() != null ? sd.getUuid().toString() : "");
            cfg.set(key + ".herzen",               sd.getHerzen());
            cfg.set(key + ".max-herzen",           sd.getMaxHerzen());
            cfg.set(key + ".linked-heart",         sd.isAufLinkedHeart());
            cfg.set(key + ".ausgeschieden",        sd.isAusgeschieden());
            cfg.set(key + ".linked-heart-partner", sd.getLinkedHeartPartner());
            cfg.set(key + ".duel-anzahl",          sd.getDuelAnzahl());
            cfg.set(key + ".bann-bis",             sd.getBannBis());   // NEU
            cfg.set(key + ".stats.kills",  sd.getKillLog().isEmpty()  ? null : sd.getKillLog());
            cfg.set(key + ".stats.tode",   sd.getTodesLog().isEmpty() ? null : sd.getTodesLog());
            cfg.set(key + ".stats.duels",  sd.getDuelLog().isEmpty()  ? null : sd.getDuelLog());
        }

        try {
            cfg.save(datei);
            letzteAenderung = datei.lastModified();
        } catch (IOException e) {
            plugin.getLogger().warning("spieler.yml Speicherfehler: " + e.getMessage());
        } finally {
            // Saving is synchronous; release the watcher guard even during plugin shutdown.
            schreibtGerade = false;
        }
    }

    // ── File-Watcher ─────────────────────────────────────────────────────────

    private void startWatcher() {
        watcherTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            if (!datei.exists()) return;
            long ts = datei.lastModified();
            if (ts > letzteAenderung && !schreibtGerade) {
                letzteAenderung = ts;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Map<String, SpielerDaten> alt = new HashMap<>(daten);
                    ladeDatei();
                    wendeAenderungenAn(alt);
                    plugin.getLogger().info("[Watcher] spieler.yml neu eingelesen.");
                });
            }
        }, 40L, 40L);
    }

    private void wendeAenderungenAn(Map<String, SpielerDaten> alt) {
        for (SpielerDaten sd : daten.values()) {
            SpielerDaten altSd = alt.get(sd.getName().toLowerCase(Locale.ROOT));
            Player player = getOnlinePlayer(sd);
            if (player == null) continue;

            boolean geaendert = altSd == null
                || altSd.getHerzen()        != sd.getHerzen()
                || altSd.isAufLinkedHeart() != sd.isAufLinkedHeart()
                || altSd.isAusgeschieden()  != sd.isAusgeschieden()
                || !altSd.getLinkedHeartPartner().equals(sd.getLinkedHeartPartner());

            if (!geaendert) continue;

            String pre = prefix();

            if (sd.isAusgeschieden() && (altSd == null || !altSd.isAusgeschieden())) {
                ausscheiden(player);
            } else if (!sd.isAusgeschieden() && altSd != null && altSd.isAusgeschieden()) {
                if (player.getGameMode() == GameMode.SPECTATOR)
                    player.setGameMode(GameMode.SURVIVAL);
                player.sendMessage(pre + "§aDu bist wieder im Spiel!");
            } else {
                player.sendMessage(pre + "§7Deine Daten wurden aktualisiert: " + sd.getHerzAnzeige());
                plugin.getActionBarManager().sofortAktualisieren(player);
            }
        }
        plugin.getNametagManager().aktualisiereAlle();
    }

    public void stopWatcher() {
        if (watcherTask != null) watcherTask.cancel();
    }

    // ── Spieler laden (beim Join) ─────────────────────────────────────────────

    public SpielerDaten ladeOderErstelle(Player player) {
        for (SpielerDaten sd : daten.values()) {
            if (player.getUniqueId().equals(sd.getUuid())) {
                String alterName = sd.getName();
                sd.setName(player.getName());
                daten.remove(alterName.toLowerCase(Locale.ROOT));
                daten.put(player.getName().toLowerCase(Locale.ROOT), sd);
                speichern();
                return sd;
            }
        }

        SpielerDaten sd = daten.get(player.getName().toLowerCase(Locale.ROOT));
        if (sd != null) {
            if (sd.getUuid() == null) {
                sd.setUuid(player.getUniqueId());
                speichern();
            }
            return sd;
        }

        int start = plugin.getConfig().getInt("start-herzen", 3);
        sd = new SpielerDaten(player.getName(), start, plugin.getConfig().getInt("duels.standard-anzahl", 2));
        sd.setUuid(player.getUniqueId());
        daten.put(player.getName().toLowerCase(Locale.ROOT), sd);
        speichern();
        return sd;
    }

    // ── Offline-Bearbeitung ───────────────────────────────────────────────────

    public SpielerDaten getOderErstelle(String name) {
        SpielerDaten sd = daten.get(name.toLowerCase(Locale.ROOT));
        if (sd != null) return sd;

        int start = plugin.getConfig().getInt("start-herzen", 3);
        sd = new SpielerDaten(name, start, plugin.getConfig().getInt("duels.standard-anzahl", 2));
        daten.put(name.toLowerCase(Locale.ROOT), sd);
        speichern();
        return sd;
    }

    public SpielerDaten get(String name) { return daten.get(name.toLowerCase(Locale.ROOT)); }

    public SpielerDaten get(Player player) {
        for (SpielerDaten sd : daten.values()) {
            if (player.getUniqueId().equals(sd.getUuid())) return sd;
        }
        return daten.get(player.getName().toLowerCase(Locale.ROOT));
    }

    public SpielerDaten get(UUID uuid) {
        for (SpielerDaten sd : daten.values()) {
            if (uuid.equals(sd.getUuid())) return sd;
        }
        return null;
    }

    public Collection<SpielerDaten> alle() { return daten.values(); }

    // ── Linked Heart ─────────────────────────────────────────────────────────

    public boolean setzePartner(String name1, String name2) {
        if (name1 == null || name2 == null || name1.isBlank() || name2.isBlank()
                || name1.trim().equalsIgnoreCase(name2.trim())) return false;

        SpielerDaten sd1 = getOderErstelle(name1.trim());
        SpielerDaten sd2 = getOderErstelle(name2.trim());
        if (sd1 == sd2) return false;

        trenneBisherigenPartner(sd1);
        trenneBisherigenPartner(sd2);
        sd1.setLinkedHeartPartner(sd2.getName());
        sd2.setLinkedHeartPartner(sd1.getName());
        speichern();
        return true;
    }

    private void trenneBisherigenPartner(SpielerDaten sd) {
        String partnerName = sd.getLinkedHeartPartner();
        if (partnerName.isEmpty()) return;

        sd.setLinkedHeartPartner("");
        SpielerDaten partner = get(partnerName);
        if (partner != null && sd.getName().equalsIgnoreCase(partner.getLinkedHeartPartner())) {
            partner.setLinkedHeartPartner("");
        }
    }

    public void entfernePartner(String name) {
        SpielerDaten sd = get(name);
        if (sd == null) return;
        String partnerName = sd.getLinkedHeartPartner();
        sd.setLinkedHeartPartner("");
        if (!partnerName.isEmpty()) {
            SpielerDaten partner = get(partnerName);
            if (partner != null && sd.getName().equalsIgnoreCase(partner.getLinkedHeartPartner())) {
                partner.setLinkedHeartPartner("");
            }
        }
        speichern();
    }

    public SpielerDaten getPartner(SpielerDaten sd) {
        if (!sd.hatPartner()) return null;
        return get(sd.getLinkedHeartPartner());
    }

    public boolean istTeamEnthuellt(SpielerDaten sd) {
        if (sd.isAufLinkedHeart()) return true;
        SpielerDaten partner = getPartner(sd);
        return partner != null && partner.isAufLinkedHeart();
    }

    public void randomPairing(List<Player> spieler) {
        for (SpielerDaten sd : daten.values()) sd.setLinkedHeartPartner("");

        List<Player> liste = new ArrayList<>(spieler);
        Collections.shuffle(liste);

        String pre = prefix();
        while (liste.size() >= 2) {
            Player p1 = liste.remove(0);
            Player p2 = liste.remove(0);
            setzePartner(p1.getName(), p2.getName());
            p1.sendMessage(pre + "§7Du wurdest mit §e" + p2.getName() + " §7verlinkt! §c💔");
            p2.sendMessage(pre + "§7Du wurdest mit §e" + p1.getName() + " §7verlinkt! §c💔");
        }
        if (!liste.isEmpty())
            liste.get(0).sendMessage(pre + "§7Keine Linked-Heart-Partner verfügbar (ungerade Anzahl).");

        speichern();
        plugin.getActionBarManager().aktualisiereAlle();
    }

    private String jetzt() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date());
    }

    // ── Herz-Verlust (Kern-Logik) ─────────────────────────────────────────────

    public void verarbeiteHerzVerlust(Player player, String killerName) {
        verarbeiteHerzVerlust(player, killerName, null);
    }

    public void verarbeiteHerzVerlust(Player player, String killerName, String grund) {
        if (!plugin.getConfig().getBoolean("spiel-aktiv", true)) return;
        if (player.hasPermission("minecrafthelden.bypass")) return;

        SpielerDaten sd = get(player);
        if (sd == null || sd.isAusgeschieden()) return;

        String ts = jetzt();
        String todesEintrag = killerName != null
            ? ts + " | von " + killerName
            : (grund != null ? ts + " | " + grund : ts + " | Umwelt/Mob");
        sd.addTodEintrag(todesEintrag);

        if (killerName != null) {
            SpielerDaten killer = get(killerName);
            if (killer != null) killer.addKillEintrag(ts + " | " + player.getName());
        }

        if (sd.isAufLinkedHeart()) {
            verarbeiteLinkedHeartTod(player, sd, killerName, grund);
            return;
        }

        boolean wechselt = sd.verlierHerz();
        speichern();

        if (wechselt) {
            broadcast(player, sd, killerName, grund, true);
            player.sendTitle("§c§l💔 LINKED HEART", "§7Du hast alle Herzen verloren!", 10, 70, 20);

            SpielerDaten partnerLH = getPartner(sd);
            if (partnerLH != null && plugin.getConfig().getBoolean("linked-heart.aktiv", true)) {
                Player partnerLHOnline = getOnlinePlayer(partnerLH);
                if (partnerLHOnline != null) {
                    partnerLHOnline.sendMessage(prefix() + "§c💔 §e" + player.getName()
                        + " §chat §c§l0 Herzen §7– ist jetzt auf §c§lLinked Heart§7!");
                }
            }

            SpielerDaten partner = getPartner(sd);
            if (partner != null) {
                Player partnerOnline = getOnlinePlayer(partner);
                if (partnerOnline != null) {
                    partnerOnline.sendMessage(prefix() + "§c⚠ §e" + player.getName()
                        + " §cist jetzt auf §4§lLinked Heart§c! Stirbt er nochmal, verlierst DU ein Herz!");
                }
            }
        } else {
            benachrichtigePartner(sd, player.getName());
            broadcast(player, sd, killerName, grund, false);
        }

        plugin.getActionBarManager().sofortAktualisieren(player);
    }

    private void verarbeiteLinkedHeartTod(Player player, SpielerDaten sd,
                                           String killerName, String grund) {
        SpielerDaten partner = getPartner(sd);

        if (partner == null) {
            if (plugin.getConfig().getBoolean("tod-broadcast", true))
                Bukkit.broadcastMessage(prefix() + "§e" + player.getName()
                    + " §7stirbt auf §c§lLinked Heart §7ohne Partner und scheidet aus!");
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) ausscheiden(player);          // → handleAusscheiden (online)
                else plugin.getAusgeschiedenManager().handleAusscheidenOffline(sd);
            }, 40L);
            return;
        }

        if (partner.isAufLinkedHeart()) {
            if (plugin.getConfig().getBoolean("tod-broadcast", true))
                Bukkit.broadcastMessage(prefix() + "§e" + player.getName()
                    + " §7& §e" + partner.getName()
                    + " §7waren beide auf §c§lLinked Heart §7– §c§lBEIDE scheiden aus!");

            // Daten setzen – dann online Spieler über AusgeschiedenManager behandeln
            // handleAusscheidenOffline nur für wirklich OFFLINE Spieler verwenden!
            Player partnerOnline = getOnlinePlayer(partner);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) ausscheiden(player);          // → handleAusscheiden (online)
                else plugin.getAusgeschiedenManager().handleAusscheidenOffline(sd);
            }, 40L);

            if (partnerOnline != null) {
                partnerOnline.sendTitle("§c§lAUSGESCHIEDEN",
                    "§7Dein Linked Partner " + player.getName() + " ist gestorben!", 10, 80, 20);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (partnerOnline.isOnline()) ausscheiden(partnerOnline); // → handleAusscheiden (online)
                }, 40L);
            } else {
                plugin.getAusgeschiedenManager().handleAusscheidenOffline(partner);
            }
        } else {
            boolean partnerWechselt = partner.verlierHerz();
            speichern();

            String killerInfo = killerName != null ? " §7(von §c" + killerName + "§7)" : "";
            if (plugin.getConfig().getBoolean("tod-broadcast", true))
                Bukkit.broadcastMessage(prefix() + "§e" + player.getName()
                    + " §7stirbt auf §c§lLinked Heart§7!" + killerInfo
                    + " §8→ §e" + partner.getName()
                    + " §7verliert ein Herz! " + partner.getHerzAnzeige(false));

            Player partnerOnline = getOnlinePlayer(partner);
            if (partnerOnline != null) {
                partnerOnline.sendTitle("§c§l- 1 Herz",
                    "§7Dein Linked Partner " + player.getName() + " ist gestorben!", 10, 50, 20);
                if (partnerWechselt)
                    partnerOnline.sendMessage(prefix() + "§c⚠ Du bist jetzt auch auf §4§lLinked Heart§c!");
                plugin.getActionBarManager().sofortAktualisieren(partnerOnline);
            }
        }
    }

    private void benachrichtigePartner(SpielerDaten sd, String gestorbenName) {
        if (!plugin.getConfig().getBoolean("linked-heart.aktiv", true)) return;
        SpielerDaten partner = getPartner(sd);
        if (partner == null) return;
        Player partnerOnline = getOnlinePlayer(partner);
        if (partnerOnline == null) return;

        String vorlage = plugin.getConfig().getString(
            "linked-heart.partner-tod-nachricht",
            "§c💔 Dein Linked Partner §e{partner} §chat ein Herz verloren! §7Noch: {herzen}");
        partnerOnline.sendMessage(vorlage
            .replace("{partner}", gestorbenName)
            .replace("{herzen}", sd.getHerzAnzeige()));
    }

    // ── Ausscheiden ───────────────────────────────────────────────────────────

    /** Delegiert an AusgeschiedenManager – kein direktes kickPlayer mehr! */
    public void ausscheiden(Player player) {
        plugin.getAusgeschiedenManager().handleAusscheiden(player);
        plugin.getNametagManager().aktualisiere(player);
    }

    // ── Reset ─────────────────────────────────────────────────────────────────

    public void reset(String name) {
        SpielerDaten sd = getOderErstelle(name);
        int start     = plugin.getConfig().getInt("start-herzen", 3);
        int duelStart = plugin.getConfig().getInt("duels.standard-anzahl", 2);
        sd.setMaxHerzen(start);
        sd.setHerzen(start);
        sd.setAufLinkedHeart(false);
        sd.setAusgeschieden(false);
        sd.setDuelAnzahl(duelStart);
        sd.setBannBis(0L);   // NEU
        speichern();

        Player p = getOnlinePlayer(sd);
        if (p != null) {
            if (p.getGameMode() == GameMode.SPECTATOR) p.setGameMode(GameMode.SURVIVAL);
            p.sendMessage(prefix() + "§aDeine Herzen wurden zurückgesetzt!");
        }
    }

    public void resetAlle() {
        int start     = plugin.getConfig().getInt("start-herzen", 3);
        int duelStart = plugin.getConfig().getInt("duels.standard-anzahl", 2);
        for (SpielerDaten sd : daten.values()) {
            sd.setMaxHerzen(start);
            sd.setHerzen(start);
            sd.setAufLinkedHeart(false);
            sd.setAusgeschieden(false);
            sd.setDuelAnzahl(duelStart);
            sd.setBannBis(0L);   // NEU
            Player p = getOnlinePlayer(sd);
            if (p != null && p.getGameMode() == GameMode.SPECTATOR)
                p.setGameMode(GameMode.SURVIVAL);
        }
        speichern();
    }

    // ── Helfer ────────────────────────────────────────────────────────────────

    private void broadcast(Player player, SpielerDaten sd, String killerName,
                            String grund, boolean wechseltZuLinked) {
        if (!plugin.getConfig().getBoolean("tod-broadcast", true)) return;

        String herzInfo = wechseltZuLinked ? "§c§lLinked Heart" : sd.getHerzAnzeige();
        String killerHerzen = "";
        if (killerName != null) {
            SpielerDaten ksd = get(killerName);
            if (ksd != null) killerHerzen = " §8(§e" + killerName + " §7noch " + ksd.getHerzAnzeige() + "§8)";
        }

        String msg;
        if (grund != null) {
            msg = prefix() + "§e" + player.getName() + " §7hat sich im Kampf ausgeloggt! §8→ " + herzInfo;
        } else if (killerName != null) {
            msg = prefix() + "§e" + player.getName() + " §8(§7" + herzInfo + "§8)"
                + " §7wurde von §c" + killerName + killerHerzen + " §7getötet!";
        } else {
            msg = prefix() + "§e" + player.getName() + " §7stirbt! §8→ " + herzInfo;
        }
        Bukkit.broadcastMessage(msg);
    }

    public Player getOnlinePlayer(SpielerDaten sd) {
        if (sd.getUuid() != null) {
            Player p = Bukkit.getPlayer(sd.getUuid());
            if (p != null) return p;
        }
        return Bukkit.getPlayerExact(sd.getName());
    }

    private String prefix() { return plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r"); }
}