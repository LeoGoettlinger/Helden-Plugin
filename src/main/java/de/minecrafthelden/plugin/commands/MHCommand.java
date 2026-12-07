package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.manager.AusgeschiedenManager;
import org.bukkit.command.TabCompleter;
import java.util.List;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class MHCommand implements CommandExecutor, TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public MHCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");

        if (!sender.hasPermission("minecrafthelden.admin")) {
            sender.sendMessage(pre + "§cKeine Berechtigung.");
            return true;
        }

        if (args.length == 0) { hilfe(sender, pre); return true; }

        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {

            case "reload" -> {
                plugin.ladeConfigNeu();
                sender.sendMessage(pre + "§aconfig.yml neu eingelesen!");
            }

            case "start" -> {
                plugin.getConfig().set("spiel-aktiv", true);
                plugin.saveConfigMitTimestamp();
                Bukkit.broadcastMessage(pre + "§aDas Spiel wurde §l§agestartet§r§a!");
            }

            case "stop" -> {
                plugin.getConfig().set("spiel-aktiv", false);
                plugin.saveConfigMitTimestamp();
                Bukkit.broadcastMessage(pre + "§cDas Spiel wurde §l§cgestoppt§r§c.");
            }

            case "reset" -> {
                if (args.length >= 2) {
                    plugin.getSpielerManager().reset(args[1]);
                    sender.sendMessage(pre + "§aHerzen von §e" + args[1] + " §azurückgesetzt.");
                } else {
                    plugin.getSpielerManager().resetAlle();
                    Bukkit.broadcastMessage(pre + "§aAlle Herzen wurden §l§azurückgesetzt§r§a!");
                }
            }

            case "setleben" -> {
                if (args.length < 3) {
                    sender.sendMessage(pre + "§cNutzung: §e/mh setleben <Spieler> <Zahl>"); return true;
                }
                int anzahl;
                try { anzahl = Integer.parseInt(args[2]); }
                catch (NumberFormatException e) { sender.sendMessage(pre + "§cUngültige Zahl."); return true; }

                SpielerDaten sd = plugin.getSpielerManager().getOderErstelle(args[1]);
                if (anzahl > sd.getMaxHerzen()) sd.setMaxHerzen(anzahl);
                sd.setHerzen(anzahl);
                if (anzahl <= 0) {
                    sd.setAufLinkedHeart(true);
                } else {
                    sd.setAufLinkedHeart(false);
                    sd.setAusgeschieden(false);
                    sd.setBannBis(0L);
                }
                plugin.getSpielerManager().speichern();
                sender.sendMessage(pre + "§aHerzen von §e" + args[1] + " §aauf §e" + anzahl + " §agesetzt.");

                Player online = plugin.getSpielerManager().getOnlinePlayer(sd);
                if (online != null) {
                    if (anzahl > 0 && online.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
                        online.setGameMode(org.bukkit.GameMode.SURVIVAL);
                    }
                    online.sendMessage(pre + "§7Deine Herzen wurden gesetzt: " + sd.getHerzAnzeige());
                    plugin.getActionBarManager().sofortAktualisieren(online);
                }
            }

            // ── NEU: /mh unban <Spieler> ──────────────────────────────────────
            case "unban" -> {
                if (args.length < 2) {
                    sender.sendMessage(pre + "§cNutzung: §e/mh unban <Spieler>"); return true;
                }
                boolean ok = plugin.getAusgeschiedenManager().unban(args[1]);
                if (ok) {
                    sender.sendMessage(pre + "§a§e" + args[1] + " §awurde entbannt und zurückgesetzt.");
                    Bukkit.broadcastMessage(pre + "§e" + args[1] + " §7wurde von einem Admin zurückgeholt!");
                } else {
                    sender.sendMessage(pre + "§cSpieler §e" + args[1] + " §cnicht gefunden.");
                }
            }

            // ── NEU: /mh ausgeschieden <Spieler> – Status anzeigen ────────────
            case "ausgeschieden" -> {
                if (args.length < 2) {
                    // Alle ausgeschiedenen anzeigen
                    sender.sendMessage("§8§m-----------------------------");
                    sender.sendMessage(pre + "§eAusgeschiedene Spieler:");
                    long count = 0;
                    for (SpielerDaten sd : plugin.getSpielerManager().alle()) {
                        if (!sd.isAusgeschieden()) continue;
                        count++;
                        String bannInfo;
                        if (sd.isPermaBan()) bannInfo = "§cPermanent";
                        else if (sd.isTempGebannt()) bannInfo = "§eTempBan §8(§e" + sd.getBannRestZeit() + "§8)";
                        else bannInfo = "§7Spectator/Kick";
                        sender.sendMessage("§c✗ §e" + sd.getName() + " §8– " + bannInfo);
                    }
                    if (count == 0) sender.sendMessage("§7Keine ausgeschiedenen Spieler.");
                    sender.sendMessage("§8§m-----------------------------");
                } else {
                    // Einzelspieler-Info
                    SpielerDaten sd = plugin.getSpielerManager().get(args[1]);
                    if (sd == null) { sender.sendMessage(pre + "§cSpieler nicht gefunden."); return true; }
                    sender.sendMessage("§8§m-----------------------------");
                    sender.sendMessage(pre + "§eStatus: §e" + sd.getName());
                    sender.sendMessage("§7Ausgeschieden: " + (sd.isAusgeschieden() ? "§cJa" : "§aNein"));
                    sender.sendMessage("§7Bann: " + (sd.isBannAktiv()
                        ? (sd.isPermaBan() ? "§cPermanent" : "§eTempBan §8(§e" + sd.getBannRestZeit() + "§8)")
                        : "§aKeiner"));
                    sender.sendMessage("§7Herzen: §e" + sd.getHerzen() + "§7/§e" + sd.getMaxHerzen());
                    sender.sendMessage("§8§m-----------------------------");
                }
            }

            case "create" -> {
                if (args.length < 3) {
                    sender.sendMessage(pre + "§cNutzung: §e/mh create <Spieler1> <Spieler2>"); return true;
                }
                if (args[1].equalsIgnoreCase(args[2])) {
                    sender.sendMessage(pre + "§cEin Spieler kann nicht mit sich selbst verlinkt sein.");
                    return true;
                }
                if (!plugin.getSpielerManager().setzePartner(args[1], args[2])) {
                    sender.sendMessage(pre + "§cEin Spieler kann nicht mit sich selbst verlinkt sein.");
                    return true;
                }
                sender.sendMessage(pre + "§e" + args[1] + " §7& §e" + args[2] + " §7sind jetzt Linked-Heart-Partner! §c💔");
                for (String n : new String[]{args[1], args[2]}) {
                    SpielerDaten sd = plugin.getSpielerManager().get(n);
                    if (sd != null) {
                        Player online = plugin.getSpielerManager().getOnlinePlayer(sd);
                        if (online != null) {
                            String other = n.equalsIgnoreCase(args[1]) ? args[2] : args[1];
                            online.sendMessage(pre + "§7Du wurdest mit §e" + other + " §7verlinkt! §c💔");
                        }
                    }
                }
                plugin.getActionBarManager().aktualisiereAlle();
            }

            case "add" -> {
                if (args.length < 3) {
                    sender.sendMessage(pre + "§cNutzung: §e/mh add <BestehenderSpieler> <NeuerPartner>"); return true;
                }
                SpielerDaten sdB = plugin.getSpielerManager().get(args[1]);
                if (sdB == null) { sender.sendMessage(pre + "§cSpieler §e" + args[1] + " §cnicht gefunden."); return true; }
                if (!plugin.getSpielerManager().setzePartner(args[1], args[2])) {
                    sender.sendMessage(pre + "§cEin Spieler kann nicht mit sich selbst verlinkt sein.");
                    return true;
                }
                sender.sendMessage(pre + "§e" + args[1] + " §7& §e" + args[2] + " §7sind jetzt Linked-Heart-Partner!");
                plugin.getActionBarManager().aktualisiereAlle();
            }

            case "duellimit" -> {
                boolean jetzt = plugin.getConfig().getBoolean("duel-nutzungs-limits-aktiv", true);
                boolean neu = args.length >= 2 ? args[1].equalsIgnoreCase("an") || args[1].equalsIgnoreCase("true") : !jetzt;
                plugin.getConfig().set("duel-nutzungs-limits-aktiv", neu);
                plugin.saveConfigMitTimestamp();
                sender.sendMessage(pre + "§71v1-Duel-Nutzungs-Limit: " + (neu ? "§aAN" : "§cAUS"));
            }

            case "teamduellimit" -> {
                boolean jetzt = plugin.getConfig().getBoolean("team-duel-nutzungs-limits-aktiv", true);
                boolean neu = args.length >= 2 ? args[1].equalsIgnoreCase("an") || args[1].equalsIgnoreCase("true") : !jetzt;
                plugin.getConfig().set("team-duel-nutzungs-limits-aktiv", neu);
                plugin.saveConfigMitTimestamp();
                sender.sendMessage(pre + "§7Team-Duel-Nutzungs-Limit: " + (neu ? "§aAN" : "§cAUS"));
            }

            case "itemlimit", "invlimit" -> {
                boolean jetzt = plugin.getConfig().getBoolean("item-limits-aktiv", true);
                boolean neu = args.length >= 2 ? args[1].equalsIgnoreCase("an") || args[1].equalsIgnoreCase("true") : !jetzt;
                plugin.getConfig().set("item-limits-aktiv", neu);
                plugin.saveConfigMitTimestamp();
                sender.sendMessage(pre + "§7Inventar-Limit: " + (neu ? "§aAN" : "§cAUS"));
            }

            case "commandlock", "cmdlock" -> {
                boolean jetzt = plugin.getConfig().getBoolean("combat.command-lock-aktiv", true);
                boolean neu = args.length >= 2 ? args[1].equalsIgnoreCase("an") || args[1].equalsIgnoreCase("true") : !jetzt;
                plugin.getConfig().set("combat.command-lock-aktiv", neu);
                plugin.saveConfigMitTimestamp();
                sender.sendMessage(pre + "§7Command-Lock im Kampf: " + (neu ? "§aAN" : "§cAUS"));
            }

            case "info" -> {
                AusgeschiedenManager.Methode m = plugin.getAusgeschiedenManager().getMethode();
                sender.sendMessage("§8§m-----------------------------");
                sender.sendMessage("§cMinecraft Helden v" + plugin.getDescription().getVersion() + " §7– Status");
                sender.sendMessage("§7Spiel aktiv: " + (plugin.getConfig().getBoolean("spiel-aktiv") ? "§aJa" : "§cNein"));
                sender.sendMessage("§7Start-Herzen: §e" + plugin.getConfig().getInt("start-herzen", 3));
                sender.sendMessage("§7Gespeicherte Spieler: §e" + plugin.getSpielerManager().alle().size());
                long aus = plugin.getSpielerManager().alle().stream().filter(SpielerDaten::isAusgeschieden).count();
                long linked = plugin.getSpielerManager().alle().stream().filter(SpielerDaten::isAufLinkedHeart).count();
                sender.sendMessage("§7Linked Heart: §c" + linked + "  §7Ausgeschieden: §8" + aus);
                sender.sendMessage("§7Ausgeschieden-Methode: §e" + m.name());
                sender.sendMessage("§7Nametags: " + (plugin.getNametagManager().isAktiv() ? "§aAN" : "§cAUS"));
                sender.sendMessage("§7Command-Lock: " + (plugin.getConfig().getBoolean("combat.command-lock-aktiv", true) ? "§aAN" : "§cAUS"));
                sender.sendMessage("§7Inventar-Limit: " + (plugin.getConfig().getBoolean("item-limits-aktiv", true) ? "§aAN" : "§cAUS"));
                sender.sendMessage("§7Duel-Nutzungs-Limit: " + (plugin.getConfig().getBoolean("duel-nutzungs-limits-aktiv", true) ? "§aAN" : "§cAUS"));
                sender.sendMessage("§7Team-Duel-Nutzungs-Limit: " + (plugin.getConfig().getBoolean("team-duel-nutzungs-limits-aktiv", true) ? "§aAN" : "§cAUS"));
                sender.sendMessage("§7Duels aktiv: " + (plugin.getConfig().getBoolean("duels.aktiv", true) ? "§aAN" : "§cAUS"));
                sender.sendMessage("§8§m-----------------------------");
            }

            default -> hilfe(sender, pre);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        return new HeldenTabCompleter(plugin).tabMH(sender, args);
    }

    private void hilfe(CommandSender sender, String pre) {
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage(pre + "§eAdmin-Befehle:");
        sender.sendMessage("§e/mh reload §8– §7config.yml neu einlesen");
        sender.sendMessage("§e/mh start §8– §7Spiel starten");
        sender.sendMessage("§e/mh stop §8– §7Spiel stoppen");
        sender.sendMessage("§e/mh reset §8– §7Alle zurücksetzen");
        sender.sendMessage("§e/mh reset <Spieler> §8– §7Einzelspieler zurücksetzen");
        sender.sendMessage("§e/mh setleben <Spieler> <Zahl> §8– §7Herzen setzen (auch offline)");
        sender.sendMessage("§e/mh create <Sp1> <Sp2> §8– §7Linked-Heart-Partner setzen");
        sender.sendMessage("§e/mh add <Sp1> <Sp2> §8– §7Partner eines Spielers ändern");
        sender.sendMessage("§e/mh unban <Spieler> §8– §7Ausgeschiedenen Spieler zurückholen");
        sender.sendMessage("§e/mh ausgeschieden §8– §7Alle ausgeschiedenen Spieler anzeigen");
        sender.sendMessage("§e/mh ausgeschieden <Spieler> §8– §7Status eines Spielers");
        sender.sendMessage("§e/mh commandlock [an|aus] §8– §7Command-Lock umschalten");
        sender.sendMessage("§e/mh itemlimit [an|aus] §8– §7Inventar-Limit umschalten");
        sender.sendMessage("§e/mh duellimit [an|aus] §8– §71v1-Duel-Nutzungs-Limit umschalten");
        sender.sendMessage("§e/mh teamduellimit [an|aus] §8– §7Team-Duel-Nutzungs-Limit umschalten");
        sender.sendMessage("§e/mh info §8– §7Status anzeigen");
        sender.sendMessage("§8§m-----------------------------");
    }
}