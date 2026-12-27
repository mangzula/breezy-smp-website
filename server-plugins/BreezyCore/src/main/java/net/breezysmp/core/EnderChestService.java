package net.breezysmp.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

public final class EnderChestService implements Listener {
    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    private static final class ViewHolder implements InventoryHolder {
        final String type;
        final UUID owner;
        final boolean readOnly;
        ViewHolder(String type, UUID owner, boolean readOnly) {
            this.type = type;
            this.owner = owner;
            this.readOnly = readOnly;
        }
        @Override public Inventory getInventory() { return null; }
    }

    public EnderChestService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "enderchests.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    private boolean canInspect(Player player) {
        return player.isOp()
                || player.hasPermission("breezycore.inventorysee")
                || player.hasPermission("breezycore.staffchat")
                || player.hasPermission("breezycore.admin");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage().trim();
        if (!message.startsWith("/")) return;
        String[] parts = message.substring(1).split("\\s+");
        if (parts.length == 0) return;
        String root = parts[0].toLowerCase(java.util.Locale.ROOT);
        int colon = root.indexOf(':');
        if (colon >= 0) root = root.substring(colon + 1);
        Player player = event.getPlayer();

        if (root.equals("enderchest") || root.equals("ec")) {
            event.setCancelled(true);
            openOwnEnderChest(player);
            return;
        }
        if (root.equals("endersee") || root.equals("invsee")) {
            event.setCancelled(true);
            if (!canInspect(player)) {
                player.sendMessage("§cYou do not have permission to inspect player inventories.");
                return;
            }
            if (parts.length < 2) {
                player.sendMessage(root.equals("endersee")
                        ? "§cUsage: /endersee <player>" : "§cUsage: /invsee <player>");
                return;
            }
            if (root.equals("endersee")) {
                OfflinePlayer target = Bukkit.getOfflinePlayer(parts[1]);
                openEnderChest(player, target.getUniqueId(), target.getName() == null ? parts[1] : target.getName(), false);
            } else {
                Player target = Bukkit.getPlayerExact(parts[1]);
                if (target == null) {
                    player.sendMessage("§cThat player must be online to inspect their inventory.");
                    return;
                }
                openInventoryView(player, target);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnderChestBlock(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND
                || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.ENDER_CHEST) return;
        event.setCancelled(true);
        openOwnEnderChest(event.getPlayer());
    }

    private void openOwnEnderChest(Player player) {
        openEnderChest(player, player.getUniqueId(), player.getName(), true);
    }

    private void openEnderChest(Player viewer, UUID owner, String ownerName, boolean editable) {
        String root = "players." + owner;
        Inventory inventory = Bukkit.createInventory(new ViewHolder("ender", owner, !editable),
                36, "§8" + (editable ? "Ender Chest" : ownerName + "'s Ender Chest"));

        Player ownerPlayer = Bukkit.getPlayer(owner);
        if (!data.getBoolean(root + ".migrated", false) && ownerPlayer != null) {
            ItemStack[] oldContents = ownerPlayer.getEnderChest().getContents();
            for (int slot = 0; slot < Math.min(27, oldContents.length); slot++) {
                ItemStack item = oldContents[slot];
                if (item != null && !item.getType().isAir()) inventory.setItem(slot, item.clone());
            }
            if (saveInventory(owner, inventory)) {
                ownerPlayer.getEnderChest().clear();
                data.set(root + ".migrated", true);
                saveData();
            } else {
                viewer.sendMessage("§cThat Ender Chest could not be saved. Please try again.");
                return;
            }
        } else {
            for (int slot = 0; slot < 36; slot++) {
                ItemStack item = data.getItemStack(root + ".slots." + slot);
                if (item != null && !item.getType().isAir()) inventory.setItem(slot, item.clone());
            }
        }
        viewer.openInventory(inventory);
    }

    private boolean saveInventory(UUID owner, Inventory inventory) {
        String root = "players." + owner + ".slots";
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = inventory.getItem(slot);
            data.set(root + "." + slot, item == null || item.getType().isAir() ? null : item.clone());
        }
        return saveData();
    }

    private boolean saveData() {
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) return false;
            data.save(file);
            return true;
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save expanded Ender Chests: " + exception.getMessage());
            return false;
        }
    }

    private void openInventoryView(Player viewer, Player target) {
        Inventory inventory = Bukkit.createInventory(new ViewHolder("invsee", target.getUniqueId(), true),
                54, "§8Inventory: " + target.getName());
        ItemStack[] contents = target.getInventory().getStorageContents();
        for (int slot = 0; slot < Math.min(36, contents.length); slot++) {
            ItemStack item = contents[slot];
            if (item != null && !item.getType().isAir()) inventory.setItem(slot, item.clone());
        }
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta paneMeta = pane.getItemMeta();
        paneMeta.setDisplayName(" ");
        pane.setItemMeta(paneMeta);
        for (int slot = 36; slot < 54; slot++) inventory.setItem(slot, pane);

        ItemStack[] armor = target.getInventory().getArmorContents();
        // Bukkit armor order: boots, leggings, chestplate, helmet.
        int[] displaySlots = {48, 47, 46, 45};
        for (int i = 0; i < Math.min(armor.length, displaySlots.length); i++) {
            ItemStack item = armor[i];
            if (item != null && !item.getType().isAir()) inventory.setItem(displaySlots[i], item.clone());
        }
        ItemStack offhand = target.getInventory().getItemInOffHand();
        if (offhand != null && !offhand.getType().isAir()) inventory.setItem(50, offhand.clone());
        viewer.openInventory(inventory);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof ViewHolder holder)) return;
        if (holder.type.equals("ender") && !holder.readOnly) {
            saveInventory(holder.owner, event.getInventory());
            data.set("players." + holder.owner + ".migrated", true);
            saveData();
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ViewHolder holder && holder.readOnly) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ViewHolder holder && holder.readOnly) {
            event.setCancelled(true);
        }
    }

    public void save() {
        saveData();
    }
}
