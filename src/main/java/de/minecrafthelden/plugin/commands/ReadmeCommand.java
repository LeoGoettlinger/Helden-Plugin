package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.List;

public class ReadmeCommand implements CommandExecutor {

    private final MinecraftHeldenPlugin plugin;

    public ReadmeCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> zeilen = plugin.getConfig().getStringList("readme");

        // Echte Werte aus Config aufbauen
        String nutzungsLimits = baueLimitsText();
        String duelSpawn = getDuelSpawnText();

        for (String zeile : zeilen) {
            String ausgabe = zeile
                .replace("{start-herzen}",        String.valueOf(plugin.getConfig().getInt("start-herzen", 3)))
                .replace("{sekunden-pro-treffer}", String.valueOf(plugin.getConfig().getInt("combat.sekunden-pro-treffer", 2)))
                .replace("{max-dauer}",            String.valueOf(plugin.getConfig().getInt("combat.max-dauer", 30)))
                .replace("{min-dauer}",            String.valueOf(plugin.getConfig().getInt("combat.min-dauer", 5)))
                .replace("{duel-anzahl}",          String.valueOf(plugin.getConfig().getInt("duels.standard-anzahl", 2)))
                .replace("{duel-countdown}",       String.valueOf(plugin.getConfig().getInt("duels.countdown-dauer", 60)))
                .replace("{duel-spawn}",           duelSpawn)
                .replace("{item-nutzungs-limits}", nutzungsLimits);
            sender.sendMessage(ausgabe);
        }
        return true;
    }

    private String baueLimitsText() {
        if (!plugin.getConfig().contains("item-nutzungs-limits")) return "§7Keine Limits gesetzt.";
        org.bukkit.configuration.ConfigurationSection sec = plugin.getConfig().getConfigurationSection("item-nutzungs-limits");
        if (sec == null) return "§7Keine Limits gesetzt.";
        StringBuilder sb = new StringBuilder();
        for (String key : sec.getKeys(false)) {
            int limit = plugin.getConfig().getInt("item-nutzungs-limits." + key, -1);
            if (limit < 0) continue;
            String name = switch (key) {
                case "ENDER_PEARL"            -> "Enderperlen";
                case "WIND_CHARGE"            -> "Wind Charges";
                case "GOLDEN_APPLE"           -> "Goldäpfel";
                case "ENCHANTED_GOLDEN_APPLE" -> "Verz. Goldäpfel";
                case "CHORUS_FRUIT"           -> "Chorusfrüchte";
                case "TOTEM_OF_UNDYING"       -> "Totems";
                case "FIRE_RESISTANCE"        -> "Feuerschutz-Tränke";
                case "SPEED"                  -> "Schnelligkeitstränke";
                case "STRENGTH"               -> "Stärketränke";
                case "INSTANT_HEALTH"         -> "Heilungstränke";
                case "SLOW_FALLING"           -> "Langsamfall-Tränke";
                case "INVISIBILITY"           -> "Unsichtbarkeitstränke";
                default                       -> key;
            };
            if (!sb.isEmpty()) sb.append("§7, ");
            sb.append("§e").append(name).append(" §8x").append(limit);
        }
        return sb.isEmpty() ? "§7Keine Limits." : sb.toString();
    }

    private String getDuelSpawnText() {
        double x = plugin.getConfig().getDouble("duels.spawn.x", 0);
        double y = plugin.getConfig().getDouble("duels.spawn.y", -1);
        double z = plugin.getConfig().getDouble("duels.spawn.z", 0);
        String welt = plugin.getConfig().getString("duels.spawn.welt", "world");
        return "§e" + (int)x + "§7/§e" + (y < 0 ? "auto" : (int)y) + "§7/§e" + (int)z + " §8(" + welt + ")";
    }
}
