package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Verwaltet Team-Duels (2v2, 3v3, NvN) mit Request-System.
 *
 * Ablauf:
 *  1. Spieler tippt: /duels team fight A1,A2 B1,B2
 *  2. Alle Genannten erhalten eine Anfrage und müssen mit /duels team accept annehmen
 *     (oder mit /duels team decline ablehnen – dann bricht der Request für alle ab)
 *  3. Sobald ALLE akzeptiert haben, startet der Countdown (wie beim normalen Duel)
 *  4. Nach Countdown → Teleport zum Duel-Spawn → Kampf beginnt
 *
 * Admin-Force: /duels force Sp1,Sp2 Sp3,Sp4 → sofortiger Start ohne Accept
 *
 * Jeder Spieler in einem aktiven Team-Duel ist AUCH in DuelManager.aktiveDuels eingetragen
 * (via TeamDuelProxy), damit isImDuel(), sindImDuelMiteinander() usw. funktionieren.
 */
public class TeamDuelManager {

    private final MinecraftHeldenPlugin plugin;

    // initiatorUuid → offener Request
    private final Map<UUID, TeamDuelRequest> offeneRequests = new HashMap<>();

    // UUID (Spieler) → laufendes TeamDuel
    private final Map<UUID, AktivesTeamDuel> aktiveTeamDuels = new HashMap<>();

    public TeamDuelManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    // ── Request senden ────────────────────────────────────────────────────────

    /**
     * Sendet eine Team-Duel-Anfrage an alle Beteiligten.
     * @return Fehlermeldung oder null bei Erfolg
     */
    public String sendeTeamRequest(Player initiator, List<Player> teamA, List<Player> teamB) {
        if (!plugin.getConfig().getBoolean("duels.aktiv", true))
            return "§cDuels sind deaktiviert.";

        if (teamA.isEmpty()) return "§cTeam A ist leer.";
        if (teamB.isEmpty()) return "§cTeam B ist leer.";

        // Duplikat-Check
        Set<UUID> alle = new HashSet<>();
        for (Player p : teamA) if (!alle.add(p.getUniqueId()))
            return "§e" + p.getName() + " §ctaucht mehrfach auf.";
        for (Player p : teamB) if (!alle.add(p.getUniqueId()))
            return "§e" + p.getName() + " §ctaucht in beiden Teams auf.";

        // Spieler-Prüfungen
        for (Player p : teamA) { String e = pruefeVorRequest(p); if (e != null) return e; }
        for (Player p : teamB) { String e = pruefeVorRequest(p); if (e != null) return e; }

        // Alten Request des Initiators abbrechen
        TeamDuelRequest alter = offeneRequests.get(initiator.getUniqueId());
        if (alter != null) cancelRequest(alter, null);

        int timeout = plugin.getConfig().getInt("duels.request-timeout", 60);
        TeamDuelRequest request = new TeamDuelRequest(initiator.getUniqueId(), teamA, teamB);

        BukkitTask expireTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (offeneRequests.containsKey(initiator.getUniqueId())) {
                cancelRequest(request, "§7Der Team-Duel-Request ist abgelaufen.");
            }
        }, timeout * 20L);
        request.setExpireTask(expireTask);
        offeneRequests.put(initiator.getUniqueId(), request);

        // Nachrichten an alle Beteiligten
        String pre = prefix();
        String teamANamen = namen(teamA);
        String teamBNamen = namen(teamB);
        int countdownDauer = plugin.getConfig().getInt("duels.countdown-dauer", 60);

        List<Player> alleList = new ArrayList<>(teamA);
        alleList.addAll(teamB);

        for (Player p : alleList) {
            p.sendMessage("§8§m================================");
            p.sendMessage("§e§l⚔ TEAM-DUEL ANFRAGE von §6" + initiator.getName());
            p.sendMessage("§8§m================================");
            p.sendMessage("§aTeam A: §r" + teamANamen);
            p.sendMessage("§9Team B: §r" + teamBNamen);
            p.sendMessage("§8§m--------------------------------");
            p.sendMessage("§7➜ §a/duels team request accept §7– Annehmen");
            p.sendMessage("§7➜ §c/duels team request decline §7– Ablehnen");
            p.sendMessage("§7• Kein Herz-Verlust im Duel!");
            p.sendMessage("§7• Countdown vor Start: §e" + plugin.getDuelManager().formatZeit(countdownDauer));
            p.sendMessage("§7• Request läuft in §e" + timeout + "s §7ab.");
            p.sendMessage("§8§m================================");
            p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1f);
        }
        return null;
    }

    // ── Accept / Decline ─────────────────────────────────────────────────────

    public boolean accept(Player player) {
        String pre = prefix();
        TeamDuelRequest request = findeRequestFuer(player.getUniqueId());
        if (request == null) {
            player.sendMessage(pre + "§cDu hast keinen offenen Team-Duel-Request.");
            return false;
        }

        if (request.hatAkzeptiert(player.getUniqueId())) {
            player.sendMessage(pre + "§7Du hast bereits akzeptiert.");
            return false;
        }

        // Prüfungen zum Zeitpunkt des Annehmens
        String err = pruefeVorAccept(player);
        if (err != null) {
            player.sendMessage(pre + err);
            return false;
        }

        request.addAccept(player.getUniqueId());
        player.sendMessage(pre + "§aDu hast das Team-Duel akzeptiert!");

        // Anderen zeigen wer akzeptiert hat
        broadcast(request, "§e" + player.getName() + " §7hat akzeptiert §8("
            + request.getAcceptAnzahl() + "/" + request.getAlleUuids().size() + "§8)");

        // Alle akzeptiert?
        if (request.alleAkzeptiert()) {
            request.cancel();
            offeneRequests.remove(request.getInitiatorUuid());
            starteCountdown(request.getTeamA(), request.getTeamB());
        }
        return true;
    }

    public boolean decline(Player player) {
        String pre = prefix();
        TeamDuelRequest request = findeRequestFuer(player.getUniqueId());
        if (request == null) {
            player.sendMessage(pre + "§cDu hast keinen offenen Team-Duel-Request.");
            return false;
        }
        cancelRequest(request, "§e" + player.getName() + " §7hat das Team-Duel §cabgelehnt§7.");
        player.sendMessage(pre + "§7Du hast das Team-Duel §cabgelehnt§7.");
        return true;
    }

    // ── Force-Team-Duel (Admin, kein Request) ────────────────────────────────

    public String forceTeamDuel(List<Player> teamA, List<Player> teamB) {
        if (teamA.isEmpty()) return "§cTeam A ist leer.";
        if (teamB.isEmpty()) return "§cTeam B ist leer.";

        Set<UUID> alle = new HashSet<>();
        for (Player p : teamA) if (!alle.add(p.getUniqueId()))
            return "§e" + p.getName() + " §ctaucht mehrfach auf.";
        for (Player p : teamB) if (!alle.add(p.getUniqueId()))
            return "§e" + p.getName() + " §ctaucht in beiden Teams auf.";

        for (Player p : teamA) { String e = pruefeVorRequest(p); if (e != null) return e; }
        for (Player p : teamB) { String e = pruefeVorRequest(p); if (e != null) return e; }

        starteCountdown(teamA, teamB);
        return null;
    }

    // ── Countdown ────────────────────────────────────────────────────────────

    private void starteCountdown(List<Player> spielerA, List<Player> spielerB) {
        String pre = prefix();
        int countdownDauer = plugin.getConfig().getInt("duels.countdown-dauer", 60);

        List<Player> alle = new ArrayList<>(spielerA);
        alle.addAll(spielerB);

        // Startpositionen JETZT speichern (vor Teleport)
        Map<UUID, Location> startPos = new HashMap<>();
        for (Player p : alle) startPos.put(p.getUniqueId(), p.getLocation().clone());

        // Countdown-BossBar
        BossBar cdBar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SOLID);
        cdBar.setProgress(1.0);
        for (Player p : alle) cdBar.addPlayer(p);
        cdBar.setVisible(true);

        String teamANamen = namen(spielerA);
        String teamBNamen = namen(spielerB);

        for (Player p : alle) {
            p.sendMessage(pre + "§e§lTeam-Duel startet! Countdown läuft...");
            p.sendMessage(pre + "§aTeam A: §r" + teamANamen + "   §9Team B: §r" + teamBNamen);
        }

        final int[] sek = {countdownDauer};
        BukkitTask[] taskHolder = new BukkitTask[1];

        taskHolder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            // Mindestens 1 Spieler pro Team muss online sein
            boolean aOnline = spielerA.stream().anyMatch(Player::isOnline);
            boolean bOnline = spielerB.stream().anyMatch(Player::isOnline);

            if (!aOnline || !bOnline) {
                taskHolder[0].cancel();
                cdBar.removeAll(); cdBar.setVisible(false);
                String offline = !aOnline ? spielerNamen(spielerA) : spielerNamen(spielerB);
                Bukkit.broadcastMessage(pre + "§7Team-Duel abgebrochen – §e" + offline + " §7ist offline gegangen.");
                return;
            }

            if (sek[0] <= 0) {
                taskHolder[0].cancel();
                cdBar.removeAll(); cdBar.setVisible(false);
                starteDuelCombat(spielerA, spielerB, startPos);
                return;
            }

            cdBar.setProgress(Math.max(0, Math.min(1.0, (double) sek[0] / countdownDauer)));
            cdBar.setTitle("§e§lTeam-Duel startet in: §f" + plugin.getDuelManager().formatZeit(sek[0]));

            if (sek[0] <= 5)
                for (Player p : alle) if (p.isOnline())
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);

            sek[0]--;
        }, 0L, 20L);
    }

    // ── Duel Combat starten ───────────────────────────────────────────────────

    private void starteDuelCombat(List<Player> spielerA, List<Player> spielerB,
                                   Map<UUID, Location> startPos) {
        String pre = prefix();
        Location spawn = plugin.getDuelManager().getDuelSpawn();

        List<Player> alle = new ArrayList<>(spielerA);
        alle.addAll(spielerB);

        // BossBar
        BossBar bar = Bukkit.createBossBar("", BarColor.RED, BarStyle.SOLID);
        bar.setProgress(1.0);

        AktivesTeamDuel teamDuel = new AktivesTeamDuel(spielerA, spielerB, startPos, bar);

        for (Player p : alle) {
            if (!p.isOnline()) continue;
            aktiveTeamDuels.put(p.getUniqueId(), teamDuel);
            plugin.getDuelManager().registriereTeamDuelSpieler(p, teamDuel);
            p.teleport(spawn);
            plugin.getItemLimitManager().resetteTeamDuelZaehler(p);
            bar.addPlayer(p);
        }
        bar.setVisible(true);
        aktualisiereTeamBar(teamDuel);

        // Broadcast
        String teamANamen = namen(spielerA);
        String teamBNamen = namen(spielerB);
        Bukkit.broadcastMessage("§8§m================================");
        Bukkit.broadcastMessage("§a§l⚔ TEAM-DUEL GESTARTET!");
        Bukkit.broadcastMessage("§aTeam A: §r" + teamANamen);
        Bukkit.broadcastMessage("§7vs");
        Bukkit.broadcastMessage("§9Team B: §r" + teamBNamen);
        Bukkit.broadcastMessage("§8§m================================");

        int tpSek = plugin.getConfig().getInt("duels.gewinner-tp-verzoegerung", 90);
        String spawnInfo = "x=" + (int)spawn.getX() + " y=" + (int)spawn.getY() + " z=" + (int)spawn.getZ();

        for (Player p : spielerA) {
            p.sendMessage(pre + "§aDein Team: A   §9Gegner: B");
            p.sendMessage(pre + "§7Items bei Tod am Spawn §8(" + spawnInfo + "§8) | Rückteleport nach " + plugin.getDuelManager().formatZeit(tpSek) + " (Sieger)");
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
        }
        for (Player p : spielerB) {
            p.sendMessage(pre + "§9Dein Team: B   §aGegner: A");
            p.sendMessage(pre + "§7Items bei Tod am Spawn §8(" + spawnInfo + "§8) | Rückteleport nach " + plugin.getDuelManager().formatZeit(tpSek) + " (Sieger)");
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
        }
    }

    // ── Tod / Abgang im Team-Duel ─────────────────────────────────────────────

    /** Aufgerufen wenn ein Spieler im Team-Duel stirbt. @return true wenn Duel dadurch endet. */
    public boolean verarbeiteTeamTod(Player gestorben) {
        AktivesTeamDuel duel = aktiveTeamDuels.get(gestorben.getUniqueId());
        if (duel == null) return false;

        duel.markiereAlsTot(gestorben.getUniqueId());
        plugin.getDuelManager().entferneTeamDuelSpieler(gestorben);
        aktiveTeamDuels.remove(gestorben.getUniqueId());

        String teamName = duel.getTeamName(gestorben.getUniqueId());
        Bukkit.broadcastMessage(prefix() + "§e" + gestorben.getName()
            + " §c☠ §7scheidet aus dem Team-Duel aus! §8(Team §e" + teamName + "§8)");

        aktualisiereTeamBar(duel);

        boolean aLebt = duel.lebtNochJemand(duel.getTeamAUuids());
        boolean bLebt = duel.lebtNochJemand(duel.getTeamBUuids());

        if (!aLebt || !bLebt) {
            beendeTeamDuel(duel, bLebt ? "B" : "A", bLebt ? "A" : "B");
            return true;
        }
        return false;
    }

    /** Aufgerufen wenn ein Spieler das Team-Duel durch Logout verlässt. */
    public void verarbeiteTeamAbgang(Player spieler) {
        AktivesTeamDuel duel = aktiveTeamDuels.get(spieler.getUniqueId());
        if (duel == null) return;

        duel.markiereAlsTot(spieler.getUniqueId());
        plugin.getDuelManager().entferneTeamDuelSpieler(spieler);
        aktiveTeamDuels.remove(spieler.getUniqueId());

        String teamName = duel.getTeamName(spieler.getUniqueId());
        Bukkit.broadcastMessage(prefix() + "§e" + spieler.getName()
            + " §7hat das Team-Duel verlassen! §8(Team §e" + teamName + "§8)");

        aktualisiereTeamBar(duel);

        boolean aLebt = duel.lebtNochJemand(duel.getTeamAUuids());
        boolean bLebt = duel.lebtNochJemand(duel.getTeamBUuids());
        if (!aLebt || !bLebt) {
            beendeTeamDuel(duel, bLebt ? "B" : "A", bLebt ? "A" : "B");
        }
    }

    private void beendeTeamDuel(AktivesTeamDuel duel, String siegerTeam, String verliererTeam) {
        String pre = prefix();
        BossBar bar = duel.getBossBar();
        if (bar != null) { bar.removeAll(); bar.setVisible(false); }

        // Alle noch registrierten Spieler entfernen
        for (UUID uuid : new ArrayList<>(aktiveTeamDuels.keySet())) {
            if (aktiveTeamDuels.get(uuid) == duel) {
                aktiveTeamDuels.remove(uuid);
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) plugin.getDuelManager().entferneTeamDuelSpieler(p);
            }
        }

        // TeamDuel-Zähler zurücksetzen
        duel.getAlleUuids().forEach(uuid -> {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) plugin.getItemLimitManager().resetteTeamDuelZaehler(p);
        });

        // Broadcast
        Bukkit.broadcastMessage("§8§m================================");
        Bukkit.broadcastMessage(pre + "§a§lTeam-Duel beendet!");
        Bukkit.broadcastMessage(pre + "§e§l🏆 Team " + siegerTeam + " §ahat gewonnen!");
        Bukkit.broadcastMessage(pre + "§c§lTeam " + verliererTeam + " §7wurde eliminiert.");
        Bukkit.broadcastMessage("§8§m================================");

        // Stats
        String ts = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date());
        duel.getAlleUuids().forEach(uuid -> {
            de.minecrafthelden.plugin.model.SpielerDaten sd = plugin.getSpielerManager().get(uuid);
            if (sd == null) return;
            String team = duel.getTeamName(uuid);
            if (siegerTeam.equals(team)) {
                sd.addDuelEintrag(ts + " | SIEG im Team-Duel (Team " + siegerTeam
                    + " vs Team " + verliererTeam + ")");
            } else {
                sd.addDuelEintrag(ts + " | NIEDERLAGE im Team-Duel (Team " + verliererTeam
                    + " vs Team " + siegerTeam + ")");
            }
        });
        plugin.getSpielerManager().speichern();

        // Gewinner zurück teleportieren
        int verzoegerungSek = plugin.getConfig().getInt("duels.gewinner-tp-verzoegerung", 90);
        List<UUID> siegerUuids = "A".equals(siegerTeam) ? duel.getTeamAUuids() : duel.getTeamBUuids();

        siegerUuids.forEach(uuid -> {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline()) return;
            p.sendMessage(pre + "§a§lTeam-Duel gewonnen! §7Rückteleport in §e"
                + plugin.getDuelManager().formatZeit(verzoegerungSek) + "§7.");
            Location rueck = duel.getStartPosition(uuid);
            if (rueck == null) return;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    p.teleport(rueck);
                    p.sendMessage(pre + "§7Du wurdest zurück teleportiert.");
                }
            }, verzoegerungSek * 20L);
        });
    }

    // ── Helfer (public) ───────────────────────────────────────────────────────

    public boolean isImTeamDuel(Player player) {
        return aktiveTeamDuels.containsKey(player.getUniqueId());
    }

    public boolean sindImTeamDuelMiteinander(Player p1, Player p2) {
        AktivesTeamDuel duel = aktiveTeamDuels.get(p1.getUniqueId());
        return duel != null && duel.getAlleUuids().contains(p2.getUniqueId());
    }

    public boolean sindImGleichenTeam(Player p1, Player p2) {
        AktivesTeamDuel duel = aktiveTeamDuels.get(p1.getUniqueId());
        if (duel == null) return false;
        String t1 = duel.getTeamName(p1.getUniqueId());
        String t2 = duel.getTeamName(p2.getUniqueId());
        return t1 != null && t1.equals(t2);
    }

    public boolean hatOffenenTeamRequest(Player player) {
        return findeRequestFuer(player.getUniqueId()) != null;
    }

    // ── Prüfungen ─────────────────────────────────────────────────────────────

    private String pruefeVorRequest(Player p) {
        if (plugin.getDuelManager().isImDuel(p))
            return "§e" + p.getName() + " §cist bereits in einem 1v1-Duel.";
        if (isImTeamDuel(p))
            return "§e" + p.getName() + " §cist bereits in einem Team-Duel.";
        de.minecrafthelden.plugin.model.SpielerDaten sd = plugin.getSpielerManager().get(p);
        if (sd != null && sd.isAusgeschieden())
            return "§e" + p.getName() + " §cist ausgeschieden!";
        return null;
    }

    private String pruefeVorAccept(Player p) {
        if (plugin.getCombatManager().isImCombat(p))
            return "§cDu bist im Combat! Warte bis der Combat endet.";
        if (plugin.getDuelManager().isImDuel(p))
            return "§cDu bist bereits in einem 1v1-Duel.";
        if (isImTeamDuel(p))
            return "§cDu bist bereits in einem Team-Duel.";
        de.minecrafthelden.plugin.model.SpielerDaten sd = plugin.getSpielerManager().get(p);
        if (sd != null && sd.isAusgeschieden())
            return "§cDu bist ausgeschieden!";
        return null;
    }

    // ── BossBar ───────────────────────────────────────────────────────────────

    private void aktualisiereTeamBar(AktivesTeamDuel duel) {
        BossBar bar = duel.getBossBar();
        if (bar == null) return;
        long lebenA = duel.lebendeAnzahl(duel.getTeamAUuids());
        long lebenB = duel.lebendeAnzahl(duel.getTeamBUuids());
        int gesamtA  = duel.getTeamAUuids().size();
        int gesamtB  = duel.getTeamBUuids().size();
        bar.setTitle("§aTeam A §8(" + lebenA + "/" + gesamtA + ") §7vs §cTeam B §8(" + lebenB + "/" + gesamtB + ")");
        int gesamt = gesamtA + gesamtB;
        if (gesamt > 0)
            bar.setProgress(Math.max(0, Math.min(1.0, (double)(lebenA + lebenB) / gesamt)));
    }

    // ── Request-Lookup ────────────────────────────────────────────────────────

    /** Findet den Request an dem dieser Spieler beteiligt ist. */
    public TeamDuelRequest findeRequestFuer(UUID uuid) {
        for (TeamDuelRequest r : offeneRequests.values()) {
            if (r.getAlleUuids().contains(uuid)) return r;
        }
        return null;
    }

    private void cancelRequest(TeamDuelRequest request, String grund) {
        request.cancel();
        offeneRequests.remove(request.getInitiatorUuid());
        if (grund != null) {
            String pre = prefix();
            for (UUID uuid : request.getAlleUuids()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && p.isOnline()) p.sendMessage(pre + grund);
            }
        }
    }

    private void broadcast(TeamDuelRequest request, String nachricht) {
        String pre = prefix();
        for (UUID uuid : request.getAlleUuids()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) p.sendMessage(pre + nachricht);
        }
    }

    // ── Hilfsmethoden ────────────────────────────────────────────────────────

    private String namen(List<Player> spieler) {
        return spieler.stream()
            .map(p -> "§e" + p.getName())
            .collect(Collectors.joining("§7, "));
    }

    private String spielerNamen(List<Player> spieler) {
        return spieler.stream().map(Player::getName).collect(Collectors.joining(", "));
    }

    private String prefix() { return plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r"); }

    // ── Innere Klasse: TeamDuelRequest ────────────────────────────────────────

    public static class TeamDuelRequest {
        private final UUID initiatorUuid;
        private final List<Player> teamA;
        private final List<Player> teamB;
        private final Set<UUID> akzeptiert = new HashSet<>();
        private BukkitTask expireTask;

        public TeamDuelRequest(UUID initiatorUuid, List<Player> teamA, List<Player> teamB) {
            this.initiatorUuid = initiatorUuid;
            this.teamA = new ArrayList<>(teamA);
            this.teamB = new ArrayList<>(teamB);
        }

        public void addAccept(UUID uuid)         { akzeptiert.add(uuid); }
        public boolean hatAkzeptiert(UUID uuid)  { return akzeptiert.contains(uuid); }
        public int getAcceptAnzahl()             { return akzeptiert.size(); }

        public boolean alleAkzeptiert() {
            return getAlleUuids().stream().allMatch(akzeptiert::contains);
        }

        public Set<UUID> getAlleUuids() {
            Set<UUID> alle = new HashSet<>();
            teamA.forEach(p -> alle.add(p.getUniqueId()));
            teamB.forEach(p -> alle.add(p.getUniqueId()));
            return alle;
        }

        public UUID getInitiatorUuid()       { return initiatorUuid; }
        public List<Player> getTeamA()       { return teamA; }
        public List<Player> getTeamB()       { return teamB; }
        public void setExpireTask(BukkitTask t) { this.expireTask = t; }
        public void cancel()                 { if (expireTask != null) expireTask.cancel(); }
    }

    // ── Innere Klasse: AktivesTeamDuel ────────────────────────────────────────

    public static class AktivesTeamDuel {
        private final List<UUID> teamAUuids = new ArrayList<>();
        private final List<UUID> teamBUuids = new ArrayList<>();
        private final Set<UUID> tote        = new HashSet<>();
        private final Map<UUID, Location> startPos;
        private BossBar bossBar;

        public AktivesTeamDuel(List<Player> teamA, List<Player> teamB,
                                Map<UUID, Location> startPos, BossBar bar) {
            teamA.forEach(p -> teamAUuids.add(p.getUniqueId()));
            teamB.forEach(p -> teamBUuids.add(p.getUniqueId()));
            this.startPos = startPos;
            this.bossBar  = bar;
        }

        public void markiereAlsTot(UUID uuid)    { tote.add(uuid); }

        public boolean lebtNochJemand(List<UUID> team) {
            return team.stream().anyMatch(u -> !tote.contains(u));
        }

        public long lebendeAnzahl(List<UUID> team) {
            return team.stream().filter(u -> !tote.contains(u)).count();
        }

        /** @return "A", "B" oder null */
        public String getTeamName(UUID uuid) {
            if (teamAUuids.contains(uuid)) return "A";
            if (teamBUuids.contains(uuid)) return "B";
            return null;
        }

        public Set<UUID> getAlleUuids() {
            Set<UUID> alle = new HashSet<>(teamAUuids);
            alle.addAll(teamBUuids);
            return alle;
        }

        public Location getStartPosition(UUID uuid) { return startPos.get(uuid); }
        public List<UUID> getTeamAUuids()           { return teamAUuids; }
        public List<UUID> getTeamBUuids()           { return teamBUuids; }
        public BossBar getBossBar()                  { return bossBar; }
        public void setBossBar(BossBar b)            { this.bossBar = b; }
    }
}
