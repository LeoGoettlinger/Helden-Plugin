package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class DuelsCommand implements CommandExecutor, TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public DuelsCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");

        if (args.length == 0) { hilfe(sender, pre); return true; }

        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {

            // ── 1v1 Befehle ──────────────────────────────────────────────────

            case "request", "req", "herausfordern" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }
                if (args.length < 2) { sender.sendMessage(pre + "§cNutzung: §e/duels request <Spieler>"); return true; }
                Player ziel = Bukkit.getPlayerExact(args[1]);
                if (ziel == null) { sender.sendMessage(pre + "§eSpieler §c" + args[1] + " §cnicht online."); return true; }
                plugin.getDuelManager().sendeRequest(player, ziel);
            }

            case "accept", "annehmen" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }
                plugin.getDuelManager().acceptRequest(player);
            }

            case "decline", "ablehnen" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }
                plugin.getDuelManager().declineRequest(player);
            }

            case "status" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }
                SpielerDaten sd = plugin.getSpielerManager().get(player);
                sender.sendMessage("§8§m-----------------------------");
                sender.sendMessage(pre + "§7Deine Duelle:");
                if (sd != null) sender.sendMessage("  §7Verbleibend: §e" + sd.getDuelAnzahl());
                boolean imTeam = plugin.getTeamDuelManager().isImTeamDuel(player);
                boolean imDuel = plugin.getDuelManager().isImDuel(player) && !imTeam;
                sender.sendMessage("  §7Im 1v1-Duel:   " + (imDuel ? "§aJa" : "§cNein"));
                sender.sendMessage("  §7Im Team-Duel:  " + (imTeam ? "§aJa" : "§cNein"));
                boolean hat1v1  = plugin.getDuelManager().hatOffenenRequest(player);
                boolean hatTeam = plugin.getTeamDuelManager().hatOffenenTeamRequest(player);
                if (hat1v1)  sender.sendMessage("  §71v1-Request: §e/duels accept §7oder §c/duels decline");
                if (hatTeam) sender.sendMessage("  §7Team-Request: §e/duels team accept §7oder §c/duels team decline");
                sender.sendMessage("§8§m-----------------------------");
            }

            // ── Team-Duel Befehle (Spieler + Admin) ──────────────────────────
            //
            //  /duels team fight <Sp1,Sp2> <Sp3,Sp4>    → Request an alle
            //  /duels team accept                         → eigene Anfrage annehmen
            //  /duels team decline                        → eigene Anfrage ablehnen

            case "team" -> {
                if (args.length < 2) { hilfeTeam(sender, pre); return true; }

                switch (args[1].toLowerCase(java.util.Locale.ROOT)) {

                    // /duels team fight <Sp1,Sp2,...> <Sp3,Sp4,...>
                    case "fight", "challenge", "vs" -> {
                        if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }
                        if (args.length < 4) {
                            sender.sendMessage(pre + "§cNutzung: §e/duels team fight <Sp1,Sp2,...> <Sp3,Sp4,...>");
                            return true;
                        }
                        List<Player> teamA = aufloesen(args[2], sender, pre);
                        if (teamA == null) return true;
                        List<Player> teamB = aufloesen(args[3], sender, pre);
                        if (teamB == null) return true;

                        String err = plugin.getTeamDuelManager().sendeTeamRequest(player, teamA, teamB);
                        if (err != null) { sender.sendMessage(pre + err); return true; }
                        sender.sendMessage(pre + "§aTeam-Duel-Anfrage gesendet! Alle müssen §e/duels team request accept §atippen.");
                    }

                    // /duels team request accept|decline
                    case "request", "req" -> {
                        if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }
                        if (args.length < 3) {
                            sender.sendMessage(pre + "§e/duels team request accept §7– Annehmen");
                            sender.sendMessage(pre + "§e/duels team request decline §7– Ablehnen");
                            return true;
                        }
                        switch (args[2].toLowerCase(java.util.Locale.ROOT)) {
                            case "accept", "annehmen" -> plugin.getTeamDuelManager().accept(player);
                            case "decline", "ablehnen" -> plugin.getTeamDuelManager().decline(player);
                            default -> {
                                sender.sendMessage(pre + "§e/duels team request accept §7– Annehmen");
                                sender.sendMessage(pre + "§e/duels team request decline §7– Ablehnen");
                            }
                        }
                    }

                    default -> hilfeTeam(sender, pre);
                }
            }

            // ── Force-Duel (Admin) ────────────────────────────────────────────
            // /duels force <Sp1> <Sp2>            → 1v1 Force
            // /duels force <Sp1,Sp2> <Sp3,Sp4>   → NvN Force (sofort, kein Accept)

            case "force" -> {
                if (!sender.hasPermission("minecrafthelden.admin")) {
                    sender.sendMessage(pre + "§cKeine Berechtigung."); return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(pre + "§cNutzung: §e/duels force <Sp1> <Sp2>");
                    sender.sendMessage(pre + "§7Oder NvN: §e/duels force <Sp1,Sp2,...> <Sp3,Sp4,...>");
                    return true;
                }

                List<Player> teamA = aufloesen(args[1], sender, pre);
                if (teamA == null) return true;
                List<Player> teamB = aufloesen(args[2], sender, pre);
                if (teamB == null) return true;

                if (teamA.size() == 1 && teamB.size() == 1) {
                    // 1v1 Force
                    String err = forceDuel1v1(teamA.get(0), teamB.get(0));
                    if (err != null) { sender.sendMessage(pre + err); return true; }
                    sender.sendMessage(pre + "§aForce-Duel gestartet: §e" + teamA.get(0).getName()
                        + " §7vs §e" + teamB.get(0).getName());
                } else {
                    // NvN Force (sofort, kein Request/Accept)
                    String err = plugin.getTeamDuelManager().forceTeamDuel(teamA, teamB);
                    if (err != null) { sender.sendMessage(pre + err); return true; }
                    sender.sendMessage(pre + "§aForce-Team-Duel gestartet!");
                }
            }

            // ── Admin Einstellungen ───────────────────────────────────────────

            case "aktiv" -> {
                if (!sender.hasPermission("minecrafthelden.admin")) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                if (args.length < 2) {
                    boolean j = plugin.getConfig().getBoolean("duels.aktiv", true);
                    sender.sendMessage(pre + "§7Duels: " + (j ? "§aAN" : "§cAUS")); return true;
                }
                boolean w = args[1].equalsIgnoreCase("an") || args[1].equalsIgnoreCase("true");
                plugin.getConfig().set("duels.aktiv", w);
                plugin.saveConfigMitTimestamp();
                sender.sendMessage(pre + "§7Duels: " + (w ? "§aAN" : "§cAUS"));
            }

            case "set" -> {
                if (!sender.hasPermission("minecrafthelden.admin")) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                if (args.length < 3) { sender.sendMessage(pre + "§cNutzung: §e/duels set <Spieler> <Anzahl>"); return true; }
                int anzahl;
                try { anzahl = Integer.parseInt(args[2]); }
                catch (NumberFormatException e) { sender.sendMessage(pre + "§cUngültige Zahl."); return true; }
                if (anzahl < 0) { sender.sendMessage(pre + "§cAnzahl darf nicht negativ sein."); return true; }
                SpielerDaten sd = plugin.getSpielerManager().getOderErstelle(args[1]);
                sd.setDuelAnzahl(anzahl);
                plugin.getSpielerManager().speichern();
                sender.sendMessage(pre + "§eDuelle von §a" + args[1] + " §aauf §e" + anzahl + " §agesetzt.");
                Player ziel = plugin.getSpielerManager().getOnlinePlayer(sd);
                if (ziel != null) ziel.sendMessage(pre + "§7Deine Duelle wurden auf §e" + anzahl + " §7gesetzt.");
            }

            case "setspawn" -> {
                if (!sender.hasPermission("minecrafthelden.admin")) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }
                plugin.getDuelManager().setDuelSpawn(player.getLocation());
                sender.sendMessage(pre + "§aDuel-Spawn auf deiner Position gesetzt!");
            }

            case "farbe" -> {
                if (!sender.hasPermission("minecrafthelden.admin")) { sender.sendMessage(pre + "§cKeine Berechtigung."); return true; }
                if (args.length < 3) { sender.sendMessage(pre + "§cNutzung: §e/duels farbe <combat|duel> <Farbe>"); return true; }
                String typ   = args[1].toLowerCase(java.util.Locale.ROOT);
                String farbe = args[2].toUpperCase(java.util.Locale.ROOT);
                List<String> gueltig = List.of("PINK","BLUE","RED","GREEN","YELLOW","PURPLE","WHITE");
                if (!gueltig.contains(farbe)) {
                    sender.sendMessage(pre + "§cGültige Farben: " + String.join(", ", gueltig)); return true;
                }
                if (typ.equals("combat")) {
                    plugin.getCombatManager().setCombatBossbarFarbe(farbe);
                    sender.sendMessage(pre + "§7Combat-Bossbar Farbe: §e" + farbe);
                } else if (typ.equals("duel")) {
                    plugin.getConfig().set("duels.duel-combat-farbe", farbe);
                    plugin.saveConfigMitTimestamp();
                    sender.sendMessage(pre + "§7Duel-Combat Farbe: §e" + farbe);
                } else {
                    sender.sendMessage(pre + "§cTyp muss §ecombat §coder §eduel §csein.");
                }
            }

            default -> hilfe(sender, pre);
        }
        return true;
    }

    // ── Helfer ────────────────────────────────────────────────────────────────

    /**
     * Löst einen kommagetrennten Spieler-String auf.
     * Gibt null zurück und sendet Fehlermeldung bei unbekannten Spielern.
     */
    private List<Player> aufloesen(String input, CommandSender sender, String pre) {
        List<Player> liste = new ArrayList<>();
        for (String name : input.split(",")) {
            name = name.trim();
            if (name.isEmpty()) continue;
            Player p = Bukkit.getPlayerExact(name);
            if (p == null) { sender.sendMessage(pre + "§e" + name + " §cist nicht online."); return null; }
            liste.add(p);
        }
        if (liste.isEmpty()) { sender.sendMessage(pre + "§cKeine Spieler angegeben."); return null; }
        return liste;
    }

    private String forceDuel1v1(Player p1, Player p2) {
        if (p1.equals(p2)) return "§cBeide Spieler sind identisch.";
        if (plugin.getDuelManager().isImDuel(p1)) return "§e" + p1.getName() + " §cist bereits in einem Duel.";
        if (plugin.getDuelManager().isImDuel(p2)) return "§e" + p2.getName() + " §cist bereits in einem Duel.";
        if (plugin.getTeamDuelManager().isImTeamDuel(p1)) return "§e" + p1.getName() + " §cist bereits in einem Team-Duel.";
        if (plugin.getTeamDuelManager().isImTeamDuel(p2)) return "§e" + p2.getName() + " §cist bereits in einem Team-Duel.";
        plugin.getDuelManager().starteCountdownPublic(p1, p2);
        return null;
    }

    // ── TabCompleter ─────────────────────────────────────────────────────────

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> result = new ArrayList<>();
        boolean admin = sender.hasPermission("minecrafthelden.admin");

        if (args.length == 1) {
            List<String> sub = new ArrayList<>(List.of("request", "accept", "decline", "status", "team"));
            if (admin) sub.addAll(List.of("force", "aktiv", "set", "setspawn", "farbe"));
            for (String s : sub) if (s.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))) result.add(s);
            return result;
        }

        if (args.length == 2) {
            switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "request" -> Bukkit.getOnlinePlayers().forEach(p -> {
                    if (!p.getName().equals(sender.getName())
                        && p.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[1].toLowerCase(java.util.Locale.ROOT)))
                        result.add(p.getName());
                });
                case "force" -> Bukkit.getOnlinePlayers().forEach(p -> {
                    if (p.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) result.add(p.getName());
                });
                case "team" -> List.of("fight", "request")
                    .forEach(s -> { if (s.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) result.add(s); });
                case "aktiv" -> List.of("an","aus").forEach(s -> { if (s.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) result.add(s); });
                case "set" -> plugin.getSpielerManager().alle().forEach(sd -> {
                    if (sd.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) result.add(sd.getName());
                });
                case "farbe" -> List.of("combat","duel").forEach(s -> { if (s.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) result.add(s); });
            }
        }

        if (args.length == 3) {
            switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "force" -> Bukkit.getOnlinePlayers().forEach(p -> {
                    if (p.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) result.add(p.getName());
                });
                case "farbe" -> List.of("PINK","BLUE","RED","GREEN","YELLOW","PURPLE","WHITE")
                    .forEach(f -> { if (f.toLowerCase(java.util.Locale.ROOT).startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) result.add(f); });
                case "set" -> List.of("0","1","2","3","4","5")
                    .forEach(n -> { if (n.startsWith(args[2])) result.add(n); });
                case "team" -> {
                    if (args[1].equalsIgnoreCase("fight")) {
                        Bukkit.getOnlinePlayers().forEach(p -> {
                            if (p.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) result.add(p.getName());
                        });
                    } else if (args[1].equalsIgnoreCase("request") || args[1].equalsIgnoreCase("req")) {
                        List.of("accept", "decline").forEach(s -> {
                            if (s.startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) result.add(s);
                        });
                    }
                }
            }
        }

        if (args.length == 4 && args[0].equalsIgnoreCase("team")
                && args[1].equalsIgnoreCase("fight")) {
            Bukkit.getOnlinePlayers().forEach(p -> {
                if (p.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[3].toLowerCase(java.util.Locale.ROOT))) result.add(p.getName());
            });
        }

        return result;
    }

    // ── Hilfe ─────────────────────────────────────────────────────────────────

    private void hilfe(CommandSender sender, String pre) {
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage("§e§lDuel Befehle:");
        sender.sendMessage("§e/duels request <Spieler> §8– §71v1 anfragen");
        sender.sendMessage("§e/duels accept §8– §71v1 Anfrage annehmen");
        sender.sendMessage("§e/duels decline §8– §71v1 Anfrage ablehnen");
        sender.sendMessage("§e/duels status §8– §7Dein Status");
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage("§e§lTeam-Duel Befehle:");
        sender.sendMessage("§e/duels team fight <Sp1,Sp2,...> <Sp3,Sp4,...> §8– §7Anfrage senden");
        sender.sendMessage("§e/duels team request accept §8– §7Team-Duel annehmen");
        sender.sendMessage("§e/duels team request decline §8– §7Team-Duel ablehnen");
        if (sender.hasPermission("minecrafthelden.admin")) {
            sender.sendMessage("§8§m-----------------------------");
            sender.sendMessage("§e§lAdmin-Befehle:");
            sender.sendMessage("§e/duels force <Sp1> <Sp2> §8– §71v1 Force-Duel (sofort)");
            sender.sendMessage("§e/duels force <Sp1,Sp2> <Sp3,Sp4> §8– §7NvN Force-Duel (sofort)");
            sender.sendMessage("§e/duels aktiv <an|aus> §8– §7Duels ein-/ausschalten");
            sender.sendMessage("§e/duels set <Spieler> <Anzahl> §8– §7Duelle setzen");
            sender.sendMessage("§e/duels setspawn §8– §7Duel-Spawn setzen");
            sender.sendMessage("§e/duels farbe <combat|duel> <Farbe> §8– §7Bossbar-Farbe");
        }
        sender.sendMessage("§8§m-----------------------------");
    }

    private void hilfeTeam(CommandSender sender, String pre) {
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage(pre + "§e§lTeam-Duel Befehle:");
        sender.sendMessage("§e/duels team fight <Sp1,Sp2,...> <Sp3,Sp4,...> §8– §7Anfrage an alle senden");
        sender.sendMessage("§e/duels team request accept §8– §7Team-Duel annehmen");
        sender.sendMessage("§e/duels team request decline §8– §7Team-Duel ablehnen");
        sender.sendMessage("§7Alle müssen akzeptieren, bevor der Countdown startet!");
        sender.sendMessage("§8§m-----------------------------");
    }
}
