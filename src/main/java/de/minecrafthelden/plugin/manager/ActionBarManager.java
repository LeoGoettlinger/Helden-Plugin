package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

public class ActionBarManager {

    private final MinecraftHeldenPlugin plugin;
    private BukkitTask task;

    public ActionBarManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        int ticks = Math.max(1, plugin.getConfig().getInt("actionbar-ticks", 10));
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) senden(p);
        }, ticks, ticks);
    }

    public void stop() { if (task != null) task.cancel(); }

    public void aktualisiereAlle() {
        for (Player p : Bukkit.getOnlinePlayers()) senden(p);
    }

    public void sofortAktualisieren(Player player) { senden(player); }

    private void senden(Player player) {
        SpielerManager sm = plugin.getSpielerManager();
        SpielerDaten sd = sm.get(player);
        if (sd == null || sd.isAusgeschieden()) return;

        StringBuilder text = new StringBuilder();

        if (sd.isAufLinkedHeart()) {
            // Phase 2: nur Linked-Heart anzeigen
            String partnerName = sd.getLinkedHeartPartner();
            if (partnerName.isEmpty()) {
                text.append("§c§lLinked-Heart §7(kein Partner)");
            } else {
                Player partnerOnline = Bukkit.getPlayerExact(partnerName);
                String farbePartner = partnerOnline != null ? "§e" : "§8";
                text.append("§c§lLinked-Heart: ").append(farbePartner).append(partnerName);
            }
        } else {
            // Phase 1: Herzen
            boolean partnerAufLH = hatPartnerAufLinkedHeart(sd, sm);
            text.append(sd.getHerzAnzeige(partnerAufLH));

            // Partner nur zeigen wenn enthüllt
            if (partnerAufLH && sd.hatPartner()) {
                String partnerName = sd.getLinkedHeartPartner();
                Player partnerOnline = Bukkit.getPlayerExact(partnerName);
                String farbePartner = partnerOnline != null ? "§e" : "§8";
                text.append(" §8| §c§lLinked-Heart: ").append(farbePartner).append(partnerName);
            }
        }

        // Combat-Timer (nicht im Duel zeigen, da Bossbar das übernimmt)
        CombatManager cm = plugin.getCombatManager();
        boolean imDuel = plugin.getDuelManager() != null && plugin.getDuelManager().isImDuel(player);
        boolean imTeamDuel = plugin.getTeamDuelManager() != null
            && plugin.getTeamDuelManager().isImTeamDuel(player);
        if (!imDuel && !imTeamDuel && cm != null && cm.isImCombat(player)) {
            text.append("   §c⚔ §e").append(cm.getVerbleibendeSekunden(player)).append("s");
        }

        Component bar = LegacyComponentSerializer.legacySection().deserialize(text.toString());
        player.sendActionBar(bar);
    }

    private boolean hatPartnerAufLinkedHeart(SpielerDaten sd, SpielerManager sm) {
        if (!sd.hatPartner()) return false;
        SpielerDaten partner = sm.get(sd.getLinkedHeartPartner());
        return partner != null && partner.isAufLinkedHeart();
    }
}
