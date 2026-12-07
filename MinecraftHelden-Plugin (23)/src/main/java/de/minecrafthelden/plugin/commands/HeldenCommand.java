package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.Comparator;
import java.util.List;

public class HeldenCommand implements CommandExecutor {

    private final MinecraftHeldenPlugin plugin;

    public HeldenCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        boolean istAdmin = sender.hasPermission("minecrafthelden.admin");

        List<SpielerDaten> alle = plugin.getSpielerManager().alle()
            .stream()
            .sorted(Comparator.comparingInt(SpielerDaten::getHerzen).reversed())
            .toList();

        sender.sendMessage("§8§m-----------------------------");
        sender.sendMessage("§c§lMINECRAFT HELDEN §8– §7Übersicht");
        sender.sendMessage("§8§m-----------------------------");

        if (alle.isEmpty()) {
            sender.sendMessage("§7Keine Spieler registriert.");
        } else {
            for (SpielerDaten sd : alle) {
                boolean enthuellt = plugin.getSpielerManager().istTeamEnthuellt(sd);
                String partnerInfo = "";

                if (sd.hatPartner() && (enthuellt || istAdmin)) {
                    String hinweis = (!enthuellt && istAdmin) ? " §7§o[versteckt]" : "";
                    partnerInfo = " §8| §c💔 §7" + sd.getLinkedHeartPartner() + hinweis;
                }

                String zeile;
                if (sd.isAusgeschieden()) {
                    zeile = "§8[✗] §c" + sd.getName() + partnerInfo;
                } else if (sd.isAufLinkedHeart()) {
                    zeile = "§e[💔] §e" + sd.getName() + " §c§lLinked-Heart" + partnerInfo;
                } else {
                    zeile = "§a[✓] §e" + sd.getName() + "  " + sd.getHerzAnzeige() + partnerInfo;
                }
                sender.sendMessage("  " + zeile);
            }
        }

        sender.sendMessage("§8§m-----------------------------");
        long aktiv   = alle.stream().filter(s -> !s.isAusgeschieden()).count();
        long linked  = alle.stream().filter(SpielerDaten::isAufLinkedHeart).count();
        long aus     = alle.stream().filter(SpielerDaten::isAusgeschieden).count();
        sender.sendMessage("§7Aktiv: §a" + aktiv + "  §7Linked-Heart: §c" + linked + "  §7Ausgeschieden: §8" + aus);
        sender.sendMessage("§8§m-----------------------------");
        return true;
    }
}
