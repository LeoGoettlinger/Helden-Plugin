package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class PlayerJoinListener implements Listener {

    private final MinecraftHeldenPlugin plugin;

    public PlayerJoinListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        SpielerDaten sd = plugin.getSpielerManager().ladeOderErstelle(player);

        plugin.getCountdownManager().spielerHinzufuegen(player);

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            plugin.getDuelManager().returnPending(player);
            plugin.getNametagManager().aktualisiere(player);
            plugin.getActionBarManager().sofortAktualisieren(player);
            plugin.getItemLimitManager().pruefeInventar(player);

            if (sd.isAusgeschieden() && plugin.getConfig().getBoolean("spiel-aktiv", true)) {
                // AusgeschiedenManager übernimmt: Bann prüfen, Spectator setzen,
                // oder Comeback auslösen wenn Zeit abgelaufen
                plugin.getAusgeschiedenManager().pruefeBeimLogin(player);
            }
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        boolean inAnyDuel = plugin.getDuelManager().isImDuel(player)
            || plugin.getTeamDuelManager().isImTeamDuel(player);
        if (!inAnyDuel) {
            plugin.getCombatManager().verarbeiteCombatLog(player);
        }

        plugin.getNametagManager().entferne(player);
    }
}