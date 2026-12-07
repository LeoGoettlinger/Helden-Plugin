package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * /combat <set|remove|setdauer|status> [Spieler] [Sekunden]
 *
 * Subcommands:
 *   set <Spieler>              – Setzt Spieler in Combat (mit max-dauer aus Config)
 *   set <Spieler> <Sekunden>   – Setzt Spieler in Combat mit genauer Dauer
 *   remove <Spieler>           – Entfernt Spieler aus Combat
 *   setdauer <Spieler> <Sek>   – Setzt verbleibende Combat-Zeit (ohne Nachricht)
 *   status [Spieler]           – Zeigt Combat-Status eines Spielers (oder sich selbst)
 */
public class CombatCommand implements CommandExecutor, TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public CombatCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");

        // status darf auch ohne Admin-Permission von Spielern genutzt werden (eigener Status)
        boolean isAdmin = sender.hasPermission("minecrafthelden.admin");

        if (args.length == 0) {
            if (isAdmin) {
                hilfe(sender, pre);
            } else if (sender instanceof Player player) {
                zeigeStatus(sender, player, pre);
            } else {
                sender.sendMessage(pre + "§cNutzung: §e/combat <set|remove|setdauer|status> ...");
            }
            return true;
        }

        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {

            // ── status ───────────────────────────────────────────────────────────
            case "status" -> {
                if (args.length >= 2) {
                    // anderer Spieler → nur Admin
                    if (!isAdmin) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                    Player ziel = Bukkit.getPlayerExact(args[1]);
                    if (ziel == null) { sender.sendMessage(pre + "§eSpieler §c" + args[1] + " §cnicht online."); return true; }
                    zeigeStatus(sender, ziel, pre);
                } else {
                    // eigener Status → immer erlaubt
                    if (!(sender instanceof Player player)) { sender.sendMessage(pre + "§cNutzung: §e/combat status <Spieler>"); return true; }
                    zeigeStatus(sender, player, pre);
                }
            }

            // ── set ──────────────────────────────────────────────────────────────
            case "set" -> {
                if (!isAdmin) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                if (args.length < 2) { sender.sendMessage(pre + "§cNutzung: §e/combat set <Spieler> [Sekunden]"); return true; }

                Player ziel = Bukkit.getPlayerExact(args[1]);
                if (ziel == null) { sender.sendMessage(pre + "§eSpieler §c" + args[1] + " §cnicht online."); return true; }

                int sekunden;
                if (args.length >= 3) {
                    try {
                        sekunden = Integer.parseInt(args[2]);
                    } catch (NumberFormatException e) {
                        sender.sendMessage(pre + "§cUngültige Zahl: §e" + args[2]); return true;
                    }
                    if (sekunden <= 0) { sender.sendMessage(pre + "§cDie Dauer muss mindestens 1 Sekunde sein."); return true; }
                    if (sekunden > 3600) { sender.sendMessage(pre + "§cMaximal 3600 Sekunden (1 Stunde)."); return true; }
                } else {
                    sekunden = plugin.getConfig().getInt("combat.max-dauer", 30);
                }

                plugin.getCombatManager().setzeCombatAdmin(ziel, sekunden);
                sender.sendMessage(pre + "§e" + ziel.getName() + " §7wurde für §e" + sekunden + "s §7in Combat gesetzt.");
                ziel.sendMessage(pre + "§cDu wurdest von einem Admin für §e" + sekunden + "s §cin Combat gesetzt!");
            }

            // ── remove ───────────────────────────────────────────────────────────
            case "remove", "entfernen" -> {
                if (!isAdmin) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                if (args.length < 2) { sender.sendMessage(pre + "§cNutzung: §e/combat remove <Spieler>"); return true; }

                Player ziel = Bukkit.getPlayerExact(args[1]);
                if (ziel == null) { sender.sendMessage(pre + "§eSpieler §c" + args[1] + " §cnicht online."); return true; }

                if (!plugin.getCombatManager().isImCombat(ziel)) {
                    sender.sendMessage(pre + "§e" + ziel.getName() + " §cist nicht im Combat."); return true;
                }

                plugin.getCombatManager().entferneCombat(ziel.getUniqueId());
                sender.sendMessage(pre + "§e" + ziel.getName() + " §7wurde aus dem Combat entfernt.");
                ziel.sendMessage(pre + "§aDu wurdest von einem Admin aus dem Combat entfernt.");
            }

            // ── setdauer ─────────────────────────────────────────────────────────
            // Setzt die verbleibende Combat-Zeit exakt (ohne neue Nachricht an Spieler)
            case "setdauer", "zeit" -> {
                if (!isAdmin) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                if (args.length < 3) { sender.sendMessage(pre + "§cNutzung: §e/combat setdauer <Spieler> <Sekunden>"); return true; }

                Player ziel = Bukkit.getPlayerExact(args[1]);
                if (ziel == null) { sender.sendMessage(pre + "§eSpieler §c" + args[1] + " §cnicht online."); return true; }

                int sekunden;
                try {
                    sekunden = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    sender.sendMessage(pre + "§cUngültige Zahl: §e" + args[2]); return true;
                }
                if (sekunden <= 0) { sender.sendMessage(pre + "§cDie Dauer muss mindestens 1 Sekunde sein."); return true; }
                if (sekunden > 3600) { sender.sendMessage(pre + "§cMaximal 3600 Sekunden (1 Stunde)."); return true; }

                if (!plugin.getCombatManager().isImCombat(ziel)) {
                    sender.sendMessage(pre + "§e" + ziel.getName() + " §cist nicht im Combat. Nutze §e/combat set §cum ihn in Combat zu setzen.");
                    return true;
                }

                plugin.getCombatManager().setzeCombatDauer(ziel, sekunden);
                sender.sendMessage(pre + "§7Combat-Zeit von §e" + ziel.getName() + " §7auf §e" + sekunden + "s §7gesetzt.");
                ziel.sendMessage(pre + "§7Deine Combat-Zeit wurde auf §e" + sekunden + "s §7gesetzt.");
            }

            default -> {
                if (isAdmin) hilfe(sender, pre);
                else sender.sendMessage(pre + "§cUnbekannter Befehl. §e/combat status");
            }
        }
        return true;
    }

    private void zeigeStatus(CommandSender sender, Player ziel, String pre) {
        boolean imCombat = plugin.getCombatManager().isImCombat(ziel);
        int sek = imCombat ? plugin.getCombatManager().getVerbleibendeSekunden(ziel) : 0;
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage(pre + "§eCombat-Status: §e" + ziel.getName());
        sender.sendMessage("  §7Im Combat: " + (imCombat ? "§a§lJA §8(§e" + formatZeit(sek) + "§8 verbleibend)" : "§cNein"));
        sender.sendMessage("§8§m-----------------------------");
    }

    private void hilfe(CommandSender sender, String pre) {
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage(pre + "§e§lCombat-Admin-Befehle:");
        sender.sendMessage("§e/combat set <Spieler> §8– §7In Combat setzen (max-dauer)");
        sender.sendMessage("§e/combat set <Spieler> <Sek> §8– §7Mit fixer Dauer in Combat setzen");
        sender.sendMessage("§e/combat remove <Spieler> §8– §7Aus Combat entfernen");
        sender.sendMessage("§e/combat setdauer <Spieler> <Sek> §8– §7Combat-Zeit ändern");
        sender.sendMessage("§e/combat status [Spieler] §8– §7Combat-Status anzeigen");
        sender.sendMessage("§8§m-----------------------------");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> result = new ArrayList<>();
        boolean admin = sender.hasPermission("minecrafthelden.admin");

        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("status"));
            if (admin) subs.addAll(List.of("set", "remove", "setdauer"));
            subs.forEach(s -> { if (s.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))) result.add(s); });
            return result;
        }

        if (args.length == 2) {
            switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "set", "remove", "setdauer", "status" ->
                    Bukkit.getOnlinePlayers().forEach(p -> {
                        if (p.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[1].toLowerCase(java.util.Locale.ROOT)))
                            result.add(p.getName());
                    });
            }
        }

        if (args.length == 3 && admin) {
            switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "set", "setdauer" ->
                    List.of("5", "10", "15", "30", "60", "120").forEach(s -> {
                        if (s.startsWith(args[2])) result.add(s);
                    });
            }
        }

        return result;
    }

    private String formatZeit(int sek) {
        int m = sek / 60, s = sek % 60;
        return m > 0 ? m + ":" + String.format("%02d", s) : sek + "s";
    }
}
