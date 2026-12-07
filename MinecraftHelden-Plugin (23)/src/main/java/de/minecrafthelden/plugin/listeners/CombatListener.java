package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

public class CombatListener implements Listener {

    private final MinecraftHeldenPlugin plugin;

    public CombatListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player geschaedigt)) return;

        // Angreifer ermitteln – direkt ODER via Projektil (Pfeil, Trident, etc.)
        Player angreifer = null;
        if (event.getDamager() instanceof Player p) {
            angreifer = p;
        } else if (event.getDamager() instanceof Projectile proj
                   && proj.getShooter() instanceof Player p) {
            angreifer = p;
        }

        if (angreifer == null) return; // Mob/Umwelt → kein Combat-Tag
        if (angreifer.equals(geschaedigt)) return; // Selbst-Schaden → kein Combat-Tag

        // Im 1v1-Duel miteinander → kein normaler Combat-Tag (Bossbar des Duels reicht)
        if (plugin.getDuelManager().sindImDuelMiteinander(angreifer, geschaedigt)) return;

        // Im Team-Duel → ebenfalls kein Combat-Tag (würde unnötig Bossbar + Command-Lock setzen)
        if (plugin.getTeamDuelManager().sindImTeamDuelMiteinander(angreifer, geschaedigt)) return;

        plugin.getCombatManager().setCombat(angreifer, geschaedigt);
    }
}
