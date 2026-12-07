package de.minecrafthelden.plugin.manager;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ItemLimitManager {

    private final MinecraftHeldenPlugin plugin;

    // UUID → (ItemKey → Anzahl genutzt in diesem Combat)
    private final Map<UUID, Map<String, Integer>> nutzungsZaehler = new HashMap<>();
    // UUID → (ItemKey → Anzahl genutzt in diesem Duel)
    private final Map<UUID, Map<String, Integer>> duelZaehler = new HashMap<>();
    // UUID → (ItemKey → Anzahl genutzt in diesem Team-Duel)
    private final Map<UUID, Map<String, Integer>> teamDuelZaehler = new HashMap<>();

    private static final Map<String, String> ITEM_NAMEN = new HashMap<>();
    static {
        ITEM_NAMEN.put("ENDER_PEARL",            "Enderperlen");
        ITEM_NAMEN.put("WIND_CHARGE",            "Wind Charges");
        ITEM_NAMEN.put("GOLDEN_APPLE",           "Goldäpfel");
        ITEM_NAMEN.put("ENCHANTED_GOLDEN_APPLE", "Verzauberte Goldäpfel");
        ITEM_NAMEN.put("CHORUS_FRUIT",           "Chorusfrüchte");
        ITEM_NAMEN.put("TOTEM_OF_UNDYING",       "Totems des Lebens");
        ITEM_NAMEN.put("FIRE_RESISTANCE",        "Feuerschutz-Tränke");
        ITEM_NAMEN.put("SPEED",                  "Schnelligkeitstränke");
        ITEM_NAMEN.put("STRENGTH",               "Stärketränke");
        ITEM_NAMEN.put("INSTANT_HEALTH",         "Heilungstränke");
        ITEM_NAMEN.put("SLOW_FALLING",           "Langsamer-Fall-Tränke");
        ITEM_NAMEN.put("INVISIBILITY",           "Unsichtbarkeitstränke");
    }

    public ItemLimitManager(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    // ── Nutzungs-Limit (neu) ─────────────────────────────────────────────────

    /**
     * Prüft ob ein Spieler dieses Item noch nutzen darf.
     * Wird aufgerufen BEVOR der Item-Effekt ausgelöst wird.
     * @return true = erlaubt, false = blockiert
     */
    public boolean darfNutzen(Player player, String itemKey) {
        // Nur im Combat limitieren
        if (!plugin.getCombatManager().isImCombat(player)) return true;

        int limit = plugin.getConfig().getInt("item-nutzungs-limits." + itemKey, -1);
        if (limit < 0) return true; // kein Limit gesetzt

        int genutzt = getNutzungen(player, itemKey);
        if (genutzt >= limit) {
            String name = ITEM_NAMEN.getOrDefault(itemKey, itemKey);
            String msg = plugin.getConfig()
                .getString("item-nutzungs-limit-nachricht",
                    "§cLimit erreicht! Du kannst §e{item} §cim Combat nicht mehr nutzen! §8(§e{genutzt}/{limit}§8)")
                .replace("{item}", name)
                .replace("{genutzt}", String.valueOf(genutzt))
                .replace("{limit}", String.valueOf(limit));
            player.sendMessage(msg);
            return false;
        }
        return true;
    }

    /**
     * Zählt eine Nutzung hoch. Wird aufgerufen NACHDEM das Item benutzt wurde.
     */
    public void registriereNutzung(Player player, String itemKey) {
        if (!plugin.getCombatManager().isImCombat(player)) return;
        nutzungsZaehler
            .computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
            .merge(itemKey, 1, Integer::sum);
    }

    public int getNutzungen(Player player, String itemKey) {
        Map<String, Integer> map = nutzungsZaehler.get(player.getUniqueId());
        if (map == null) return 0;
        return map.getOrDefault(itemKey, 0);
    }

    /** Zähler zurücksetzen wenn Combat endet. */
    public void resetteZaehler(Player player) {
        resetteZaehler(player.getUniqueId());
    }

    public void resetteZaehler(UUID uuid) {
        nutzungsZaehler.remove(uuid);
    }

    // ── Duel-Nutzungs-Limit ──────────────────────────────────────────────────────

    public boolean darfDuelNutzen(Player player, String itemKey) {
        if (!plugin.getConfig().getBoolean("duel-nutzungs-limits-aktiv", true)) return true;
        int limit = plugin.getConfig().getInt("duel-nutzungs-limits." + itemKey, -1);
        if (limit < 0) return true;
        int genutzt = getDuelNutzungen(player, itemKey);
        if (genutzt >= limit) {
            String name = ITEM_NAMEN.getOrDefault(itemKey, itemKey);
            String msg = plugin.getConfig()
                .getString("duel-nutzungs-limit-nachricht",
                    "§cDuel-Limit erreicht! Du kannst §e{item} §cim Duel nicht mehr nutzen! §8(§e{genutzt}/{limit}§8)")
                .replace("{item}", name)
                .replace("{genutzt}", String.valueOf(genutzt))
                .replace("{limit}", String.valueOf(limit));
            player.sendMessage(msg);
            return false;
        }
        return true;
    }

    public void registriereDuelNutzung(Player player, String itemKey) {
        if (!plugin.getDuelManager().isImDuel(player)) return;
        duelZaehler
            .computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
            .merge(itemKey, 1, Integer::sum);
    }

    public int getDuelNutzungen(Player player, String itemKey) {
        Map<String, Integer> map = duelZaehler.get(player.getUniqueId());
        if (map == null) return 0;
        return map.getOrDefault(itemKey, 0);
    }

    public void resetteDuelZaehler(Player player) {
        resetteDuelZaehler(player.getUniqueId());
    }

    public void resetteDuelZaehler(UUID uuid) {
        duelZaehler.remove(uuid);
    }

    // ── Team-Duel-Nutzungs-Limit ────────────────────────────────────────────────

    public boolean darfTeamDuelNutzen(Player player, String itemKey) {
        if (!plugin.getConfig().getBoolean("team-duel-nutzungs-limits-aktiv", true)) return true;
        int limit = plugin.getConfig().getInt("team-duel-nutzungs-limits." + itemKey, -1);
        if (limit < 0) return true;
        int genutzt = getTeamDuelNutzungen(player, itemKey);
        if (genutzt >= limit) {
            String name = ITEM_NAMEN.getOrDefault(itemKey, itemKey);
            String msg = plugin.getConfig()
                .getString("team-duel-nutzungs-limit-nachricht",
                    "§cTeam-Duel-Limit erreicht! Du kannst §e{item} §cim Team-Duel nicht mehr nutzen! §8(§e{genutzt}/{limit}§8)")
                .replace("{item}", name)
                .replace("{genutzt}", String.valueOf(genutzt))
                .replace("{limit}", String.valueOf(limit));
            player.sendMessage(msg);
            return false;
        }
        return true;
    }

    public void registriereTeamDuelNutzung(Player player, String itemKey) {
        if (!plugin.getTeamDuelManager().isImTeamDuel(player)) return;
        teamDuelZaehler
            .computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
            .merge(itemKey, 1, Integer::sum);
    }

    public int getTeamDuelNutzungen(Player player, String itemKey) {
        Map<String, Integer> map = teamDuelZaehler.get(player.getUniqueId());
        if (map == null) return 0;
        return map.getOrDefault(itemKey, 0);
    }

    public void resetteTeamDuelZaehler(Player player) {
        resetteTeamDuelZaehler(player.getUniqueId());
    }

    public void resetteTeamDuelZaehler(UUID uuid) {
        teamDuelZaehler.remove(uuid);
    }

    // ── Inventar-Limit (bestehendes System – prüft Inventargröße) ────────────

    public boolean pruefeInventar(Player player) {
        if (!plugin.getConfig().getBoolean("item-limits-aktiv", true)) return true;
        if (!plugin.getConfig().contains("item-limits")) return true;
        org.bukkit.configuration.ConfigurationSection sec = plugin.getConfig().getConfigurationSection("item-limits");
        if (sec == null) return true;
        boolean allesOk = true;
        for (String key : sec.getKeys(false)) {
            int limit = plugin.getConfig().getInt("item-limits." + key, -1);
            if (limit < 0) continue;
            int anzahl = zaehleItems(player, key);
            if (anzahl > limit) {
                entferneItems(player, key, anzahl - limit);
                String name = ITEM_NAMEN.getOrDefault(key, key);
                player.sendMessage(plugin.getConfig()
                    .getString("item-limit-nachricht", "§cLimit: Maximal §e{limit}x §c{item}§c!")
                    .replace("{limit}", String.valueOf(limit))
                    .replace("{item}", name));
                allesOk = false;
            }
        }
        return allesOk;
    }

    public boolean pruefeItem(Player player, String itemKey) {
        if (!plugin.getConfig().getBoolean("item-limits-aktiv", true)) return true;
        int limit = plugin.getConfig().getInt("item-limits." + itemKey, -1);
        if (limit < 0) return true;
        int anzahl = zaehleItems(player, itemKey);
        if (anzahl > limit) {
            entferneItems(player, itemKey, anzahl - limit);
            String name = ITEM_NAMEN.getOrDefault(itemKey, itemKey);
            player.sendMessage(plugin.getConfig()
                .getString("item-limit-nachricht", "§cLimit: Maximal §e{limit}x §c{item}§c!")
                .replace("{limit}", String.valueOf(limit))
                .replace("{item}", name));
            return false;
        }
        return true;
    }

    // ── Hilfsmethoden ────────────────────────────────────────────────────────

    public String getItemKey(ItemStack item) {
        if (item == null) return null;
        if (item.getType() == Material.POTION
            || item.getType() == Material.SPLASH_POTION
            || item.getType() == Material.LINGERING_POTION) {
            if (item.getItemMeta() instanceof org.bukkit.inventory.meta.PotionMeta meta) {
                PotionType type = meta.getBasePotionType();
                if (type != null) return type.name();
            }
            return null;
        }
        return item.getType().name();
    }

    public boolean istBegrenztesItem(String key) {
        if (key == null) return false;
        return plugin.getConfig().contains("item-nutzungs-limits." + key)
            || plugin.getConfig().contains("item-limits." + key)
            || plugin.getConfig().contains("duel-nutzungs-limits." + key)
            || plugin.getConfig().contains("team-duel-nutzungs-limits." + key);
    }

    private int zaehleItems(Player player, String key) {
        if (istTrankKey(key)) return zaehleTrank(player, key);
        try {
            Material mat = Material.valueOf(key);
            int count = 0;
            for (ItemStack item : player.getInventory().getContents())
                if (item != null && item.getType() == mat) count += item.getAmount();
            return count;
        } catch (IllegalArgumentException e) { return 0; }
    }

    private int zaehleTrank(Player player, String potionKey) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null) continue;
            if ((item.getType() == Material.POTION
                || item.getType() == Material.SPLASH_POTION
                || item.getType() == Material.LINGERING_POTION)
                && istPassenderTrank(item, potionKey)) count += item.getAmount();
        }
        return count;
    }

    private boolean istPassenderTrank(ItemStack item, String potionKey) {
        if (!(item.getItemMeta() instanceof org.bukkit.inventory.meta.PotionMeta meta)) return false;
        PotionType type = meta.getBasePotionType();
        return type != null && type.name().equalsIgnoreCase(potionKey);
    }

    private void entferneItems(Player player, String key, int menge) {
        if (istTrankKey(key)) { entferneTraenke(player, key, menge); return; }
        try {
            Material mat = Material.valueOf(key);
            int noch = menge;
            ItemStack[] contents = player.getInventory().getContents();
            for (int i = contents.length - 1; i >= 0 && noch > 0; i--) {
                ItemStack item = contents[i];
                if (item != null && item.getType() == mat) {
                    int entfernt = Math.min(item.getAmount(), noch);
                    item.setAmount(item.getAmount() - entfernt);
                    noch -= entfernt;
                }
            }
            player.updateInventory();
        } catch (IllegalArgumentException ignored) {}
    }

    private void entferneTraenke(Player player, String potionKey, int menge) {
        int noch = menge;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = contents.length - 1; i >= 0 && noch > 0; i--) {
            ItemStack item = contents[i];
            if (item == null) continue;
            if ((item.getType() == Material.POTION
                || item.getType() == Material.SPLASH_POTION
                || item.getType() == Material.LINGERING_POTION)
                && istPassenderTrank(item, potionKey)) {
                int entfernt = Math.min(item.getAmount(), noch);
                item.setAmount(item.getAmount() - entfernt);
                noch -= entfernt;
            }
        }
        player.updateInventory();
    }

    private boolean istTrankKey(String key) {
        return key.equals("FIRE_RESISTANCE") || key.equals("SPEED") || key.equals("STRENGTH")
            || key.equals("SLOW_FALLING") || key.equals("INVISIBILITY")
            || key.equals("INSTANT_HEALTH");
    }
}
