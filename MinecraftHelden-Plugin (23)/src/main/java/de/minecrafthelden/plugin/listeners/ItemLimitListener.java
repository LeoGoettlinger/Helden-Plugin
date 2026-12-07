package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

public class ItemLimitListener implements Listener {

    private final MinecraftHeldenPlugin plugin;

    private static final Material[] GECHECKTE_ITEMS = {
        Material.ENDER_PEARL, Material.WIND_CHARGE, Material.GOLDEN_APPLE,
        Material.ENCHANTED_GOLDEN_APPLE, Material.CHORUS_FRUIT,
        Material.TOTEM_OF_UNDYING, Material.POTION, Material.SPLASH_POTION,
        Material.LINGERING_POTION
    };

    public ItemLimitListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    // ── Nutzungs-Limit: Rechtsklick ──────────────────────────────────────────
    // Behandelt: Enderperle, WindCharge, ChorusFruit, SplashPotion, LingeringPotion

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR
            && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null) return;

        boolean imTeamDuel = plugin.getTeamDuelManager().isImTeamDuel(player);
        boolean imDuel     = !imTeamDuel && plugin.getDuelManager().isImDuel(player);
        boolean imCombat   = !imTeamDuel && !imDuel && plugin.getCombatManager().isImCombat(player);
        if (!imTeamDuel && !imDuel && !imCombat) return;

        String key = plugin.getItemLimitManager().getItemKey(item);
        if (key == null || !plugin.getItemLimitManager().istBegrenztesItem(key)) return;

        // Enderperle + Wind Charge: Limit-PRÜFUNG hier, Zählung macht onProjectile
        if (item.getType() == Material.ENDER_PEARL || item.getType() == Material.WIND_CHARGE) {
            if (imTeamDuel) {
                if (!plugin.getItemLimitManager().darfTeamDuelNutzen(player, key))
                    event.setCancelled(true);
            } else if (imDuel) {
                if (!plugin.getItemLimitManager().darfDuelNutzen(player, key))
                    event.setCancelled(true);
            } else {
                if (!plugin.getItemLimitManager().darfNutzen(player, key))
                    event.setCancelled(true);
            }
            return;
        }

        // ChorusFruit: Prüfung + Zählung hier
        if (item.getType() == Material.CHORUS_FRUIT) {
            if (imTeamDuel) {
                if (!plugin.getItemLimitManager().darfTeamDuelNutzen(player, key)) {
                    event.setCancelled(true); return;
                }
                plugin.getItemLimitManager().registriereTeamDuelNutzung(player, key);
            } else if (imDuel) {
                if (!plugin.getItemLimitManager().darfDuelNutzen(player, key)) {
                    event.setCancelled(true); return;
                }
                plugin.getItemLimitManager().registriereDuelNutzung(player, key);
            } else {
                if (!plugin.getItemLimitManager().darfNutzen(player, key)) {
                    event.setCancelled(true); return;
                }
                plugin.getItemLimitManager().registriereNutzung(player, key);
            }
            return;
        }

        // SplashPotion + LingeringPotion: Prüfung + Zählung hier
        if (item.getType() == Material.SPLASH_POTION || item.getType() == Material.LINGERING_POTION) {
            if (imTeamDuel) {
                if (!plugin.getItemLimitManager().darfTeamDuelNutzen(player, key)) {
                    event.setCancelled(true); return;
                }
                plugin.getItemLimitManager().registriereTeamDuelNutzung(player, key);
            } else if (imDuel) {
                if (!plugin.getItemLimitManager().darfDuelNutzen(player, key)) {
                    event.setCancelled(true); return;
                }
                plugin.getItemLimitManager().registriereDuelNutzung(player, key);
            } else {
                if (!plugin.getItemLimitManager().darfNutzen(player, key)) {
                    event.setCancelled(true); return;
                }
                plugin.getItemLimitManager().registriereNutzung(player, key);
            }
        }
    }

    // ── Nutzungs-Limit: Essen/Trinken ─────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        // ChorusFruit + SplashPotion/Lingering werden in onInteract gezählt
        if (item.getType() == Material.CHORUS_FRUIT) return;
        if (item.getType() == Material.SPLASH_POTION || item.getType() == Material.LINGERING_POTION) return;

        boolean imTeamDuel = plugin.getTeamDuelManager().isImTeamDuel(player);
        boolean imDuel     = !imTeamDuel && plugin.getDuelManager().isImDuel(player);
        boolean imCombat   = !imTeamDuel && !imDuel && plugin.getCombatManager().isImCombat(player);
        if (!imTeamDuel && !imDuel && !imCombat) return;

        String key = plugin.getItemLimitManager().getItemKey(item);
        if (key == null || !plugin.getItemLimitManager().istBegrenztesItem(key)) return;

        if (imTeamDuel) {
            if (!plugin.getItemLimitManager().darfTeamDuelNutzen(player, key)) {
                event.setCancelled(true); return;
            }
            plugin.getItemLimitManager().registriereTeamDuelNutzung(player, key);
        } else if (imDuel) {
            if (!plugin.getItemLimitManager().darfDuelNutzen(player, key)) {
                event.setCancelled(true); return;
            }
            plugin.getItemLimitManager().registriereDuelNutzung(player, key);
        } else {
            if (!plugin.getItemLimitManager().darfNutzen(player, key)) {
                event.setCancelled(true); return;
            }
            plugin.getItemLimitManager().registriereNutzung(player, key);
        }
    }

    // ── Nutzungs-Limit: Projektil (Enderperle, Wind Charge) ──────────────────
    // Zählung HIER (nicht in onInteract) damit nur tatsächlich geworfene Objekte zählen

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectile(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player)) return;

        boolean imTeamDuel = plugin.getTeamDuelManager().isImTeamDuel(player);
        boolean imDuel     = !imTeamDuel && plugin.getDuelManager().isImDuel(player);
        boolean imCombat   = !imTeamDuel && !imDuel && plugin.getCombatManager().isImCombat(player);
        if (!imTeamDuel && !imDuel && !imCombat) return;

        String key = switch (event.getEntity().getType()) {
            case ENDER_PEARL -> "ENDER_PEARL";
            case WIND_CHARGE -> "WIND_CHARGE";
            default -> null;
        };
        if (key == null) return;

        if (imTeamDuel) {
            plugin.getItemLimitManager().registriereTeamDuelNutzung(player, key);
        } else if (imDuel) {
            plugin.getItemLimitManager().registriereDuelNutzung(player, key);
        } else {
            plugin.getItemLimitManager().registriereNutzung(player, key);
        }
    }

    // ── Inventar-Limit: Aufheben ──────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!istRelevantesMaterial(event.getItem().getItemStack().getType())) return;
        new BukkitRunnable() {
            @Override public void run() {
                if (player.isOnline()) plugin.getItemLimitManager().pruefeInventar(player);
            }
        }.runTaskLater(plugin, 1L);
    }

    // ── Inventar-Limit: Klick ─────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack item = event.getCurrentItem();
        if (item == null || !istRelevantesMaterial(item.getType())) return;
        new BukkitRunnable() {
            @Override public void run() {
                if (player.isOnline()) plugin.getItemLimitManager().pruefeInventar(player);
            }
        }.runTaskLater(plugin, 1L);
    }

    private boolean istRelevantesMaterial(Material mat) {
        for (Material m : GECHECKTE_ITEMS) if (m == mat) return true;
        return false;
    }
}
