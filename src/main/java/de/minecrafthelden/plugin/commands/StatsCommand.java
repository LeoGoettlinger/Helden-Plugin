package de.minecrafthelden.plugin.commands;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.model.SpielerDaten;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class StatsCommand implements CommandExecutor, TabCompleter {

    private final MinecraftHeldenPlugin plugin;

    public StatsCommand(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String pre = plugin.getConfig().getString("prefix", "§8[§cHelden§8] §r");

        // /stats ohne Argumente → Übersicht ALLER Spieler
        if (args.length == 0) {
            zeigeAlleUebersicht(sender);
            return true;
        }

        // /stats <Spieler> [kills|tode|duels]
        String zielName = args[0];
        SpielerDaten sd = plugin.getSpielerManager().get(zielName);
        if (sd == null) {
            sender.sendMessage(pre + "§cSpieler §e" + zielName + " §cnicht gefunden.");
            return true;
        }

        boolean eigene = sender instanceof Player p && p.getName().equalsIgnoreCase(zielName);
        String sub = args.length >= 2 ? args[1].toLowerCase(java.util.Locale.ROOT) : "uebersicht";

        switch (sub) {
            case "kills"     -> zeigeKills(sender, sd, eigene);
            case "tode"      -> zeigeTode(sender, sd, eigene);
            case "duels"     -> zeigeDuels(sender, sd, eigene);
            default          -> zeigeSpielerUebersicht(sender, sd, eigene);
        }
        return true;
    }

    // ── Übersicht aller Spieler (kein Argument) ───────────────────────────────

    private void zeigeAlleUebersicht(CommandSender sender) {
        List<SpielerDaten> alle = plugin.getSpielerManager().alle()
            .stream()
            .sorted(Comparator.comparingInt(SpielerDaten::getKills).reversed())
            .toList();

        sender.sendMessage("§8§m================================");
        sender.sendMessage("§c§lMINECRAFT HELDEN §8– §eStats-Übersicht");
        sender.sendMessage("§8§m================================");
        sender.sendMessage("  §7Name                §aKills  §cTode   §7K/D    §aDuels");
        sender.sendMessage("§8§m================================");

        if (alle.isEmpty()) {
            sender.sendMessage("§7Noch keine Spielerdaten.");
        } else {
            for (SpielerDaten sd : alle) {
                int gesDuels = sd.getDuelSiege() + sd.getDuelNiederlagen();
                String duelInfo = sd.getDuelSiege() + "§aW§8/§c" + sd.getDuelNiederlagen() + "§8L";
                sender.sendMessage(String.format("  §e%-18s §a%-6d §c%-6d §f%-6s §7%s",
                    sd.getName(),
                    sd.getKills(),
                    sd.getTode(),
                    kd(sd),
                    duelInfo));
            }
        }

        sender.sendMessage("§8§m================================");
        sender.sendMessage("§7Details: §e/stats <Spieler> §8| §e/stats <Spieler> kills§8/§etode§8/§eduels");
        sender.sendMessage("§8§m================================");
    }

    // ── Übersicht eines Spielers (/stats <Spieler>) ───────────────────────────

    private void zeigeSpielerUebersicht(CommandSender sender, SpielerDaten sd, boolean eigene) {
        String titel = eigene ? "§c§lDeine Stats" : "§c§lStats von §e" + sd.getName();
        int gesDuels = sd.getDuelSiege() + sd.getDuelNiederlagen();
        String winrate = gesDuels > 0
            ? String.format("%.0f%%", (sd.getDuelSiege() * 100.0 / gesDuels))
            : "§8–";

        sender.sendMessage("§8§m================================");
        sender.sendMessage(titel);
        sender.sendMessage("§8§m================================");
        sender.sendMessage("§7Kills:           §a" + sd.getKills());
        sender.sendMessage("§7Tode:            §c" + sd.getTode());
        sender.sendMessage("§7K/D:             §f" + kd(sd));
        sender.sendMessage("");
        sender.sendMessage("§7Duel-Siege:      §a" + sd.getDuelSiege());
        sender.sendMessage("§7Duel-Niederlagen:§c" + sd.getDuelNiederlagen());
        sender.sendMessage("§7Duel Win-Rate:   §f" + winrate);
        sender.sendMessage("§8§m================================");
        sender.sendMessage("§7Details: §e/stats " + sd.getName() + " kills  §8| §e/stats " + sd.getName() + " tode  §8| §e/stats " + sd.getName() + " duels");
        sender.sendMessage("§8§m================================");
    }

    // ── Kill-Log ─────────────────────────────────────────────────────────────

    private void zeigeKills(CommandSender sender, SpielerDaten sd, boolean eigene) {
        String titel = eigene ? "§a§lDeine Kills" : "§a§lKills von §e" + sd.getName();
        sender.sendMessage("§8§m================================");
        sender.sendMessage(titel + " §8(" + sd.getKills() + " gesamt§8)");
        sender.sendMessage("§8§m================================");
        List<String> log = sd.getKillLog();
        if (log.isEmpty()) {
            sender.sendMessage("§7Noch keine Kills.");
        } else {
            int start = Math.max(0, log.size() - 20);
            for (int i = log.size() - 1; i >= start; i--) {
                String[] parts = log.get(i).split(" \\| ", 2);
                if (parts.length == 2)
                    sender.sendMessage("  §8[§7" + parts[0] + "§8] §a⚔ §e" + parts[1]);
                else
                    sender.sendMessage("  §7" + log.get(i));
            }
            if (log.size() > 20) sender.sendMessage("§8... und " + (log.size() - 20) + " weitere.");
        }
        sender.sendMessage("§8§m================================");
    }

    // ── Todes-Log ────────────────────────────────────────────────────────────

    private void zeigeTode(CommandSender sender, SpielerDaten sd, boolean eigene) {
        String titel = eigene ? "§c§lDeine Tode" : "§c§lTode von §e" + sd.getName();
        sender.sendMessage("§8§m================================");
        sender.sendMessage(titel + " §8(" + sd.getTode() + " gesamt§8)");
        sender.sendMessage("§8§m================================");
        List<String> log = sd.getTodesLog();
        if (log.isEmpty()) {
            sender.sendMessage("§7Noch keine Tode.");
        } else {
            int start = Math.max(0, log.size() - 20);
            for (int i = log.size() - 1; i >= start; i--) {
                String[] parts = log.get(i).split(" \\| ", 2);
                if (parts.length == 2)
                    sender.sendMessage("  §8[§7" + parts[0] + "§8] §c☠ §7" + parts[1]);
                else
                    sender.sendMessage("  §7" + log.get(i));
            }
            if (log.size() > 20) sender.sendMessage("§8... und " + (log.size() - 20) + " weitere.");
        }
        sender.sendMessage("§8§m================================");
    }

    // ── Duel-Log ─────────────────────────────────────────────────────────────

    private void zeigeDuels(CommandSender sender, SpielerDaten sd, boolean eigene) {
        String titel = eigene ? "§e§lDeine Duels" : "§e§lDuels von §e" + sd.getName();
        sender.sendMessage("§8§m================================");
        sender.sendMessage(titel + " §8(§a" + sd.getDuelSiege() + "W §c" + sd.getDuelNiederlagen() + "L§8)");
        sender.sendMessage("§8§m================================");
        List<String> log = sd.getDuelLog();
        if (log.isEmpty()) {
            sender.sendMessage("§7Noch keine Duels.");
        } else {
            int start = Math.max(0, log.size() - 20);
            for (int i = log.size() - 1; i >= start; i--) {
                String[] parts = log.get(i).split(" \\| ", 2);
                if (parts.length == 2) {
                    boolean sieg = parts[1].startsWith("SIEG");
                    String symbol = sieg ? "§a§lSIEG     " : "§c§lNIEDERLAGE";
                    String rest = parts[1].replaceFirst("SIEG gegen |NIEDERLAGE gegen ", "");
                    sender.sendMessage("  §8[§7" + parts[0] + "§8] " + symbol + " §7vs §e" + rest);
                } else {
                    sender.sendMessage("  §7" + log.get(i));
                }
            }
            if (log.size() > 20) sender.sendMessage("§8... und " + (log.size() - 20) + " weitere.");
        }
        sender.sendMessage("§8§m================================");
    }

    // ── Hilfsmethoden ────────────────────────────────────────────────────────

    private String kd(SpielerDaten sd) {
        if (sd.getTode() == 0) return sd.getKills() == 0 ? "–" : "∞";
        return String.format("%.2f", (double) sd.getKills() / sd.getTode());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            plugin.getSpielerManager().alle().forEach(sd -> {
                if (sd.getName().toLowerCase(java.util.Locale.ROOT).startsWith(args[0].toLowerCase(java.util.Locale.ROOT)))
                    result.add(sd.getName());
            });
        } else if (args.length == 2) {
            for (String s : List.of("kills", "tode", "duels")) {
                if (s.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) result.add(s);
            }
        }
        return result;
    }
}
