package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class DuelListener implements Listener {

    private final MinecraftHeldenPlugin plugin;

    public DuelListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    // Schaden-Kontrolle: Friendly-Fire + Externe Angriffe blockieren
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player geschaedigt)) return;

        boolean imDuel     = plugin.getDuelManager().isImDuel(geschaedigt);
        boolean imTeamDuel = plugin.getTeamDuelManager().isImTeamDuel(geschaedigt);
        if (!imDuel && !imTeamDuel) return;

        // Angreifer ermitteln (direkt oder via Projektil)
        Player angreifer = null;
        if (event.getDamager() instanceof Player p) {
            angreifer = p;
        } else if (event.getDamager() instanceof Projectile proj
                   && proj.getShooter() instanceof Player p) {
            angreifer = p;
        }
        if (angreifer == null) return; // Mob/Umwelt → erlaubt

        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");

        // ── Team-Duel Logik ──
        if (imTeamDuel) {
            // Friendly-Fire im selben Team blockieren
            if (plugin.getTeamDuelManager().sindImGleichenTeam(angreifer, geschaedigt)) {
                event.setCancelled(true);
                angreifer.sendMessage(pre + "§cFriendly Fire! Du kannst dein eigenes Team nicht angreifen.");
                return;
            }
            // Spieler aus dem gleichen Team-Duel (gegnerisches Team) → erlaubt
            if (plugin.getTeamDuelManager().sindImTeamDuelMiteinander(angreifer, geschaedigt)) return;
            // Externer Angriff → blockieren
            event.setCancelled(true);
            angreifer.sendMessage(pre + "§cDu kannst keine Spieler angreifen die in einem Duel sind!");
            return;
        }

        // ── 1v1 Duel Logik ──
        if (plugin.getDuelManager().sindImDuelMiteinander(angreifer, geschaedigt)) return;
        event.setCancelled(true);
        angreifer.sendMessage(pre + "§cDu kannst keine Spieler angreifen die in einem Duel sind!");
    }

    // Tod im Duel → kein Herz-Verlust
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player verlierer = event.getEntity();

        // ── Team-Duel Tod ──
        if (plugin.getTeamDuelManager().isImTeamDuel(verlierer)) {
            plugin.getTeamDuelManager().verarbeiteTeamTod(verlierer);
            plugin.getCombatManager().entferneCombat(verlierer.getUniqueId());
            return; // kein Herz-Verlust
        }

        // ── 1v1 Duel Tod ──
        if (!plugin.getDuelManager().isImDuel(verlierer)) return;

        Player gewinner = verlierer.getKiller();
        if (gewinner != null && plugin.getDuelManager().sindImDuelMiteinander(verlierer, gewinner)) {
            plugin.getDuelManager().beendeDuel(gewinner, verlierer);
        } else {
            plugin.getDuelManager().beendeDuelDurchAbgang(verlierer);
        }
        plugin.getCombatManager().entferneCombat(verlierer.getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Team-Duel Abgang
        if (plugin.getTeamDuelManager().isImTeamDuel(player)) {
            plugin.getTeamDuelManager().verarbeiteTeamAbgang(player);
            return;
        }

        // 1v1 Duel Abgang
        if (plugin.getDuelManager().isImDuel(player)) {
            plugin.getDuelManager().beendeDuelDurchAbgang(player);
        }
    }
}
