package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class HeldenTabCompleter implements TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public HeldenTabCompleter(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        return List.of();
    }

    private List<String> filter(List<String> liste, String prefix) {
        return liste.stream()
            .filter(s -> s.toLowerCase(java.util.Locale.ROOT).startsWith(prefix.toLowerCase(java.util.Locale.ROOT)))
            .collect(Collectors.toList());
    }

    private List<String> spielerNamen(String prefix) {
        List<String> namen = new ArrayList<>();
        Bukkit.getOnlinePlayers().forEach(p -> namen.add(p.getName()));
        plugin.getSpielerManager().alle().forEach(sd -> {
            if (!namen.contains(sd.getName())) namen.add(sd.getName());
        });
        return filter(namen, prefix);
    }

    /** Nur ausgeschiedene Spieler (für /mh unban & /mh ausgeschieden) */
    private List<String> ausgeschiedeneNamen(String prefix) {
        List<String> namen = new ArrayList<>();
        plugin.getSpielerManager().alle().stream()
            .filter(SpielerDaten::isAusgeschieden)
            .map(SpielerDaten::getName)
            .forEach(namen::add);
        return filter(namen, prefix);
    }

    // ── /mh ──────────────────────────────────────────────────────────────────

    public List<String> tabMH(CommandSender sender, String[] args) {
        if (args.length == 1) return filter(List.of(
            "reload", "start", "stop", "reset", "setleben", "create", "add",
            "unban", "ausgeschieden",
            "commandlock", "itemlimit", "duellimit", "teamduellimit", "info"
        ), args[0]);

        if (args.length == 2) {
            return switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "reset"         -> spielerNamen(args[1]);
                case "setleben"      -> spielerNamen(args[1]);
                case "create"        -> spielerNamen(args[1]);
                case "add"           -> spielerNamen(args[1]);
                case "unban"         -> ausgeschiedeneNamen(args[1]);
                case "ausgeschieden" -> spielerNamen(args[1]);
                case "commandlock"   -> filter(List.of("an", "aus"), args[1]);
                case "itemlimit"     -> filter(List.of("an", "aus"), args[1]);
                case "duellimit"     -> filter(List.of("an", "aus"), args[1]);
                case "teamduellimit" -> filter(List.of("an", "aus"), args[1]);
                default              -> List.of();
            };
        }

        if (args.length == 3) {
            return switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "setleben" -> filter(List.of("1", "2", "3"), args[2]);
                case "create"   -> spielerNamen(args[2]);
                case "add"      -> spielerNamen(args[2]);
                default         -> List.of();
            };
        }

        return List.of();
    }

    // ── /linkedheart ─────────────────────────────────────────────────────────

    public List<String> tabLinkedHeart(CommandSender sender, String[] args) {
        if (args.length == 1) return filter(List.of(
            "aktiv", "modus", "random", "set", "remove", "list"), args[0]);
        if (args.length == 2) {
            return switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
                case "aktiv"  -> filter(List.of("an", "aus"), args[1]);
                case "modus"  -> filter(List.of("RANDOM", "MANUELL"), args[1]);
                case "set"    -> spielerNamen(args[1]);
                case "remove" -> spielerNamen(args[1]);
                default       -> List.of();
            };
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("set"))
            return spielerNamen(args[2]);
        return List.of();
    }

    // ── /countdown ───────────────────────────────────────────────────────────

    public List<String> tabCountdown(CommandSender sender, String[] args) {
        if (args.length == 1) return filter(List.of("start", "stop", "status"), args[0]);
        if (args.length == 2 && args[0].equalsIgnoreCase("start"))
            return filter(List.of("30", "60", "120", "300"), args[1]);
        return List.of();
    }

    // ── /nametag ─────────────────────────────────────────────────────────────

    public List<String> tabNametag(CommandSender sender, String[] args) {
        if (args.length == 1) return filter(List.of("on", "off", "ausnahme"), args[0]);
        if (args.length == 2 && args[0].equalsIgnoreCase("ausnahme"))
            return filter(List.of("add", "remove"), args[1]);
        if (args.length == 3 && args[0].equalsIgnoreCase("ausnahme"))
            return spielerNamen(args[2]);
        return List.of();
    }
}