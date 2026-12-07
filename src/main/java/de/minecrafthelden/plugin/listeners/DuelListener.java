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
        Player ziel = event.getEntity() instanceof Player player ? player : null;
        Player angreifer = null;
        if (event.getDamager() instanceof Player player) {
            angreifer = player;
        } else if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            angreifer = shooter;
        }

        boolean zielImCountdown = ziel != null
            && (plugin.getDuelManager().isInCountdown(ziel)
                || plugin.getTeamDuelManager().isInCountdown(ziel));
        boolean angreiferImCountdown = angreifer != null
            && (plugin.getDuelManager().isInCountdown(angreifer)
                || plugin.getTeamDuelManager().isInCountdown(angreifer));
        if (zielImCountdown || angreiferImCountdown) {
            event.setCancelled(true);
            return;
        }

        boolean angreiferImTeamDuel = angreifer != null
            && plugin.getTeamDuelManager().isImTeamDuel(angreifer);
        boolean zielImTeamDuel = ziel != null
            && plugin.getTeamDuelManager().isImTeamDuel(ziel);
        boolean angreiferImDuel = angreifer != null
            && plugin.getDuelManager().isImDuel(angreifer);
        boolean zielImDuel = ziel != null
            && plugin.getDuelManager().isImDuel(ziel);
        if (!angreiferImTeamDuel && !zielImTeamDuel && !angreiferImDuel && !zielImDuel) return;
        if (angreifer == null) return; // Umwelt-/Mob-Schaden bleibt erlaubt.

        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");
        boolean blockiert = true;
        String meldung = "Du kannst keine Spieler angreifen, die in einem Duel sind.";

        if (angreiferImTeamDuel && zielImTeamDuel
                && plugin.getTeamDuelManager().sindImTeamDuelMiteinander(angreifer, ziel)) {
            if (angreifer.equals(ziel)) return; // Selbstschaden ist kein Friendly Fire.
            if (plugin.getTeamDuelManager().sindImGleichenTeam(angreifer, ziel)) {
                meldung = "Friendly Fire! Du kannst dein eigenes Team nicht angreifen.";
            } else {
                blockiert = false; // Gegnerisches Team desselben Team-Duels.
            }
        } else if (angreiferImDuel && zielImDuel
                && plugin.getDuelManager().sindImDuelMiteinander(angreifer, ziel)) {
            blockiert = false;
        } else if (angreiferImTeamDuel || angreiferImDuel) {
            meldung = "Du kannst niemanden außerhalb deines Duels angreifen.";
        }

        if (blockiert) {
            event.setCancelled(true);
            angreifer.sendMessage(pre + "§c" + meldung);
        }
    }

    // Tod im Duel → kein Herz-Verlust
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player verlierer = event.getEntity();

        if (plugin.getDuelManager().isInCountdown(verlierer)) {
            plugin.getDuelManager().cancelCountdownOnDeath(verlierer,
                plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r")
                    + "§cDas Duel wurde wegen eines Todes während des Countdowns abgebrochen.");
            return;
        }
        if (plugin.getTeamDuelManager().isInCountdown(verlierer)) {
            plugin.getTeamDuelManager().cancelCountdown(verlierer,
                plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r")
                    + "§cDas Team-Duel wurde wegen eines Todes während des Countdowns abgebrochen.");
            return;
        }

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

        if (plugin.getDuelManager().isInCountdown(player)) {
            plugin.getDuelManager().cancelCountdownOnQuit(player,
                plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r")
                    + "§7Das Duel wurde abgebrochen, weil ein Spieler den Server verlassen hat.");
            return;
        }
        if (plugin.getTeamDuelManager().isInCountdown(player)) {
            plugin.getTeamDuelManager().cancelCountdown(player,
                plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r")
                    + "§7Das Team-Duel wurde abgebrochen, weil ein Spieler den Server verlassen hat.");
            return;
        }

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
