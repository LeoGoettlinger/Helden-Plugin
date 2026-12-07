package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.command.TabCompleter;
import java.util.List;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;

public class LinkedHeartCommand implements CommandExecutor, TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public LinkedHeartCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");

        if (!sender.hasPermission("minecrafthelden.admin")) {
            sender.sendMessage(pre + "§cKeine Berechtigung.");
            return true;
        }

        if (args.length == 0) { hilfe(sender); return true; }

        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {

            case "aktiv" -> {
                if (args.length < 2) {
                    boolean j = plugin.getConfig().getBoolean("linked-heart.aktiv", true);
                    sender.sendMessage(pre + "§7Linked Heart: " + (j ? "§aAN" : "§cAUS"));
                    return true;
                }
                boolean w = args[1].equalsIgnoreCase("an") || args[1].equalsIgnoreCase("true");
                plugin.getConfig().set("linked-heart.aktiv", w);
                plugin.saveConfigMitTimestamp();
                Bukkit.broadcastMessage(pre + "§7Linked Heart: " + (w ? "§aAN" : "§cAUS"));
                plugin.getActionBarManager().aktualisiereAlle();
            }

            case "modus" -> {
                if (args.length < 2) {
                    sender.sendMessage(pre + "§7Modus: §e" + plugin.getConfig().getString("linked-heart.modus", "MANUELL"));
                    return true;
                }
                String modus = args[1].toUpperCase(java.util.Locale.ROOT);
                if (!modus.equals("RANDOM") && !modus.equals("MANUELL")) {
                    sender.sendMessage(pre + "§cNur §eRANDOM §coder §eMANUELL§c."); return true;
                }
                plugin.getConfig().set("linked-heart.modus", modus);
                plugin.saveConfigMitTimestamp();
                sender.sendMessage(pre + "§7Modus: §e" + modus);
                if (modus.equals("RANDOM")) {
                    List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
                    plugin.getSpielerManager().randomPairing(online);
                    sender.sendMessage(pre + "§a" + (online.size() / 2) + " Paare erstellt!");
                }
            }

            case "random" -> {
                List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
                if (online.size() < 2) { sender.sendMessage(pre + "§cMindestens 2 Spieler nötig."); return true; }
                plugin.getSpielerManager().randomPairing(online);
                sender.sendMessage(pre + "§a" + (online.size() / 2) + " Paare erstellt!");
            }

            // /lh set <Sp1> <Sp2>  – Partner setzen (auch offline)
            case "set", "create" -> {
                if (args.length < 3) { sender.sendMessage(pre + "§cNutzung: §e/lh set <Sp1> <Sp2>"); return true; }
                if (!plugin.getSpielerManager().setzePartner(args[1], args[2])) {
                    sender.sendMessage(pre + "§cEin Spieler kann nicht mit sich selbst verlinkt sein.");
                    return true;
                }
                sender.sendMessage(pre + "§e" + args[1] + " §7& §e" + args[2] + " §7verlinkt! §c💔");
                plugin.getActionBarManager().aktualisiereAlle();
            }

            // /lh remove <Spieler>  – Partner entfernen
            case "remove" -> {
                if (args.length < 2) { sender.sendMessage(pre + "§cNutzung: §e/lh remove <Spieler>"); return true; }
                plugin.getSpielerManager().entfernePartner(args[1]);
                sender.sendMessage(pre + "§7Partner von §e" + args[1] + " §7entfernt.");
                plugin.getActionBarManager().aktualisiereAlle();
            }

            // /lh list  – alle Partner-Paare aus spieler.yml
            case "list", "liste" -> {
                sender.sendMessage("§8§m-----------------------------");
                sender.sendMessage("§c§lLinked Heart Paare §8("
                    + (plugin.getConfig().getBoolean("linked-heart.aktiv", true) ? "§aAN" : "§cAUS")
                    + "§8) §7Modus: §e"
                    + plugin.getConfig().getString("linked-heart.modus", "MANUELL"));
                sender.sendMessage("§8§m-----------------------------");

                Set<String> gezeigt = new HashSet<>();
                for (SpielerDaten sd : plugin.getSpielerManager().alle()) {
                    if (!sd.hatPartner()) continue;
                    String key = sd.getName().compareToIgnoreCase(sd.getLinkedHeartPartner()) < 0
                        ? sd.getName() + "|" + sd.getLinkedHeartPartner()
                        : sd.getLinkedHeartPartner() + "|" + sd.getName();
                    if (gezeigt.contains(key)) continue;
                    gezeigt.add(key);

                    boolean enthuellt = plugin.getSpielerManager().istTeamEnthuellt(sd);
                    String enthuelltInfo = enthuellt ? "" : " §7§o[noch versteckt]";
                    sender.sendMessage("  §c💔 §e" + sd.getName() + " §7& §e" + sd.getLinkedHeartPartner() + enthuelltInfo);
                }
                if (gezeigt.isEmpty()) sender.sendMessage("§7Keine Paare vorhanden.");
                sender.sendMessage("§8§m-----------------------------");
            }

            default -> hilfe(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(org.bukkit.command.CommandSender sender, org.bukkit.command.Command cmd, String label, String[] args) {
        return new HeldenTabCompleter(plugin).tabLinkedHeart(sender, args);
    }

    private void hilfe(CommandSender sender) {
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage("§c§l💔 Linked Heart Befehle");
        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage("§e/lh aktiv <an|aus> §8– §7System ein-/ausschalten");
        sender.sendMessage("§e/lh modus <RANDOM|MANUELL> §8– §7Modus wechseln");
        sender.sendMessage("§e/lh random §8– §7Alle online Spieler zufällig paaren");
        sender.sendMessage("§e/lh set <Sp1> <Sp2> §8– §7Partner setzen (auch offline)");
        sender.sendMessage("§e/lh remove <Spieler> §8– §7Partner entfernen");
        sender.sendMessage("§e/lh list §8– §7Alle Paare anzeigen");
        sender.sendMessage("§8§m-----------------------------");
    }
}
