package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.List;

public class NametagManager {

    private final MinecraftHeldenPlugin plugin;
    private static final String TEAM_HIDDEN = "mh_hidden";
    private static final String TEAM_VISIBLE = "mh_visible";

    public NametagManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    public void aktualisiereAlle() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            aktualisiere(p);
        }
    }

    public void aktualisiere(Player player) {
        boolean globalAktiv = plugin.getConfig().getBoolean("nametags.aktiv", true);

        // Ausnahmen aus Config
        List<String> ausnahmen = plugin.getConfig().getStringList("nametags.ausnahmen");
        boolean istAusnahme = ausnahmen.stream()
            .anyMatch(n -> n.equalsIgnoreCase(player.getName()));

        // Admins/Bypass sehen immer ihren eigenen Tag
        boolean sichtbar = globalAktiv || istAusnahme
            || player.hasPermission("minecrafthelden.nametag.always");

        // Scoreboard-Team für jeden Spieler setzen
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();

        // Sichtbares Team
        Team visible = sb.getTeam(TEAM_VISIBLE);
        if (visible == null) {
            visible = sb.registerNewTeam(TEAM_VISIBLE);
            visible.setOption(Team.Option.NAME_TAG_VISIBILITY,
                Team.OptionStatus.ALWAYS);
        }

        // Verstecktes Team
        Team hidden = sb.getTeam(TEAM_HIDDEN);
        if (hidden == null) {
            hidden = sb.registerNewTeam(TEAM_HIDDEN);
            hidden.setOption(Team.Option.NAME_TAG_VISIBILITY,
                Team.OptionStatus.NEVER);
        }

        // Spieler ins richtige Team
        if (sichtbar) {
            hidden.removeEntry(player.getName());
            visible.addEntry(player.getName());
        } else {
            visible.removeEntry(player.getName());
            hidden.addEntry(player.getName());
        }
    }

    public void entferne(Player player) {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team visible = sb.getTeam(TEAM_VISIBLE);
        Team hidden  = sb.getTeam(TEAM_HIDDEN);
        if (visible != null) visible.removeEntry(player.getName());
        if (hidden  != null) hidden.removeEntry(player.getName());
    }

    public void stop() {
        if (Bukkit.getScoreboardManager() == null) return;
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (String teamName : List.of(TEAM_HIDDEN, TEAM_VISIBLE)) {
            Team team = scoreboard.getTeam(teamName);
            if (team == null) continue;
            for (String entry : List.copyOf(team.getEntries())) team.removeEntry(entry);
            team.unregister();
        }
    }

    public boolean isAktiv() {
        return plugin.getConfig().getBoolean("nametags.aktiv", true);
    }

    public void setAktiv(boolean aktiv) {
        plugin.getConfig().set("nametags.aktiv", aktiv);
        plugin.saveConfigMitTimestamp();
        aktualisiereAlle();
    }
}
