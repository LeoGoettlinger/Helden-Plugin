package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.List;

public class RegelnCommand implements CommandExecutor {

    private final MinecraftHeldenPlugin plugin;

    public RegelnCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> zeilen = plugin.getConfig().getStringList("regeln");
        for (String zeile : zeilen)
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&', zeile));
        return true;
    }
}