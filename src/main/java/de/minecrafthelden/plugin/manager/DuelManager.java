package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public class DuelManager {

    private final MinecraftHeldenPlugin plugin;

    private final Map<UUID, DuelRequest> offeneRequests = new HashMap<>();
    private final Map<UUID, AktivesDuel> aktiveDuels    = new HashMap<>();
    private final Map<UUID, DuelCountdown> countdowns   = new HashMap<>();
    private final Map<UUID, Location> pendingReturns    = new HashMap<>();

    public DuelManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    public void stop() {
        for (DuelRequest request : offeneRequests.values()) request.cancel();
        offeneRequests.clear();

        for (DuelCountdown countdown : new HashSet<>(countdowns.values())) {
            abbrecheCountdown(countdown, null);
        }

        for (AktivesDuel duel : new HashSet<>(aktiveDuels.values())) {
            BossBar bar = duel.getBossBar();
            if (bar != null) {
                bar.removeAll();
                bar.setVisible(false);
            }
            if (duel instanceof TeamDuelProxy) continue;
            restoreOnlinePlayer(duel.uuid1, duel.getPosGewinner(duel.uuid1));
            restoreOnlinePlayer(duel.uuid2, duel.getPosGewinner(duel.uuid2));
        }
        aktiveDuels.clear();

        pendingReturns.forEach(this::restoreOnlinePlayer);
        pendingReturns.clear();
    }

    private void restoreOnlinePlayer(UUID uuid, Location location) {
        if (uuid == null || location == null) return;
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline() && !player.isDead()) player.teleport(location);
    }

    // ── Request ───────────────────────────────────────────────────────────────

    public boolean sendeRequest(Player requester, Player ziel) {
        String pre = prefix();

        if (!plugin.getConfig().getBoolean("duels.aktiv", true)) {
            requester.sendMessage(pre + "§cDuels sind deaktiviert."); return false;
        }
        if (requester.equals(ziel)) {
            requester.sendMessage(pre + "§cDu kannst dich nicht selbst herausfordern."); return false;
        }
        if (isImDuel(requester) || isImDuel(ziel)
                || plugin.getTeamDuelManager().isImTeamDuel(requester)
                || plugin.getTeamDuelManager().isImTeamDuel(ziel)) {
            requester.sendMessage(pre + "§cEiner von euch ist bereits in einem Duel."); return false;
        }
        if (plugin.getCombatManager().isImCombat(requester)) {
            requester.sendMessage(pre + "§cDu bist im Combat! Warte bis der Combat endet."); return false;
        }

        SpielerDaten sd = plugin.getSpielerManager().get(requester);
        if (sd == null || sd.isAusgeschieden()) {
            requester.sendMessage(pre + "§cDu bist ausgeschieden und kannst keine Duelle mehr machen."); return false;
        }
        SpielerDaten sdZiel = plugin.getSpielerManager().get(ziel);
        if (sdZiel != null && sdZiel.isAusgeschieden()) {
            requester.sendMessage(pre + "§e" + ziel.getName() + " §cist ausgeschieden!"); return false;
        }
        if (sd.getDuelAnzahl() <= 0) {
            requester.sendMessage(pre + "§cDu hast keine Duelle mehr übrig!"); return false;
        }
        if (offeneRequests.values().stream()
                .anyMatch(open -> open.getZielUuid().equals(ziel.getUniqueId()))) {
            requester.sendMessage(pre + "§cDieser Spieler hat bereits eine offene Duel-Anfrage.");
            return false;
        }

        // Alten Request canceln
        DuelRequest alter = offeneRequests.get(requester.getUniqueId());
        if (alter != null) alter.cancel();

        int timeout        = Math.max(1, Math.min(3600, plugin.getConfig().getInt("duels.request-timeout", 60)));
        int countdownDauer = Math.max(1, Math.min(3600, plugin.getConfig().getInt("duels.countdown-dauer", 60)));
        int verbleibendeDuels = sd.getDuelAnzahl();
        Location duelSpawn = getDuelSpawn();

        DuelRequest request = new DuelRequest(requester.getUniqueId(), ziel.getUniqueId());
        BukkitTask expireTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (offeneRequests.get(requester.getUniqueId()) == request) {
                offeneRequests.remove(requester.getUniqueId());
                if (requester.isOnline()) requester.sendMessage(pre + "§7Dein Duel-Request an §e" + ziel.getName() + " §7ist abgelaufen.");
                if (ziel.isOnline())      ziel.sendMessage(pre + "§7Der Duel-Request von §e" + requester.getName() + " §7ist abgelaufen.");
            }
        }, timeout * 20L);
        request.setExpireTask(expireTask);
        offeneRequests.put(requester.getUniqueId(), request);

        // Bestätigung an Requester
        requester.sendMessage(pre + "§7Duel-Request an §e" + ziel.getName() + " §7gesendet!");

        // Vollständige Info an Ziel
        String spawnInfo = "§7x=" + (int)duelSpawn.getX() + " y=" + (int)duelSpawn.getY() + " z=" + (int)duelSpawn.getZ();
        int tpVerzoegerung = plugin.getConfig().getInt("duels.gewinner-tp-verzoegerung", 90);

        ziel.sendMessage("§8§m================================");
        ziel.sendMessage("§e§l⚔ DUEL-ANFRAGE von §6" + requester.getName());
        ziel.sendMessage("§8§m================================");
        ziel.sendMessage("§7➜ §a/duels accept §7zum Annehmen");
        ziel.sendMessage("§7➜ §c/duels decline §7zum Ablehnen");
        ziel.sendMessage("§8§m--------------------------------");
        ziel.sendMessage("§e§lWie funktionieren Duelle?");
        ziel.sendMessage("§7• Der Requester §8(§e" + requester.getName() + "§8) §7verliert §e1 Duel §7bei Accept");
        ziel.sendMessage("  §8(Er hat noch §e" + verbleibendeDuels + " §7Duelle übrig)");
        ziel.sendMessage("§7• Ihr werdet zum Duel-Spawn teleportiert §8(" + spawnInfo + "§8)");
        ziel.sendMessage("§7• Countdown vor Start: §e" + formatZeit(countdownDauer));
        ziel.sendMessage("§7• Wer den anderen tötet §7gewinnt");
        ziel.sendMessage("§7• §c§lKein Herz-Verlust §7– nur ein normaler Tod");
        ziel.sendMessage("§7• Deine Items bleiben am Duel-Spawn liegen");
        ziel.sendMessage("  §8(Der Gewinner kann sie looten!)");
        ziel.sendMessage("§7• Der Gewinner wird nach §e" + formatZeit(tpVerzoegerung) + " §7zurück teleportiert");
        ziel.sendMessage("§7• Dieser Request läuft in §e" + timeout + "s §7ab");
        ziel.sendMessage("§8§m================================");
        ziel.playSound(ziel.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1f);
        return true;
    }

    public boolean acceptRequest(Player ziel) {
        String pre = prefix();

        DuelRequest request = null;
        UUID requesterUuid  = null;
        for (Map.Entry<UUID, DuelRequest> e : offeneRequests.entrySet()) {
            if (e.getValue().getZielUuid().equals(ziel.getUniqueId())) {
                request = e.getValue(); requesterUuid = e.getKey(); break;
            }
        }

        if (request == null) { ziel.sendMessage(pre + "§cDu hast keinen offenen Duel-Request."); return false; }

        Player requester = Bukkit.getPlayer(requesterUuid);
        if (requester == null || !requester.isOnline()) {
            offeneRequests.remove(requesterUuid);
            ziel.sendMessage(pre + "§cDer Anfragende ist nicht mehr online."); return false;
        }

        request.cancel();
        offeneRequests.remove(requesterUuid);

        // Prüfungen zum Zeitpunkt des Annehmens
        if (!plugin.getConfig().getBoolean("duels.aktiv", true)) {
            ziel.sendMessage(pre + "§cDuels sind deaktiviert.");
            requester.sendMessage(pre + "§cDas Duel kann nicht gestartet werden.");
            return false;
        }
        if (isImDuel(ziel) || isImDuel(requester)
                || plugin.getTeamDuelManager().isImTeamDuel(ziel)
                || plugin.getTeamDuelManager().isImTeamDuel(requester)) {
            ziel.sendMessage(pre + "§cEiner von euch ist bereits in einem Duel.");
            requester.sendMessage(pre + "§cEiner von euch ist bereits in einem Duel.");
            return false;
        }
        if (plugin.getCombatManager().isImCombat(ziel)) {
            ziel.sendMessage(pre + "§cDu bist im Combat! Warte bis der Combat endet.");
            requester.sendMessage(pre + "§e" + ziel.getName() + " §cist im Combat und kann das Duel nicht annehmen.");
            return false;
        }
        if (plugin.getCombatManager().isImCombat(requester)) {
            requester.sendMessage(pre + "§cDu bist im Combat! Das Duel kann nicht gestartet werden.");
            ziel.sendMessage(pre + "§cDas Duel kann nicht gestartet werden.");
            return false;
        }
        SpielerDaten sdZiel = plugin.getSpielerManager().get(ziel);
        if (sdZiel != null && sdZiel.isAusgeschieden()) {
            ziel.sendMessage(pre + "§cDu bist ausgeschieden und kannst keine Duelle annehmen.");
            requester.sendMessage(pre + "§e" + ziel.getName() + " §cist ausgeschieden!");
            return false;
        }

        SpielerDaten sdReq = plugin.getSpielerManager().get(requester);
        if (sdReq == null || sdReq.isAusgeschieden() || sdReq.getDuelAnzahl() <= 0) {
            requester.sendMessage(pre + "§cDu hast keine Duelle mehr übrig!");
            ziel.sendMessage(pre + "§cDas Duel kann nicht gestartet werden."); return false;
        }

        sdReq.setDuelAnzahl(sdReq.getDuelAnzahl() - 1);
        plugin.getSpielerManager().speichern();

        requester.sendMessage(pre + "§e" + ziel.getName() + " §7hat das Duel §aakzeptiert§7! Noch §e" + sdReq.getDuelAnzahl() + " §7Duelle übrig.");
        ziel.sendMessage(pre + "§7Du hast das Duel gegen §e" + requester.getName() + " §7akzeptiert!");

        starteCountdown(requester, ziel, true);
        return true;
    }

    public boolean declineRequest(Player ziel) {
        String pre = prefix();
        UUID requesterUuid = null;
        for (Map.Entry<UUID, DuelRequest> e : offeneRequests.entrySet()) {
            if (e.getValue().getZielUuid().equals(ziel.getUniqueId())) { requesterUuid = e.getKey(); break; }
        }
        if (requesterUuid == null) { ziel.sendMessage(pre + "§cDu hast keinen offenen Duel-Request."); return false; }

        DuelRequest req = offeneRequests.remove(requesterUuid);
        if (req != null) req.cancel();

        Player requester = Bukkit.getPlayer(requesterUuid);
        ziel.sendMessage(pre + "§7Du hast das Duel §cabgelehnt§7.");
        if (requester != null) requester.sendMessage(pre + "§e" + ziel.getName() + " §7hat dein Duel §cabgelehnt§7.");
        return true;
    }

    // ── Countdown ─────────────────────────────────────────────────────────────

    /** Öffentliche Methode für Force-Duel (kein Request nötig, kein DuelAnzahl-Abzug). */
    public void starteCountdownPublic(Player p1, Player p2) {
        starteCountdown(p1, p2, false);
    }

    private void starteCountdown(Player p1, Player p2, boolean duelAnzahlAbgezogen) {
        int dauer = Math.max(1, Math.min(3600, plugin.getConfig().getInt("duels.countdown-dauer", 60)));
        BarColor farbe = CombatManager.parseFarbe(
            plugin.getConfig().getString("duels.countdown-farbe", "YELLOW"));

        Location pos1 = p1.getLocation().clone();
        Location pos2 = p2.getLocation().clone();
        Location duelSpawn = getDuelSpawn();
        BossBar bar = Bukkit.createBossBar("", farbe, BarStyle.SOLID);
        bar.addPlayer(p1);
        bar.addPlayer(p2);
        bar.setVisible(true);

        if (!p1.teleport(duelSpawn) || !p2.teleport(duelSpawn)) {
            bar.removeAll();
            bar.setVisible(false);
            p1.teleport(pos1);
            p2.teleport(pos2);
            if (duelAnzahlAbgezogen) refundDuelAnzahl(p1.getUniqueId());
            p1.sendMessage(prefix() + "§cDas Duel konnte nicht gestartet werden (Teleport abgebrochen).");
            p2.sendMessage(prefix() + "§cDas Duel konnte nicht gestartet werden (Teleport abgebrochen).");
            return;
        }

        DuelCountdown countdown = new DuelCountdown(p1, p2, pos1, pos2, bar, duelAnzahlAbgezogen);
        countdowns.put(p1.getUniqueId(), countdown);
        countdowns.put(p2.getUniqueId(), countdown);
        final int[] sekunden = {dauer};
        countdown.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!p1.isOnline() || !p2.isOnline()) {
                Player offline = !p1.isOnline() ? p1 : p2;
                abbrecheCountdown(countdown,
                    prefix() + "§7Das Duel wurde abgebrochen – §e" + offline.getName() + " §7ist offline gegangen.");
                return;
            }
            if (sekunden[0] <= 0) {
                beendeCountdown(countdown);
                starteDuelCombat(p1, p2, pos1, pos2);
                return;
            }
            bar.setProgress(Math.max(0, Math.min(1, (double) sekunden[0] / dauer)));
            bar.setTitle("§e§lDuel startet in: §f" + formatZeit(sekunden[0]));
            if (sekunden[0] <= 5) {
                for (Player player : new Player[]{p1, p2}) {
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
                }
            }
            sekunden[0]--;
        }, 0L, 20L);
    }

    private void beendeCountdown(DuelCountdown countdown) {
        if (countdown.beendet) return;
        countdown.beendet = true;
        countdowns.remove(countdown.p1.getUniqueId(), countdown);
        countdowns.remove(countdown.p2.getUniqueId(), countdown);
        if (countdown.task != null) countdown.task.cancel();
        countdown.bar.removeAll();
        countdown.bar.setVisible(false);
    }

    private void abbrecheCountdown(DuelCountdown countdown, String nachricht) {
        abbrecheCountdown(countdown, nachricht, null);
    }

    private void abbrecheCountdown(DuelCountdown countdown, String nachricht, UUID quitterUuid) {
        if (countdown.beendet) return;
        beendeCountdown(countdown);
        restorePosition(countdown.p1, countdown.pos1,
            countdown.p1.getUniqueId().equals(quitterUuid));
        restorePosition(countdown.p2, countdown.pos2,
            countdown.p2.getUniqueId().equals(quitterUuid));
        plugin.getItemLimitManager().resetteDuelZaehler(countdown.p1.getUniqueId());
        plugin.getItemLimitManager().resetteDuelZaehler(countdown.p2.getUniqueId());
        if (countdown.duelAnzahlAbgezogen) refundDuelAnzahl(countdown.p1.getUniqueId());
        if (nachricht != null) {
            if (countdown.p1.isOnline()) countdown.p1.sendMessage(nachricht);
            if (countdown.p2.isOnline()) countdown.p2.sendMessage(nachricht);
        }
    }

    private void refundDuelAnzahl(UUID requesterUuid) {
        SpielerDaten requesterData = plugin.getSpielerManager().get(requesterUuid);
        if (requesterData == null) return;
        requesterData.setDuelAnzahl(requesterData.getDuelAnzahl() + 1);
        plugin.getSpielerManager().speichern();
    }

    private void restorePosition(Player player, Location location, boolean leaving) {
        if (!leaving && player.isOnline() && !player.isDead()) {
            player.teleport(location);
        } else {
            pendingReturns.put(player.getUniqueId(), location.clone());
        }
    }

    public boolean isInCountdown(Player player) {
        return countdowns.containsKey(player.getUniqueId());
    }

    public boolean cancelCountdown(Player player, String reason) {
        return cancelCountdown(player, reason, false);
    }

    public boolean cancelCountdownOnQuit(Player player, String reason) {
        return cancelCountdown(player, reason, true);
    }

    public boolean cancelCountdownOnDeath(Player player, String reason) {
        return cancelCountdown(player, reason, true);
    }

    private boolean cancelCountdown(Player player, String reason, boolean forcePendingReturn) {
        DuelCountdown countdown = countdowns.get(player.getUniqueId());
        if (countdown == null) return false;
        abbrecheCountdown(countdown, reason,
            forcePendingReturn ? player.getUniqueId() : null);
        return true;
    }

    public void returnPending(Player player) {
        UUID uuid = player.getUniqueId();
        Location location = pendingReturns.get(uuid);
        if (location == null || !player.isOnline() || player.isDead()) return;
        pendingReturns.remove(uuid);
        player.teleport(location);
    }

    public Location consumePendingReturn(UUID uuid) {
        return pendingReturns.remove(uuid);
    }

    public void queuePendingReturn(UUID uuid, Location location) {
        if (uuid != null && location != null) pendingReturns.put(uuid, location.clone());
    }

    // ── Duel Combat ───────────────────────────────────────────────────────────

    private void starteDuelCombat(Player p1, Player p2, Location pos1, Location pos2) {
        String pre = prefix();
        AktivesDuel duel = new AktivesDuel(p1.getUniqueId(), p2.getUniqueId(), pos1, pos2);

        BossBar bar = Bukkit.createBossBar(
            plugin.getConfig().getString("duels.duel-combat-titel", "§9§lDuel Combat"),
            CombatManager.parseFarbe(plugin.getConfig().getString("duels.duel-combat-farbe", "BLUE")),
            BarStyle.SOLID);
        bar.setProgress(1.0);
        bar.addPlayer(p1);
        bar.addPlayer(p2);
        bar.setVisible(true);
        duel.setBossBar(bar);

        aktiveDuels.put(p1.getUniqueId(), duel);
        aktiveDuels.put(p2.getUniqueId(), duel);

        // Duel-Nutzungs-Zähler zurücksetzen
        plugin.getItemLimitManager().resetteDuelZaehler(p1);
        plugin.getItemLimitManager().resetteDuelZaehler(p2);

        // Warnung im Chat
        if (plugin.getConfig().getBoolean("duels.warnung", true)) {
            Location spawn = getDuelSpawn();
            String spawnInfo = "x=" + (int)spawn.getX() + " y=" + (int)spawn.getY() + " z=" + (int)spawn.getZ();
            int tpVerzoegerung = plugin.getConfig().getInt("duels.gewinner-tp-verzoegerung", 90);
            for (Player p : new Player[]{p1, p2}) {
                p.sendMessage("§8§m================================");
                p.sendMessage("§a§l⚔ DUEL GESTARTET!");
                p.sendMessage("§8§m================================");
                p.sendMessage("§7• Töte §e" + (p.equals(p1) ? p2.getName() : p1.getName()) + " §7um zu gewinnen");
                p.sendMessage("§7• §c§lKein Herz-Verlust §7bei Tod");
                p.sendMessage("§7• Deine Items bleiben bei Tod am Spawn §8(" + spawnInfo + "§8)");
                p.sendMessage("§7• Der Gewinner wird nach §e" + formatZeit(tpVerzoegerung) + " §7zurück teleportiert");
                p.sendMessage("§7• Verlassen = Niederlage");
                p.sendMessage("§8§m================================");
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
            }
        } else {
            p1.sendMessage(pre + "§a§lDuel gestartet! §7Kämpfe gegen §e" + p2.getName() + "§7!");
            p2.sendMessage(pre + "§a§lDuel gestartet! §7Kämpfe gegen §e" + p1.getName() + "§7!");
        }
    }

    // ── Duel beenden ──────────────────────────────────────────────────────────

    public void beendeDuel(Player gewinner, Player verlierer) {
        AktivesDuel duel = aktiveDuels.get(gewinner.getUniqueId());
        if (duel == null) return;

        String pre = prefix();
        BossBar bar = duel.getBossBar();
        if (bar != null) { bar.removeAll(); bar.setVisible(false); }

        aktiveDuels.remove(gewinner.getUniqueId());
        aktiveDuels.remove(verlierer.getUniqueId());

        // Duel-Zähler zurücksetzen
        plugin.getItemLimitManager().resetteDuelZaehler(gewinner);
        plugin.getItemLimitManager().resetteDuelZaehler(verlierer);

        // ── Stats eintragen ──
        String ts = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date());
        de.minecrafthelden.plugin.model.SpielerDaten sdG = plugin.getSpielerManager().get(gewinner);
        de.minecrafthelden.plugin.model.SpielerDaten sdV = plugin.getSpielerManager().get(verlierer);
        if (sdG != null) sdG.addDuelEintrag(ts + " | SIEG gegen " + verlierer.getName());
        if (sdV != null) sdV.addDuelEintrag(ts + " | NIEDERLAGE gegen " + gewinner.getName());
        plugin.getSpielerManager().speichern();

        Location duelSpawn = getDuelSpawn();
        String spawnInfo = "§ex=" + (int)duelSpawn.getX() + " y=" + (int)duelSpawn.getY() + " z=" + (int)duelSpawn.getZ();

        Bukkit.broadcastMessage(pre + "§e" + gewinner.getName()
            + " §7hat das Duel gegen §e" + verlierer.getName() + " §7gewonnen! §6§l🏆");

        // Verlierer-Nachricht (sofort, er ist ja gerade gestorben)
        // Wird nach Respawn gesendet via verzögertem Task
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (verlierer.isOnline()) {
                verlierer.sendMessage("§8§m================================");
                verlierer.sendMessage(pre + "§c§lDuel verloren gegen §e" + gewinner.getName());
                verlierer.sendMessage("§7• Du hast §c§lkein Herz verloren§7!");
                verlierer.sendMessage("§7• Deine Items liegen am Duel-Spawn: " + spawnInfo);
                verlierer.sendMessage("§7• §e" + gewinner.getName() + " §7kann sie looten");
                verlierer.sendMessage("§8§m================================");
            }
        }, 40L); // 2 Sekunden nach Tod

        // Nur Gewinner nach konfigurierter Zeit zurück teleportieren
        int verzoegerungSek = Math.max(0, Math.min(3600,
            plugin.getConfig().getInt("duels.gewinner-tp-verzoegerung", 90)));
        long verzoegerungTicks = verzoegerungSek * 20L;

        gewinner.sendMessage(pre + "§a§lDuel gewonnen! §7Du wirst in §e"
            + formatZeit(verzoegerungSek) + " §7zurück teleportiert.");

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Location rueckkehr = duel.getPosGewinner(gewinner.getUniqueId());
            if (gewinner.isOnline()) {
                gewinner.teleport(rueckkehr);
                gewinner.sendMessage(pre + "§7Du wurdest zurück teleportiert.");
            } else if (rueckkehr != null) {
                pendingReturns.put(gewinner.getUniqueId(), rueckkehr.clone());
            }
        }, verzoegerungTicks);
    }

    public void beendeDuelDurchAbgang(Player spieler) {
        AktivesDuel duel = aktiveDuels.get(spieler.getUniqueId());
        if (duel == null) return;

        String pre = prefix();
        UUID gegnerUuid = duel.getGegner(spieler.getUniqueId());
        Player gegner = Bukkit.getPlayer(gegnerUuid);

        Bukkit.broadcastMessage(pre + "§e" + spieler.getName()
            + " §7hat das Duel verlassen – §e"
            + (gegner != null ? gegner.getName() : "Unbekannt") + " §7gewinnt!");

        BossBar bar = duel.getBossBar();
        if (bar != null) { bar.removeAll(); bar.setVisible(false); }

        aktiveDuels.remove(spieler.getUniqueId());
        if (gegnerUuid != null) aktiveDuels.remove(gegnerUuid);

        // Duel-Zähler zurücksetzen
        plugin.getItemLimitManager().resetteDuelZaehler(spieler);
        if (gegner != null) plugin.getItemLimitManager().resetteDuelZaehler(gegner);

        // ── Stats eintragen ──
        String ts = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date());
        de.minecrafthelden.plugin.model.SpielerDaten sdS = plugin.getSpielerManager().get(spieler);
        de.minecrafthelden.plugin.model.SpielerDaten sdG = gegner != null ? plugin.getSpielerManager().get(gegner) : null;
        String gegnerName = gegner != null ? gegner.getName() : "Unbekannt";
        if (sdS != null) sdS.addDuelEintrag(ts + " | NIEDERLAGE gegen " + gegnerName + " (Abgang)");
        if (sdG != null) sdG.addDuelEintrag(ts + " | SIEG gegen " + spieler.getName() + " (Abgang)");
        plugin.getSpielerManager().speichern();

        // Verlierer-Nachricht nach Respawn (nur bei Tod, nicht bei freiwilligem Logout)
        Location duelSpawnAbgang = getDuelSpawn();
        String spawnInfoAbgang = "§ex=" + (int)duelSpawnAbgang.getX() + " y=" + (int)duelSpawnAbgang.getY() + " z=" + (int)duelSpawnAbgang.getZ();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (spieler.isOnline()) {
                spieler.sendMessage("§8§m================================");
                spieler.sendMessage(pre + "§c§lDuel verloren" + (gegnerName.equals("Unbekannt") ? "" : " gegen §e" + gegnerName));
                spieler.sendMessage("§7• Du hast §c§lkein Herz verloren§7!");
                spieler.sendMessage("§7• Deine Items liegen am Duel-Spawn: " + spawnInfoAbgang);
                spieler.sendMessage("§8§m================================");
            }
        }, 40L);

        if (gegner != null && gegner.isOnline()) {
            int verzoegerungSek = Math.max(0, Math.min(3600,
                plugin.getConfig().getInt("duels.gewinner-tp-verzoegerung", 90)));
            gegner.sendMessage(pre + "§a§lDuel gewonnen! §7Du wirst in §e"
                + formatZeit(verzoegerungSek) + " §7zurück teleportiert.");
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location rueckkehr = duel.getPosGewinner(gegner.getUniqueId());
                if (gegner.isOnline()) {
                    gegner.teleport(rueckkehr);
                    gegner.sendMessage(pre + "§7Du wurdest zurück teleportiert.");
                } else if (rueckkehr != null) {
                    pendingReturns.put(gegner.getUniqueId(), rueckkehr.clone());
                }
            }, Math.max(0, Math.min(72_000, verzoegerungSek * 20L)));
        }
    }

    // ── Helfer ────────────────────────────────────────────────────────────────

    public boolean isImDuel(Player player) {
        UUID uuid = player.getUniqueId();
        return aktiveDuels.containsKey(uuid) || countdowns.containsKey(uuid);
    }

    public boolean sindImDuelMiteinander(Player p1, Player p2) {
        AktivesDuel duel = aktiveDuels.get(p1.getUniqueId());
        return duel != null && duel.hatSpieler(p2.getUniqueId());
    }

    // ── Team-Duel Integration ─────────────────────────────────────────────────

    /** Registriert einen Spieler als "im Duel" via Team-Duel Proxy. */
    public void registriereTeamDuelSpieler(Player player,
            TeamDuelManager.AktivesTeamDuel teamDuel) {
        AktivesDuel proxy = new TeamDuelProxy(teamDuel);
        aktiveDuels.put(player.getUniqueId(), proxy);
    }

    /** Entfernt einen Spieler aus aktiveDuels (Team-Duel Ende/Tod/Abgang). */
    public void entferneTeamDuelSpieler(Player player) {
        aktiveDuels.remove(player.getUniqueId());
        plugin.getCombatManager().entferneCombat(player.getUniqueId());
    }

    public boolean hatOffenenRequest(Player ziel) {
        return offeneRequests.values().stream()
            .anyMatch(r -> r.getZielUuid().equals(ziel.getUniqueId()));
    }

    public Location getDuelSpawn() {
        String weltName = plugin.getConfig().getString("duels.spawn.welt", "world");
        World welt = Bukkit.getWorld(weltName);
        if (welt == null) welt = Bukkit.getWorlds().get(0);
        double x = plugin.getConfig().getDouble("duels.spawn.x", 0.5);
        double z = plugin.getConfig().getDouble("duels.spawn.z", 0.5);
        double y = plugin.getConfig().getDouble("duels.spawn.y", -1);
        if (y < 0) y = welt.getHighestBlockYAt((int)x, (int)z) + 1;
        return new Location(welt, x, y, z);
    }

    public void setDuelSpawn(Location loc) {
        plugin.getConfig().set("duels.spawn.welt", loc.getWorld().getName());
        plugin.getConfig().set("duels.spawn.x", loc.getX());
        plugin.getConfig().set("duels.spawn.y", loc.getY());
        plugin.getConfig().set("duels.spawn.z", loc.getZ());
        plugin.saveConfigMitTimestamp();
    }

    public String formatZeit(int sek) {
        sek = Math.max(0, sek);
        int m = sek / 60, s = sek % 60;
        return m > 0 ? m + ":" + String.format("%02d", s) : sek + "s";
    }

    private String prefix() { return plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r"); }

    // ── Innere Klassen ────────────────────────────────────────────────────────

    private static class DuelCountdown {
        private final Player p1;
        private final Player p2;
        private final Location pos1;
        private final Location pos2;
        private final BossBar bar;
        private final boolean duelAnzahlAbgezogen;
        private BukkitTask task;
        private boolean beendet;

        private DuelCountdown(Player p1, Player p2, Location pos1, Location pos2,
                              BossBar bar, boolean duelAnzahlAbgezogen) {
            this.p1 = p1;
            this.p2 = p2;
            this.pos1 = pos1;
            this.pos2 = pos2;
            this.bar = bar;
            this.duelAnzahlAbgezogen = duelAnzahlAbgezogen;
        }
    }

    public static class DuelRequest {
        private final UUID requesterUuid;
        private final UUID zielUuid;
        private BukkitTask expireTask;
        public DuelRequest(UUID r, UUID z) { this.requesterUuid = r; this.zielUuid = z; }
        public UUID getZielUuid() { return zielUuid; }
        public void setExpireTask(BukkitTask t) { this.expireTask = t; }
        public void cancel() { if (expireTask != null) expireTask.cancel(); }
    }

    public static class AktivesDuel {
        private final UUID uuid1, uuid2;
        private final Location pos1, pos2;
        private BossBar bossBar;
        public AktivesDuel(UUID u1, UUID u2, Location p1, Location p2) {
            this.uuid1 = u1; this.uuid2 = u2; this.pos1 = p1; this.pos2 = p2;
        }
        public boolean hatSpieler(UUID uuid) { return uuid1.equals(uuid) || uuid2.equals(uuid); }
        public UUID getGegner(UUID uuid) { return uuid1.equals(uuid) ? uuid2 : uuid1; }
        public Location getPosGewinner(UUID uuid) { return uuid1.equals(uuid) ? pos1 : pos2; }
        public BossBar getBossBar() { return bossBar; }
        public void setBossBar(BossBar b) { this.bossBar = b; }
    }

    // ── TeamDuelProxy ─────────────────────────────────────────────────────────
    // Wird in aktiveDuels eingetragen damit isImDuel()/sindImDuelMiteinander() funktionieren

    public static class TeamDuelProxy extends AktivesDuel {
        private final TeamDuelManager.AktivesTeamDuel teamDuel;
        public TeamDuelProxy(TeamDuelManager.AktivesTeamDuel td) {
            // Dummy-Werte für super – werden nie benutzt, Methoden sind überschrieben
            super(new UUID(0,0), new UUID(0,0), null, null);
            this.teamDuel = td;
        }
        @Override public boolean hatSpieler(UUID uuid) { return teamDuel.getAlleUuids().contains(uuid); }
        @Override public UUID getGegner(UUID uuid) { return null; } // N/A bei Teams
        @Override public Location getPosGewinner(UUID uuid) { return teamDuel.getStartPosition(uuid); }
        @Override public BossBar getBossBar() { return teamDuel.getBossBar(); }
    }
}