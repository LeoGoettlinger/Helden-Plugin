package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class CombatManager {

    private final MinecraftHeldenPlugin plugin;
    private final Map<UUID, Long> combatTimer = new HashMap<>();
    private final Map<UUID, BossBar> combatBars = new HashMap<>();
    private BukkitTask tickTask;

    public CombatManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
        start();
    }

    public void start() {
        if (tickTask != null && !tickTask.isCancelled()) return;
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) tickTask.cancel();
        combatBars.values().forEach(bar -> {
            bar.removeAll();
            bar.setVisible(false);
        });
        combatBars.clear();
        combatTimer.clear();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> iterator = combatTimer.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Long> entry = iterator.next();
            UUID uuid = entry.getKey();
            long end = entry.getValue();
            if (now >= end) {
                iterator.remove();
                combatEndCleanup(uuid, true);
                continue;
            }

            Player player = Bukkit.getPlayer(uuid);
            if (player != null) aktualisiereBossBar(player, end, now);
        }
    }

    public void setCombat(Player p1, Player p2) {
        if (p1 == null || p2 == null || p1.equals(p2)) return;

        int sekProTreffer = Math.max(1, plugin.getConfig().getInt("combat.sekunden-pro-treffer", 2));
        int maxDauer = Math.max(1, plugin.getConfig().getInt("combat.max-dauer", 30));
        int minDauer = Math.max(1, plugin.getConfig().getInt("combat.min-dauer", 5));
        minDauer = Math.min(minDauer, maxDauer);
        long now = System.currentTimeMillis();

        for (Player player : new Player[]{p1, p2}) {
            boolean warImCombat = isImCombat(player);
            long current = combatTimer.getOrDefault(player.getUniqueId(), now);
            long neu = Math.min(now + maxDauer * 1000L,
                Math.max(now + minDauer * 1000L, current + sekProTreffer * 1000L));
            combatTimer.put(player.getUniqueId(), neu);
            if (!warImCombat) {
                plugin.getItemLimitManager().resetteZaehler(player);
                player.sendMessage(plugin.getConfig().getString(
                    "combat.nachricht-start", "§cDu bist jetzt im Kampf!"));
                erstelleBossBar(player);
            }
        }
    }

    public void verarbeiteCombatLog(Player player) {
        if (!isImCombat(player)) return;
        if (!plugin.getConfig().getBoolean("combat.combat-log-aktiv", true)) return;

        combatTimer.remove(player.getUniqueId());
        combatEndCleanup(player.getUniqueId(), false);
        plugin.getSpielerManager().verarbeiteHerzVerlust(player, null, "combat-log");
    }

    public boolean isImCombat(Player player) {
        Long end = combatTimer.get(player.getUniqueId());
        if (end == null) return false;
        if (System.currentTimeMillis() >= end) {
            combatTimer.remove(player.getUniqueId());
            combatEndCleanup(player.getUniqueId(), true);
            return false;
        }
        return true;
    }

    public int getVerbleibendeSekunden(Player player) {
        Long end = combatTimer.get(player.getUniqueId());
        if (end == null) return 0;
        return (int) Math.max(0, (end - System.currentTimeMillis()) / 1000);
    }

    public void entferneCombat(UUID uuid) {
        combatTimer.remove(uuid);
        combatEndCleanup(uuid, false);
    }

    /** Admin: Setzt einen Spieler für die angegebene Dauer in Combat. */
    public void setzeCombatAdmin(Player player, int sekunden) {
        int dauer = Math.max(1, Math.min(3600, sekunden));
        boolean warImCombat = isImCombat(player);
        long end = System.currentTimeMillis() + dauer * 1000L;
        combatTimer.put(player.getUniqueId(), end);
        if (!warImCombat) {
            plugin.getItemLimitManager().resetteZaehler(player);
            erstelleBossBar(player);
        } else {
            aktualisiereBossBar(player, end, System.currentTimeMillis());
        }
    }

    /** Ändert die verbleibende Combat-Zeit ohne eine neue Combat-Phase zu starten. */
    public void setzeCombatDauer(Player player, int sekunden) {
        if (!isImCombat(player)) return;
        long end = System.currentTimeMillis() + Math.max(1, Math.min(3600, sekunden)) * 1000L;
        combatTimer.put(player.getUniqueId(), end);
        aktualisiereBossBar(player, end, System.currentTimeMillis());
    }

    private void combatEndCleanup(UUID uuid, boolean benachrichtige) {
        entferneBossBar(uuid);
        plugin.getItemLimitManager().resetteZaehler(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (benachrichtige && player != null) {
            player.sendMessage(plugin.getConfig().getString(
                "combat.nachricht-ende", "§aDu bist nicht mehr im Kampf."));
        }
    }

    // ── Bossbar ──────────────────────────────────────────────────────────────

    private void erstelleBossBar(Player player) {
        BossBar bar = Bukkit.createBossBar("",
            parseFarbe(plugin.getConfig().getString("combat-bossbar.farbe", "WHITE")),
            BarStyle.SOLID);
        bar.addPlayer(player);
        bar.setVisible(true);
        combatBars.put(player.getUniqueId(), bar);
        Long end = combatTimer.get(player.getUniqueId());
        if (end != null) aktualisiereBossBar(player, end, System.currentTimeMillis());
    }

    private void aktualisiereBossBar(Player player, long endTime, long now) {
        BossBar bar = combatBars.get(player.getUniqueId());
        if (bar == null) return;

        int sekunden = (int) Math.max(0, (endTime - now) / 1000);
        int maxDauer = Math.max(1, plugin.getConfig().getInt("combat.max-dauer", 30));
        bar.setProgress(Math.max(0, Math.min(1.0, (double) sekunden / maxDauer)));
        bar.setTitle(plugin.getConfig()
            .getString("combat-bossbar.titel", "§f⚔ Combat: §e{sekunden}s")
            .replace("{sekunden}", String.valueOf(sekunden)));
        bar.setColor(parseFarbe(plugin.getConfig().getString("combat-bossbar.farbe", "WHITE")));
    }

    private void entferneBossBar(UUID uuid) {
        BossBar bar = combatBars.remove(uuid);
        if (bar != null) {
            bar.removeAll();
            bar.setVisible(false);
        }
    }

    public void setCombatBossbarFarbe(String farbe) {
        plugin.getConfig().set("combat-bossbar.farbe", farbe.toUpperCase(java.util.Locale.ROOT));
        plugin.saveConfigMitTimestamp();
        combatBars.values().forEach(bar -> bar.setColor(parseFarbe(farbe)));
    }

    public static BarColor parseFarbe(String farbe) {
        if (farbe == null) return BarColor.WHITE;
        try { return BarColor.valueOf(farbe.toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException e) { return BarColor.WHITE; }
    }
}
