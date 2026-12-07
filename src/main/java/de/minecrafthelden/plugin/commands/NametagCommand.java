package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.command.TabCompleter;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import java.util.List;

public class NametagCommand implements CommandExecutor, TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public NametagCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");

        if (!sender.hasPermission("minecrafthelden.admin")) {
            sender.sendMessage(pre + "§cKeine Berechtigung.");
            return true;
        }

        if (args.length == 0) {
            boolean aktiv = plugin.getNametagManager().isAktiv();
            sender.sendMessage(pre + "§7Nametags: " + (aktiv ? "§aAN" : "§cAUS"));
            sender.sendMessage(pre + "§7Nutzung: §e/nametag <on|off|ausnahme <add|remove> <Spieler>>");
            return true;
        }

        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "on", "an" -> {
                plugin.getNametagManager().setAktiv(true);
                sender.sendMessage(pre + "§7Nametags: §aAN");
            }
            case "off", "aus" -> {
                plugin.getNametagManager().setAktiv(false);
                sender.sendMessage(pre + "§7Nametags: §cAUS");
            }
            case "ausnahme", "exception" -> {
                if (args.length < 3) {
                    sender.sendMessage(pre + "§cNutzung: §e/nametag ausnahme <add|remove> <Spieler>");
                    return true;
                }
                List<String> ausnahmen = plugin.getConfig().getStringList("nametags.ausnahmen");
                String spieler = args[2];

                if (args[1].equalsIgnoreCase("add")) {
                    if (!ausnahmen.contains(spieler)) ausnahmen.add(spieler);
                    plugin.getConfig().set("nametags.ausnahmen", ausnahmen);
                    plugin.saveConfigMitTimestamp();
                    plugin.getNametagManager().aktualisiereAlle();
                    sender.sendMessage(pre + "§e" + spieler + " §7zur Nametag-Ausnahme hinzugefügt.");
                } else if (args[1].equalsIgnoreCase("remove")) {
                    ausnahmen.removeIf(n -> n.equalsIgnoreCase(spieler));
                    plugin.getConfig().set("nametags.ausnahmen", ausnahmen);
                    plugin.saveConfigMitTimestamp();
                    plugin.getNametagManager().aktualisiereAlle();
                    sender.sendMessage(pre + "§e" + spieler + " §7aus Nametag-Ausnahme entfernt.");
                }
            }
            default -> sender.sendMessage(pre + "§cNutzung: §e/nametag <on|off|ausnahme add/remove <Spieler>>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(org.bukkit.command.CommandSender sender, org.bukkit.command.Command cmd, String label, String[] args) {
        return new HeldenTabCompleter(plugin).tabNametag(sender, args);
    }
}