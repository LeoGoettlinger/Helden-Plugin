package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Random;

public class CountdownManager {

    private final MinecraftHeldenPlugin plugin;
    private final Random random = new Random();

    private BukkitTask countdownTask;
    private BossBar bossBar;
    private int verbleibend; // Sekunden
    private int gesamtDauer; // Gesamtdauer des aktuellen Countdowns (für BossBar-Fortschritt)
    private boolean laeuft = false;

    public CountdownManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    // ── Countdown starten ────────────────────────────────────────────────────

    public boolean starten() {
        if (laeuft) return false;

        verbleibend = Math.max(1, Math.min(3600, plugin.getConfig().getInt("countdown.dauer", 120)));
        gesamtDauer = verbleibend; // einmalig festhalten – nicht durch Config-Reload überschreibbar
        laeuft = true;

        // Bossbar erstellen
        BarColor farbe = parseFarbe(plugin.getConfig().getString("countdown.bossbar-farbe", "RED"));
        bossBar = Bukkit.createBossBar("", farbe, BarStyle.SOLID);
        bossBar.setVisible(true);

        // Allen online Spielern die Bossbar zeigen
        for (Player p : Bukkit.getOnlinePlayers()) {
            bossBar.addPlayer(p);
        }

        // Start-Nachricht
        String startMsg = plugin.getConfig()
            .getString("countdown.start-nachricht",
                "§6§lDer Countdown läuft! Ihr werdet in {zeit} verteilt!")
            .replace("{zeit}", formatZeit(verbleibend));
        Bukkit.broadcastMessage(startMsg);

        // Tick-Task (jede Sekunde)
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (verbleibend <= 0) {
                beenden();
                return;
            }

            // Bossbar aktualisieren
            aktualisiereBar();

            // Countdown-Sounds bei bestimmten Sekunden
            if (verbleibend <= 10) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.5f);
                }
            }
            if (verbleibend == 60 || verbleibend == 30 || verbleibend == 10) {
                Bukkit.broadcastMessage(plugin.getConfig()
                    .getString("prefix", "§8[§cHelden§8] §r")
                    + "§eNoch §6§l" + formatZeit(verbleibend) + " §ebis zum Start!");
            }

            verbleibend--;
        }, 0L, 20L);

        return true;
    }

    public boolean stoppen() {
        boolean warAktiv = laeuft;
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
        if (bossBar != null) {
            bossBar.removeAll();
            bossBar.setVisible(false);
            bossBar = null;
        }
        laeuft = false;
        if (warAktiv) {
            Bukkit.broadcastMessage(plugin.getConfig()
                .getString("prefix", "§8[§cHelden§8] §r")
                + "§cCountdown abgebrochen.");
        }
        return warAktiv;
    }

    private void beenden() {
        if (countdownTask != null) countdownTask.cancel();
        laeuft = false;

        // Das beendete Bossbar-Objekt festhalten: Ein neuer Countdown darf nicht
        // durch den verzögerten Cleanup dieses Countdowns entfernt werden.
        BossBar beendeteBar = bossBar;
        if (beendeteBar != null) {
            beendeteBar.setProgress(0);
            beendeteBar.setTitle("§a§lLOS GEHT'S!");
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                beendeteBar.removeAll();
                beendeteBar.setVisible(false);
                if (bossBar == beendeteBar) bossBar = null;
            }, 60L);
        }

        // TP-Nachricht
        String tpMsg = plugin.getConfig()
            .getString("countdown.tp-nachricht", "§a§lLos geht's! Ihr wurdet verteilt!");
        Bukkit.broadcastMessage(tpMsg);

        // Sound für alle
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }

        // Random-TP ausführen (1 Tick verzögert damit Nachricht zuerst ankommt)
        Bukkit.getScheduler().runTaskLater(plugin, this::randomTpAlle, 5L);
    }

    // ── Random-TP ────────────────────────────────────────────────────────────

    private void randomTpAlle() {
        String weltName = plugin.getConfig().getString("randomtp.welt", "world");
        World welt      = Bukkit.getWorld(weltName);

        if (welt == null) {
            plugin.getLogger().warning("Random-TP: Welt '" + weltName + "' nicht gefunden!");
            Bukkit.broadcastMessage(plugin.getConfig()
                .getString("prefix", "§8[§cHelden§8] §r")
                + "§cFehler: Welt nicht gefunden!");
            return;
        }

        int radius  = Math.max(0, Math.min(30_000, plugin.getConfig().getInt("randomtp.radius", 5000)));
        int centerX = plugin.getConfig().getInt("randomtp.center-x", 0);
        int centerZ = plugin.getConfig().getInt("randomtp.center-z", 0);

        for (Player player : Bukkit.getOnlinePlayers()) {
            Location ziel = findenSicherenSpot(welt, centerX, centerZ, radius);
            if (ziel == null) {
                plugin.getLogger().warning("Kein sicherer Spot für " + player.getName() + " gefunden!");
                player.sendMessage(plugin.getConfig()
                    .getString("prefix", "§8[§cHelden§8] §r")
                    + "§cKonnte keinen sicheren Punkt für dich finden.");
                continue;
            }

            // Spieler teleportieren
            player.teleport(ziel);
            player.sendMessage(plugin.getConfig()
                .getString("prefix", "§8[§cHelden§8] §r")
                + "§7Du wurdest teleportiert! Koordinaten: §e"
                + ziel.getBlockX() + "§7, §e" + ziel.getBlockZ());
        }
    }

    /**
     * Findet einen sicheren Teleport-Spot:
     * - Fester Boden (kein Wasser, kein Void, keine Lava)
     * - Mindestens 2 Blöcke Luft darüber (Spieler passt rein)
     * - Kein freier Fall darunter (keine Klippe)
     * - Nicht im Ozean
     */
    private Location findenSicherenSpot(World welt, int centerX, int centerZ, int radius) {
        int maxVersuche = Math.max(1, Math.min(1000, plugin.getConfig().getInt("randomtp.max-versuche", 50)));

        for (int versuch = 0; versuch < maxVersuche; versuch++) {
            // Zufällige Position im Kreis
            double winkel    = random.nextDouble() * 2 * Math.PI;
            double distanz   = Math.sqrt(random.nextDouble()) * radius; // gleichmäßig verteilt
            int x = centerX + (int) (Math.cos(winkel) * distanz);
            int z = centerZ + (int) (Math.sin(winkel) * distanz);

            // Höchsten soliden Block finden
            int y = welt.getHighestBlockYAt(x, z);
            Location loc = new Location(welt, x + 0.5, y + 1, z + 0.5);

            // Sicherheitsprüfungen
            if (!istSicherSpot(welt, x, y, z)) continue;

            // Blickrichtung zufällig
            loc.setYaw(random.nextFloat() * 360);
            loc.setPitch(0);
            return loc;
        }

        return null; // Kein sicherer Spot gefunden
    }

    private boolean istSicherSpot(World welt, int x, int y, int z) {
        // Block unter dem Spieler
        Material boden = welt.getBlockAt(x, y, z).getType();

        // Kein Wasser, Lava, Luft oder Void als Boden
        if (!boden.isSolid()) return false;
        if (boden == Material.ICE || boden == Material.FROSTED_ICE) return false;
        if (boden == Material.MAGMA_BLOCK) return false;
        if (boden == Material.LAVA) return false;
        if (boden == Material.CACTUS) return false;

        // Spieler-Position (y+1 und y+2 müssen Luft sein)
        Material spielerBlock1 = welt.getBlockAt(x, y + 1, z).getType();
        Material spielerBlock2 = welt.getBlockAt(x, y + 2, z).getType();
        if (!spielerBlock1.isAir()) return false;
        if (!spielerBlock2.isAir()) return false;

        // Kein Wasser in der Nähe (kein Ozean-Spawn)
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Material nachbar = welt.getBlockAt(x + dx, y, z + dz).getType();
                if (nachbar == Material.WATER || nachbar == Material.LAVA) return false;
            }
        }

        // Verhindere Spawn auf dünnem Überhang über Luft oder Wasser.
        Material unterBoden = welt.getBlockAt(x, y - 1, z).getType();
        if (!unterBoden.isSolid() && unterBoden != Material.WATER) return false;

        return true;
    }

    // ── Bossbar aktualisieren ─────────────────────────────────────────────────

    private void aktualisiereBar() {
        if (bossBar == null) return;

        // gesamtDauer statt plugin.getConfig().getInt("countdown.dauer") –
        // verhindert falschen Fortschritt wenn Config nach /countdown start <Sek> neu eingelesen wird
        double fortschritt = (double) verbleibend / gesamtDauer;
        bossBar.setProgress(Math.max(0, Math.min(1, fortschritt)));

        String titelVorlage = plugin.getConfig()
            .getString("countdown.bossbar-titel", "§c§lSpiel startet in: §e{zeit}");
        String titel = titelVorlage.replace("{zeit}", formatZeit(verbleibend));

        // Farbe ändert sich je nach verbleibender Zeit
        if (verbleibend <= 10) {
            bossBar.setColor(BarColor.RED);
        } else if (verbleibend <= 30) {
            bossBar.setColor(BarColor.YELLOW);
        } else {
            bossBar.setColor(parseFarbe(
                plugin.getConfig().getString("countdown.bossbar-farbe", "RED")));
        }

        bossBar.setTitle(titel);

        // Neue Spieler die joinen automatisch zur Bossbar hinzufügen
        for (Player p : Bukkit.getOnlinePlayers()) {
            bossBar.addPlayer(p);
        }
    }

    // ── Neue Spieler zur Bossbar hinzufügen ──────────────────────────────────

    public void spielerHinzufuegen(Player player) {
        if (laeuft && bossBar != null) {
            bossBar.addPlayer(player);
        }
    }

    // ── Helfer ───────────────────────────────────────────────────────────────

    private String formatZeit(int sekunden) {
        sekunden = Math.max(0, sekunden);
        int min = sekunden / 60;
        int sek = sekunden % 60;
        if (min > 0) {
            return min + ":" + String.format("%02d", sek);
        }
        return sek + "s";
    }

    private BarColor parseFarbe(String farbe) {
        try { return BarColor.valueOf(farbe.toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException e) { return BarColor.RED; }
    }

    public boolean isLaeuft()      { return laeuft; }
    public int getVerbleibend()    { return verbleibend; }
    public String getZeitString()  { return formatZeit(verbleibend); }
}
