package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

public class PlayerDeathListener implements Listener {

    private final MinecraftHeldenPlugin plugin;

    public PlayerDeathListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    // Priorität HIGH → läuft VOR DuelListener (HIGHEST).
    // Wichtig: Bei MONITOR würde DuelListener zuerst den Spieler aus der Duel-Map entfernen,
    // isImDuel() gäbe dann false zurück → Herz-Verlust trotz Duel!
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player gestorben = event.getEntity();

        // Im 1v1-Duel oder Team-Duel → kein Herz-Verlust (wird vom DuelListener gehandelt)
        if (plugin.getDuelManager().isImDuel(gestorben)) return;
        if (plugin.getTeamDuelManager().isImTeamDuel(gestorben)) return;

        // Kein Combat → kein Herz-Verlust (Monster, Fall, Feuer, etc.)
        // Herz-Verlust nur wenn der Spieler kurz vorher von einem anderen Spieler getroffen wurde.
        if (!plugin.getCombatManager().isImCombat(gestorben)) return;

        String killerName = gestorben.getKiller() != null ? gestorben.getKiller().getName() : null;
        plugin.getSpielerManager().verarbeiteHerzVerlust(gestorben, killerName);

        // Combat-Tag nach dem Tod entfernen (sonst bleibt er bis Timer abläuft)
        plugin.getCombatManager().entferneCombat(gestorben.getUniqueId());
    }
}
