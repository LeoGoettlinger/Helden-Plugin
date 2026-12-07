package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * Steuert was passiert wenn ein Spieler ausscheidet (0 Herzen).
 *
 * Methoden (config: ausgeschieden.methode):
 *   KICK        – Spieler wird sofort gekickt (altes Verhalten)
 *   SPECTATOR   – Spieler wird in Spectator versetzt (optional mit Zeitlimit)
 *   TEMPBAN     – Spieler wird für konfigurierte Zeit gebannt
 *   PERMABAN    – Spieler wird permanent gebannt
 */
public class AusgeschiedenManager {

    public enum Methode { KICK, SPECTATOR, TEMPBAN, PERMABAN }

    private static final long DEFAULT_BAN_DURATION_MS = 7L * 24 * 60 * 60 * 1000;

    private final MinecraftHeldenPlugin plugin;
    private BukkitTask bannCheckTask;

    public AusgeschiedenManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
        starteBannCheck();
    }

    // ── Hauptmethode ─────────────────────────────────────────────────────────

    /**
     * Wird aufgerufen wenn ein Spieler ausscheidet.
     * Liest die config und wendet die korrekte Methode an.
     */
    public void handleAusscheiden(Player player) {
        SpielerDaten sd = plugin.getSpielerManager().get(player);
        if (sd == null) return;

        sd.setAusgeschieden(true);
        sd.setHerzen(0);
        sd.setBannBis(0L);

        Methode methode = getMethode();
        switch (methode) {
            case KICK      -> kick(player, sd);
            case SPECTATOR -> spectator(player, sd);
            case TEMPBAN   -> tempban(player, sd);
            case PERMABAN  -> permaban(player, sd);
        }

        plugin.getSpielerManager().speichern();
    }

    /**
     * Wie handleAusscheiden, aber für offline Spieler (nur Daten setzen).
     * Spieler wird beim nächsten Join behandelt.
     */
    public void handleAusscheidenOffline(SpielerDaten sd) {
        sd.setAusgeschieden(true);
        sd.setHerzen(0);
        sd.setBannBis(0L);

        Methode methode = getMethode();
        if (methode == Methode.TEMPBAN) {
            sd.setBannBis(bannEnde(cfg().getString("tempban.dauer", "7d")));
        } else if (methode == Methode.PERMABAN) {
            sd.setBannBis(-1L);
        } else if (methode == Methode.SPECTATOR
                && cfg().getBoolean("spectator.zeitlimit-aktiv", false)) {
            sd.setBannBis(bannEnde(cfg().getString("spectator.dauer", "7d")));
        }
        // KICK / SPECTATOR ohne Zeitlimit: wird beim nächsten Join behandelt.

        plugin.getSpielerManager().speichern();
    }

    // ── Methoden-Implementierungen ────────────────────────────────────────────

    private void kick(Player player, SpielerDaten sd) {
        String msg = farbe(cfg().getString("kick.nachricht",
            "§c§lDu bist AUSGESCHIEDEN!\n§r§7Du hast alle Herzen verloren!"));
        player.kickPlayer(msg);
    }

    private void spectator(Player player, SpielerDaten sd) {
        player.setGameMode(GameMode.SPECTATOR);

        String msg = farbe(cfg().getString("spectator.nachricht-beim-ausscheiden",
            "§c§lDu bist AUSGESCHIEDEN! §7Du wurdest in den Zuschauer-Modus versetzt."));
        player.sendMessage(msg);
        player.sendTitle("§c§lAUSGESCHIEDEN", "§7Du bist jetzt Zuschauer.", 10, 80, 20);

        // Chat-Sperre im Spectator?
        // (wird in PlayerChatListener geprüft falls aktiv – hier nur Gamemode setzen)

        // Zeitlimit?
        boolean zeitlimitAktiv = cfg().getBoolean("spectator.zeitlimit-aktiv", false);
        if (zeitlimitAktiv) {
            sd.setBannBis(bannEnde(cfg().getString("spectator.dauer", "7d")));
        } else {
            sd.setBannBis(0L);
        }
    }

    private void tempban(Player player, SpielerDaten sd) {
        sd.setBannBis(bannEnde(cfg().getString("tempban.dauer", "7d")));

        String restZeit = sd.getBannRestZeit();
        String msg = farbe(cfg().getString("tempban.kick-nachricht",
            "§c§lDu bist AUSGESCHIEDEN!\n§r§7Du wurdest für §e{zeit} §7gebannt.\n§7Versuche es danach erneut."))
            .replace("{zeit}", restZeit);
        player.kickPlayer(msg);
    }

    private void permaban(Player player, SpielerDaten sd) {
        sd.setBannBis(-1L);
        String msg = farbe(cfg().getString("permaban.kick-nachricht",
            "§c§lDu bist PERMANENT AUSGESCHIEDEN!\n§r§7Du hast alle Herzen verloren."));
        player.kickPlayer(msg);
    }

    // ── Login-Check ───────────────────────────────────────────────────────────

    /**
     * Wird von PlayerJoinListener aufgerufen.
     * Gibt true zurück wenn der Spieler geblockt/behandelt wurde (kick etc.).
     */
    public boolean pruefeBeimLogin(Player player) {
        SpielerDaten sd = plugin.getSpielerManager().get(player);
        if (sd == null || !sd.isAusgeschieden()) return false;

        if (!plugin.getConfig().getBoolean("spiel-aktiv", true)) return false;

        Methode methode = getMethode();

        switch (methode) {
            case KICK -> {
                String msg = farbe(cfg().getString("kick.nachricht",
                    "§c§lDu bist AUSGESCHIEDEN!\n§r§7Du hast alle Herzen verloren!"));
                player.kickPlayer(msg);
                return true;
            }
            case SPECTATOR -> {
                boolean zeitlimitAktiv = cfg().getBoolean("spectator.zeitlimit-aktiv", false);
                if (zeitlimitAktiv && sd.getBannBis() > 0) {
                    if (System.currentTimeMillis() >= sd.getBannBis()) {
                        // Zeitlimit abgelaufen → Comeback
                        handleComeback(player, sd);
                        return false;
                    }
                }
                // Spectator anwenden
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!player.isOnline()) return;
                    player.setGameMode(GameMode.SPECTATOR);
                    String msg = farbe(cfg().getString("spectator.nachricht-beim-login",
                        "§c§lDu bist ausgeschieden. §7Du bist im Zuschauer-Modus."));
                    if (zeitlimitAktiv && sd.getBannBis() > 0) {
                        msg += " §8(Noch: §e" + sd.getBannRestZeit() + "§8)";
                    }
                    player.sendMessage(msg);
                }, 20L);
                return false; // nicht kicken, nur Spectator setzen
            }
            case TEMPBAN -> {
                if (!sd.isTempGebannt()) {
                    // Bann abgelaufen → Comeback
                    handleComeback(player, sd);
                    return false;
                }
                String msg = farbe(cfg().getString("tempban.kick-nachricht",
                    "§c§lDu bist AUSGESCHIEDEN!\n§r§7Du wurdest für §e{zeit} §7gebannt.\n§7Versuche es danach erneut."))
                    .replace("{zeit}", sd.getBannRestZeit());
                player.kickPlayer(msg);
                return true;
            }
            case PERMABAN -> {
                if (!sd.isPermaBan()) return false; // kein Permaban-Eintrag → durchlassen
                String msg = farbe(cfg().getString("permaban.kick-nachricht",
                    "§c§lDu bist PERMANENT AUSGESCHIEDEN!\n§r§7Du hast alle Herzen verloren."));
                player.kickPlayer(msg);
                return true;
            }
        }
        return false;
    }

    // ── Comeback ──────────────────────────────────────────────────────────────

    private void handleComeback(Player player, SpielerDaten sd) {
        boolean comebackAktiv = cfg().getBoolean("comeback.aktiv", true);
        int comebackHerzen    = cfg().getInt("comeback.herzen", 1);

        sd.setBannBis(0L);
        sd.setAusgeschieden(false);
        sd.setAufLinkedHeart(false);

        int startHerzen = Math.max(0, plugin.getConfig().getInt("start-herzen", 3));
        sd.setMaxHerzen(startHerzen);
        if (comebackAktiv) {
            int herzen = Math.max(0, Math.min(comebackHerzen, startHerzen));
            sd.setHerzen(herzen);
        } else {
            // Voll zurücksetzen
            sd.setHerzen(startHerzen);
        }

        plugin.getSpielerManager().speichern();

        String msg = farbe(cfg().getString("comeback.nachricht",
            "§a§lWillkommen zurück! §7Du startest mit §e{herzen} §7Herzen neu."))
            .replace("{herzen}", String.valueOf(sd.getHerzen()));

        // Auf Main-Thread verzögert senden (Spieler ist noch im Join-Prozess)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            if (player.getGameMode() == GameMode.SPECTATOR)
                player.setGameMode(GameMode.SURVIVAL);
            player.sendMessage(msg);
            player.sendTitle("§a§lWILLKOMMEN ZURÜCK", "§7" + sd.getHerzen() + " Herz(en) verfügbar", 10, 60, 20);
            plugin.getActionBarManager().sofortAktualisieren(player);
        }, 20L);
    }

    // ── Admin: Unban ──────────────────────────────────────────────────────────

    /**
     * Admin-Befehl: /mh unban <Spieler>
     * Hebt Bann auf und setzt Comeback-Herzen.
     */
    public boolean unban(String name) {
        SpielerDaten sd = plugin.getSpielerManager().get(name);
        if (sd == null) return false;

        sd.setBannBis(0L);
        sd.setAusgeschieden(false);
        sd.setAufLinkedHeart(false);

        boolean comebackAktiv = cfg().getBoolean("comeback.aktiv", true);
        int comebackHerzen    = cfg().getInt("comeback.herzen", 1);
        int startHerzen       = Math.max(0, plugin.getConfig().getInt("start-herzen", 3));

        sd.setMaxHerzen(startHerzen);
        sd.setHerzen(comebackAktiv
            ? Math.max(0, Math.min(comebackHerzen, startHerzen))
            : startHerzen);

        plugin.getSpielerManager().speichern();

        // Online? Dann direkt behandeln
        Player online = plugin.getSpielerManager().getOnlinePlayer(sd);
        if (online != null) {
            if (online.getGameMode() == GameMode.SPECTATOR)
                online.setGameMode(GameMode.SURVIVAL);
            String msg = farbe(cfg().getString("comeback.nachricht",
                "§a§lWillkommen zurück! §7Du startest mit §e{herzen} §7Herzen neu."))
                .replace("{herzen}", String.valueOf(sd.getHerzen()));
            online.sendMessage(msg);
            plugin.getActionBarManager().sofortAktualisieren(online);
        }
        return true;
    }

    // ── Hintergrund-Task: abgelaufene Temp-Bans prüfen ───────────────────────

    private void starteBannCheck() {
        // Alle 60 Sekunden prüfen ob Bann-Zeit abgelaufen (für Online-Spectator-Spieler)
        bannCheckTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!plugin.getConfig().getBoolean("spiel-aktiv", true)) return;
            Methode m = getMethode();
            if (m != Methode.SPECTATOR && m != Methode.TEMPBAN) return;

            for (Player p : Bukkit.getOnlinePlayers()) {
                SpielerDaten sd = plugin.getSpielerManager().get(p);
                if (sd == null || !sd.isAusgeschieden()) continue;
                if (sd.getBannBis() <= 0) continue;
                if (System.currentTimeMillis() >= sd.getBannBis()) {
                    // Abgelaufen → Comeback
                    handleComeback(p, sd);
                }
            }
        }, 1200L, 1200L); // alle 60s
    }

    public void stop() {
        if (bannCheckTask != null) bannCheckTask.cancel();
    }

    // ── Helfer ────────────────────────────────────────────────────────────────

    private ConfigurationSection cfg() {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("ausgeschieden");
        if (sec == null) {
            // Fallback: leere Section erzeugen damit keine NPE
            plugin.getConfig().createSection("ausgeschieden");
            sec = plugin.getConfig().getConfigurationSection("ausgeschieden");
        }
        return sec;
    }

    public Methode getMethode() {
        String raw = cfg().getString("methode", "KICK");
        if (raw == null) return Methode.KICK;
        try { return Methode.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException e) { return Methode.KICK; }
    }

    /**
     * Parst Zeitangaben wie "7d", "12h", "30m", "45s" → Millisekunden.
     * Kombinationen wie "1d12h" werden nicht unterstützt.
     */
    public static long parseDauer(String input) {
        if (input == null || input.isBlank()) return DEFAULT_BAN_DURATION_MS;

        String value = input.trim().toLowerCase(java.util.Locale.ROOT);
        long multiplier = 1000L;
        char suffix = value.charAt(value.length() - 1);
        if (suffix < '0' || suffix > '9') {
            value = value.substring(0, value.length() - 1).trim();
            multiplier = switch (suffix) {
                case 's' -> 1000L;
                case 'm' -> 60_000L;
                case 'h' -> 3_600_000L;
                case 'd' -> 86_400_000L;
                default -> 0L;
            };
        }

        if (multiplier == 0L || value.isEmpty()) return DEFAULT_BAN_DURATION_MS;
        try {
            long amount = Long.parseLong(value);
            if (amount <= 0L) return DEFAULT_BAN_DURATION_MS;
            return Math.multiplyExact(amount, multiplier);
        } catch (NumberFormatException | ArithmeticException e) {
            return DEFAULT_BAN_DURATION_MS;
        }
    }

    private static long bannEnde(String dauer) {
        try {
            return Math.addExact(System.currentTimeMillis(), parseDauer(dauer));
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    private String farbe(String s) {
        return s == null ? "" : s.replace("&", "§");
    }
}