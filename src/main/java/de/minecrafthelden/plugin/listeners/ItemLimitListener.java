package de.minecrafthelden.plugin.listeners;

import de.minecrafthelden.plugin.MinecraftHeldenPlugin;
import de.minecrafthelden.plugin.manager.ItemLimitManager;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class ItemLimitListener implements Listener {

    private static final Material[] GECHECKTE_ITEMS = {
        Material.ENDER_PEARL, Material.WIND_CHARGE, Material.GOLDEN_APPLE,
        Material.ENCHANTED_GOLDEN_APPLE, Material.CHORUS_FRUIT,
        Material.TOTEM_OF_UNDYING, Material.POTION, Material.SPLASH_POTION,
        Material.LINGERING_POTION
    };

    private final MinecraftHeldenPlugin plugin;

    public ItemLimitListener(MinecraftHeldenPlugin plugin) {
        this.plugin = plugin;
    }

    // ── Nutzung vor dem Item-Effekt prüfen ───────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        if (item == null) return;

        Material material = item.getType();
        if (material != Material.ENDER_PEARL && material != Material.WIND_CHARGE
                && material != Material.SPLASH_POTION && material != Material.LINGERING_POTION) return;

        ItemLimitManager limits = plugin.getItemLimitManager();
        String key = limits.getItemKey(item);
        if (key == null || !limits.istBegrenztesItem(key)) return;

        if (!darfNutzen(event.getPlayer(), key)) event.setCancelled(true);
    }

    // Essen und trinkbare Tränke werden gezählt, wenn der Consume-Event tatsächlich durchgeht.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsumeCheck(PlayerItemConsumeEvent event) {
        ItemStack item = event.getItem();
        if (item.getType() == Material.SPLASH_POTION || item.getType() == Material.LINGERING_POTION) return;

        ItemLimitManager limits = plugin.getItemLimitManager();
        String key = limits.getItemKey(item);
        if (key == null || !limits.istBegrenztesItem(key)) return;
        if (!darfNutzen(event.getPlayer(), key)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        ItemStack item = event.getItem();
        if (item.getType() == Material.SPLASH_POTION || item.getType() == Material.LINGERING_POTION) return;

        String key = plugin.getItemLimitManager().getItemKey(item);
        if (key != null && plugin.getItemLimitManager().istBegrenztesItem(key)) {
            registriereNutzung(event.getPlayer(), key);
        }
    }

    // Totems werden nicht über PlayerItemConsumeEvent verwendet.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onResurrectCheck(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        String key = totemKey(event, player);
        if (key != null && plugin.getItemLimitManager().istBegrenztesItem(key)
                && !darfNutzen(player, key)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        String key = totemKey(event, player);
        if (key != null && plugin.getItemLimitManager().istBegrenztesItem(key)) {
            registriereNutzung(player, key);
        }
    }

    private String totemKey(EntityResurrectEvent event, Player player) {
        EquipmentSlot hand = event.getHand();
        if (hand == null) return null;
        ItemStack item = hand == EquipmentSlot.OFF_HAND
            ? player.getInventory().getItemInOffHand()
            : player.getInventory().getItemInMainHand();
        String key = plugin.getItemLimitManager().getItemKey(item);
        return "TOTEM_OF_UNDYING".equals(key) ? key : null;
    }

    // Prüfung bei Interact verhindert den normalen Weg; die Launch-Events sichern auch
    // dispensierte oder durch andere Plugins gestartete Projektile ab und zählen nur echte Würfe.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectileCheck(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player)) return;
        String key = projectileKey(event);
        if (key != null && plugin.getItemLimitManager().istBegrenztesItem(key)
                && !darfNutzen(player, key)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectile(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player)) return;
        String key = projectileKey(event);
        if (key != null && plugin.getItemLimitManager().istBegrenztesItem(key)) {
            registriereNutzung(player, key);
        }
    }

    private String projectileKey(ProjectileLaunchEvent event) {
        return switch (event.getEntity().getType()) {
            case ENDER_PEARL -> "ENDER_PEARL";
            case WIND_CHARGE -> "WIND_CHARGE";
            case SPLASH_POTION, LINGERING_POTION -> event.getEntity() instanceof ThrownPotion potion
                ? plugin.getItemLimitManager().getItemKey(potion.getItem()) : null;
            default -> null;
        };
    }

    private boolean darfNutzen(Player player, String key) {
        if (plugin.getTeamDuelManager().isImTeamDuel(player)) {
            return plugin.getItemLimitManager().darfTeamDuelNutzen(player, key);
        }
        if (plugin.getDuelManager().isImDuel(player)) {
            return plugin.getItemLimitManager().darfDuelNutzen(player, key);
        }
        if (plugin.getCombatManager().isImCombat(player)) {
            return plugin.getItemLimitManager().darfNutzen(player, key);
        }
        return true;
    }

    private void registriereNutzung(Player player, String key) {
        if (plugin.getTeamDuelManager().isImTeamDuel(player)) {
            plugin.getItemLimitManager().registriereTeamDuelNutzung(player, key);
        } else if (plugin.getDuelManager().isImDuel(player)) {
            plugin.getItemLimitManager().registriereDuelNutzung(player, key);
        } else if (plugin.getCombatManager().isImCombat(player)) {
            plugin.getItemLimitManager().registriereNutzung(player, key);
        }
    }

    // ── Inventar-Limit nach Itembewegungen prüfen ────────────────────────────

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!istRelevantesMaterial(event.getItem().getItemStack().getType())) return;
        planeInventarPruefung(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) planeInventarPruefung(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) planeInventarPruefung(player);
    }

    private void planeInventarPruefung(Player player) {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) plugin.getItemLimitManager().pruefeInventar(player);
        }, 1L);
    }

    private boolean istRelevantesMaterial(Material material) {
        for (Material checked : GECHECKTE_ITEMS) if (checked == material) return true;
        return false;
    }
}
