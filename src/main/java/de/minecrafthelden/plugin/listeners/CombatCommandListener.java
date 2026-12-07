package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.List;

public class CombatCommandListener implements Listener {

    private final MinecraftHeldenPlugin plugin;

    public CombatCommandListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        // Feature aktiv?
        if (!plugin.getConfig().getBoolean("combat.command-lock-aktiv", true)) return;

        Player player = event.getPlayer();

        // Admins mit Bypass-Permission dürfen immer
        if (player.hasPermission("minecrafthelden.bypass")) return;
        if (player.hasPermission("minecrafthelden.admin")) return;

        // Im Kampf?
        if (!plugin.getCombatManager().isImCombat(player)) return;

        // Welcher Command wird ausgeführt? (ohne /)
        String message = event.getMessage();
        String command = message.substring(1).split(" ")[0].toLowerCase(java.util.Locale.ROOT);

        // Whitelist prüfen
        List<String> erlaubt = plugin.getConfig().getStringList("combat.erlaubte-commands");
        for (String e : erlaubt) {
            if (command.equalsIgnoreCase(e)) return; // erlaubt → durchlassen
        }

        // Blockieren
        event.setCancelled(true);

        int sekunden = plugin.getCombatManager().getVerbleibendeSekunden(player);
        String nachricht = plugin.getConfig()
            .getString("combat.command-lock-nachricht",
                "§cDu kannst im Kampf keine Befehle benutzen! §8(§e{sekunden}s§8)")
            .replace("{sekunden}", String.valueOf(sekunden));

        player.sendMessage(nachricht);
    }
}
