package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.command.TabCompleter;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public class CountdownCommand implements CommandExecutor, TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public CountdownCommand(MinecraftHeldenPlugin plugin) {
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

            case "start" -> {
                // Optionale Länge: /countdown start 60
                if (args.length >= 2) {
                    try {
                        int sekunden = Integer.parseInt(args[1]);
                        if (sekunden < 5 || sekunden > 3600) {
                            sender.sendMessage(pre + "§cZwischen 5 und 3600 Sekunden.");
                            return true;
                        }
                        // Nur temporär setzen ohne saveConfig – nicht dauerhaft in Config schreiben
                        plugin.getConfig().set("countdown.dauer", sekunden);
                        if (plugin.getCountdownManager().starten()) {
                            // Wert nach Start wieder auf den gespeicherten Wert zurücksetzen
                            plugin.ladeConfigNeu();
                            sender.sendMessage(pre + "§aCountdown gestartet! (§e" + sekunden + "s§a)");
                        } else {
                            plugin.ladeConfigNeu();
                            sender.sendMessage(pre + "§cCountdown läuft bereits!");
                        }
                        return true;
                    } catch (NumberFormatException e) {
                        sender.sendMessage(pre + "§cUngültige Zahl.");
                        return true;
                    }
                }

                if (plugin.getCountdownManager().starten()) {
                    sender.sendMessage(pre + "§aCountdown gestartet!");
                } else {
                    sender.sendMessage(pre + "§cCountdown läuft bereits!");
                }
            }

            case "stop" -> {
                if (plugin.getCountdownManager().stoppen()) {
                    sender.sendMessage(pre + "§7Countdown gestoppt.");
                } else {
                    sender.sendMessage(pre + "§cKein Countdown aktiv.");
                }
            }

            case "status" -> {
                if (plugin.getCountdownManager().isLaeuft()) {
                    sender.sendMessage(pre + "§7Countdown läuft: §e"
                        + plugin.getCountdownManager().getZeitString() + " §7verbleibend.");
                } else {
                    sender.sendMessage(pre + "§7Kein Countdown aktiv.");
                }
            }

            default -> hilfe(sender, pre);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(org.bukkit.command.CommandSender sender, org.bukkit.command.Command cmd, String label, String[] args) {
        return new HeldenTabCompleter(plugin).tabCountdown(sender, args);
    }

    private void hilfe(CommandSender sender, String pre) {
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage(pre + "§eCountdown-Befehle:");
        sender.sendMessage("§e/countdown start §8– §7Countdown starten (Standard: "
            + plugin.getConfig().getInt("countdown.dauer", 120) + "s)");
        sender.sendMessage("§e/countdown start <Sekunden> §8– §7Mit eigener Länge starten");
        sender.sendMessage("§e/countdown stop §8– §7Countdown abbrechen");
        sender.sendMessage("§e/countdown status §8– §7Verbleibende Zeit anzeigen");
        sender.sendMessage("§8§m-----------------------------");
    }
}
