package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class LebenCommand implements CommandExecutor {

    private final MinecraftHeldenPlugin plugin;

    public LebenCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");
        if (!(sender instanceof Player player)) { sender.sendMessage("Nur für Spieler."); return true; }

        SpielerDaten sd = plugin.getSpielerManager().get(player);
        if (sd == null) { player.sendMessage(pre + "§cKeine Daten gefunden."); return true; }

        boolean enthuellt = plugin.getSpielerManager().istTeamEnthuellt(sd);

        player.sendMessage("§8§m-----------------------------");
        if (sd.isAusgeschieden()) {
            player.sendMessage(pre + "§cDu bist ausgeschieden.");
        } else if (sd.isAufLinkedHeart()) {
            String partner = sd.getLinkedHeartPartner().isEmpty() ? "§7(kein Partner)" : "§e" + sd.getLinkedHeartPartner();
            player.sendMessage(pre + "§c§lLinked-Heart: §r" + partner);
        } else {
            player.sendMessage(pre + "§7Deine Herzen: " + sd.getHerzAnzeige());
            if (enthuellt && sd.hatPartner()) {
                player.sendMessage(pre + "§c§lLinked-Heart: §e" + sd.getLinkedHeartPartner());
            }
        }
        player.sendMessage("§8§m-----------------------------");
        return true;
    }
}
