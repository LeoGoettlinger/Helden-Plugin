package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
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
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) tickTask.cancel();
        combatBars.values().forEach(b -> { b.removeAll(); b.setVisible(false); });
        combatBars.clear();
        combatTimer.clear();
    }

    private void tick() {
        long now = System.currentTimeMillis();
        combatTimer.entrySet().removeIf(entry -> {
            if (now >= entry.getValue()) {
                entferneBossBar(entry.getKey());
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p != null) {
                    p.sendMessage(plugin.getConfig().getString(
                        "combat.nachricht-ende", "§aDu bist nicht mehr im Kampf."));
                    plugin.getItemLimitManager().resetteZaehler(p);
                }
                return true;
            }
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null) aktualisiereBossBar(p, entry.getValue(), now);
            return false;
        });
    }

    public void setCombat(Player p1, Player p2) {
        int sekPerTreffer = plugin.getConfig().getInt("combat.sekunden-pro-treffer", 2);
        int maxDauer      = plugin.getConfig().getInt("combat.max-dauer", 30);
        int minDauer      = plugin.getConfig().getInt("combat.min-dauer", 5);
        long now = System.currentTimeMillis();

        for (Player p : new Player[]{p1, p2}) {
            long current = combatTimer.getOrDefault(p.getUniqueId(), now);
            long neu = Math.min(now + maxDauer * 1000L,
                Math.max(now + minDauer * 1000L, current + sekPerTreffer * 1000L));
            boolean warImCombat = combatTimer.containsKey(p.getUniqueId());
            combatTimer.put(p.getUniqueId(), neu);
            if (!warImCombat) {
                p.sendMessage(plugin.getConfig().getString(
                    "combat.nachricht-start", "§cDu bist jetzt im Kampf!"));
                erstelleBossBar(p);
            }
        }
    }

    public void verarbeiteCombatLog(Player player) {
        if (!isImCombat(player)) return;
        if (!plugin.getConfig().getBoolean("combat.combat-log-aktiv", true)) return;
        combatTimer.remove(player.getUniqueId());
        entferneBossBar(player.getUniqueId());
        plugin.getSpielerManager().verarbeiteHerzVerlust(player, null, "combat-log");
    }

    public boolean isImCombat(Player player) {
        Long end = combatTimer.get(player.getUniqueId());
        if (end == null) return false;
        if (System.currentTimeMillis() >= end) {
            combatTimer.remove(player.getUniqueId());
            entferneBossBar(player.getUniqueId());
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
        entferneBossBar(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) plugin.getItemLimitManager().resetteZaehler(p);
    }

    /**
     * Admin: Setzt Spieler für genau [sekunden] in Combat.
     * Schreibt BossBar + sendet Start-Nachricht wenn er vorher nicht im Combat war.
     */
    public void setzeCombatAdmin(Player player, int sekunden) {
        long end = System.currentTimeMillis() + sekunden * 1000L;
        boolean warImCombat = combatTimer.containsKey(player.getUniqueId());
        combatTimer.put(player.getUniqueId(), end);
        if (!warImCombat) {
            erstelleBossBar(player);
        } else {
            // BossBar sofort aktualisieren damit neue Zeit stimmt
            aktualisiereBossBar(player, end, System.currentTimeMillis());
        }
    }

    /**
     * Admin: Ändert die verbleibende Combat-Zeit eines Spielers der bereits im Combat ist.
     * Sendet keine Start-Nachricht. Nur aufrufen wenn isImCombat() true ist.
     */
    public void setzeCombatDauer(Player player, int sekunden) {
        if (!combatTimer.containsKey(player.getUniqueId())) return;
        long end = System.currentTimeMillis() + sekunden * 1000L;
        combatTimer.put(player.getUniqueId(), end);
        aktualisiereBossBar(player, end, System.currentTimeMillis());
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
        int sek = (int) Math.max(0, (endTime - now) / 1000);
        int max = plugin.getConfig().getInt("combat.max-dauer", 30);
        bar.setProgress(Math.max(0, Math.min(1.0, (double) sek / max)));
        bar.setTitle(plugin.getConfig()
            .getString("combat-bossbar.titel", "§f⚔ Combat: §e{sekunden}s")
            .replace("{sekunden}", String.valueOf(sek)));
        bar.setColor(parseFarbe(plugin.getConfig().getString("combat-bossbar.farbe", "WHITE")));
    }

    private void entferneBossBar(UUID uuid) {
        BossBar bar = combatBars.remove(uuid);
        if (bar != null) { bar.removeAll(); bar.setVisible(false); }
    }

    public void setCombatBossbarFarbe(String farbe) {
        plugin.getConfig().set("combat-bossbar.farbe", farbe.toUpperCase());
        plugin.saveConfigMitTimestamp();
        combatBars.forEach((uuid, bar) -> bar.setColor(parseFarbe(farbe)));
    }

    public static BarColor parseFarbe(String farbe) {
        try { return BarColor.valueOf(farbe.toUpperCase()); }
        catch (Exception e) { return BarColor.WHITE; }
    }
}
