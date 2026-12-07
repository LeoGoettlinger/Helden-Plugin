package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerRespawnEvent;

public class PlayerRespawnListener implements Listener {

    private final MinecraftHeldenPlugin plugin;

    public PlayerRespawnListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        org.bukkit.Location pendingReturn = plugin.getDuelManager().consumePendingReturn(player.getUniqueId());
        if (pendingReturn != null) event.setRespawnLocation(pendingReturn);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) plugin.getActionBarManager().sofortAktualisieren(player);
        }, 5L);
    }
}
