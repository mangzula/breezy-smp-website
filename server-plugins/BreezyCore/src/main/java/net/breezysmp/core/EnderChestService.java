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
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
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

    private boolean hasStoredItems(String root) {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = data.getItemStack(root + ".slots." + slot);
            if (item != null && !item.getType().isAir()) return true;
        }
        return false;
    }

    private boolean hasLegacyItems(Player owner) {
        for (ItemStack item : owner.getEnderChest().getContents()) {
            if (item != null && !item.getType().isAir()) return true;
        }
        return false;
    }

    private void openEnderChest(Player viewer, UUID owner, String ownerName, boolean editable) {
        String root = "players." + owner;
        Inventory inventory = Bukkit.createInventory(new ViewHolder("ender", owner, !editable),
                36, "§8" + (editable ? "Ender Chest" : ownerName + "'s Ender Chest"));

        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = data.getItemStack(root + ".slots." + slot);
            if (item != null && !item.getType().isAir()) inventory.setItem(slot, item.clone());
        }

        Player ownerPlayer = Bukkit.getPlayer(owner);
        boolean storedItemsExist = hasStoredItems(root);
        boolean migrated = data.getBoolean(root + ".migrated", false);

        // Import the vanilla 27-slot chest only when no expanded data exists.
        // This also recovers a legacy chest if its migration flag was saved early.
        if (ownerPlayer != null && !storedItemsExist && hasLegacyItems(ownerPlayer)) {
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
        } else if (!migrated && !storedItemsExist && ownerPlayer != null) {
            data.set(root + ".migrated", true);
            saveData();
        } else if (storedItemsExist && ownerPlayer != null && hasLegacyItems(ownerPlayer)) {
            plugin.getLogger().warning("Legacy Ender Chest contents for " + ownerName
                    + " were left untouched because expanded Ender Chest data already exists. "
                    + "Check the player's vanilla Ender Chest before clearing any data.");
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
        Inventory inventory = Bukkit.createInventory(new ViewHolder("inventory", target.getUniqueId(), false),
                54, "§8" + target.getName() + "'s Inventory");
        ItemStack[] storage = target.getInventory().getStorageContents();
        // Main inventory occupies the first three rows; hotbar is the fourth row.
        for (int slot = 9; slot < 36; slot++) {
            ItemStack item = storage[slot];
            if (item != null && !item.getType().isAir()) inventory.setItem(slot - 9, item.clone());
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack item = storage[slot];
            if (item != null && !item.getType().isAir()) inventory.setItem(slot + 27, item.clone());
        }
        ItemStack[] armor = target.getInventory().getArmorContents(); // boots, leggings, chestplate, helmet
        inventory.setItem(45, armor[3] == null ? null : armor[3].clone());
        inventory.setItem(46, armor[2] == null ? null : armor[2].clone());
        inventory.setItem(47, armor[1] == null ? null : armor[1].clone());
        inventory.setItem(48, armor[0] == null ? null : armor[0].clone());
        ItemStack offhand = target.getInventory().getItemInOffHand();
        inventory.setItem(50, offhand == null || offhand.getType().isAir() ? null : offhand.clone());

        // These positions are intentionally not mapped to the target inventory.
        // Fill and lock them so items can never be placed into slots that are not saved.
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        org.bukkit.inventory.meta.ItemMeta fillerMeta = filler.getItemMeta();
        fillerMeta.setDisplayName("§8");
        filler.setItemMeta(fillerMeta);
        for (int slot : new int[] {49, 51, 52, 53}) inventory.setItem(slot, filler);

        viewer.openInventory(inventory);
    }

    private void syncInventoryView(ViewHolder holder, Inventory view) {
        if (!holder.type.equals("inventory")) return;
        Player target = Bukkit.getPlayer(holder.owner);
        if (target == null || !target.isOnline()) return;
        ItemStack[] storage = target.getInventory().getStorageContents();
        for (int slot = 9; slot < 36; slot++) {
            ItemStack item = view.getItem(slot - 9);
            storage[slot] = item == null || item.getType().isAir() ? null : item.clone();
        }
        for (int slot = 0; slot < 9; slot++) {
            ItemStack item = view.getItem(slot + 27);
            storage[slot] = item == null || item.getType().isAir() ? null : item.clone();
        }
        target.getInventory().setStorageContents(storage);
        target.getInventory().setArmorContents(new ItemStack[] {
                cloneOrNull(view.getItem(48)), cloneOrNull(view.getItem(47)),
                cloneOrNull(view.getItem(46)), cloneOrNull(view.getItem(45))
        });
        target.getInventory().setItemInOffHand(cloneOrNull(view.getItem(50)));
    }

    private ItemStack cloneOrNull(ItemStack item) {
        return item == null || item.getType().isAir() ? null : item.clone();
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof ViewHolder holder)) return;
        if (holder.type.equals("ender") && !holder.readOnly) {
            saveInventory(holder.owner, event.getInventory());
            data.set("players." + holder.owner + ".migrated", true);
            saveData();
        } else if (holder.type.equals("inventory")) {
            syncInventoryView(holder, event.getInventory());
        }
    }

    private boolean isMappedInventorySlot(int slot) {
        return (slot >= 0 && slot <= 48) || slot == 50;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ViewHolder holder)) return;
        if (holder.readOnly) {
            event.setCancelled(true);
            return;
        }
        if (!holder.type.equals("inventory")) return;

        int rawSlot = event.getRawSlot();
        if (rawSlot >= 0 && rawSlot < event.getView().getTopInventory().getSize()
                && !isMappedInventorySlot(rawSlot)) {
            event.setCancelled(true);
            return;
        }
        // Prevent shift-clicking items from the viewer's inventory into unmapped
        // display slots. Staff can still place items into mapped slots normally.
        if (rawSlot >= event.getView().getTopInventory().getSize() && event.isShiftClick()) {
            event.setCancelled(true);
            return;
        }
        if (!event.isCancelled()) {
            Inventory top = event.getView().getTopInventory();
            Bukkit.getScheduler().runTask(plugin, () -> syncInventoryView(holder, top));
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ViewHolder holder)) return;
        if (holder.readOnly) {
            event.setCancelled(true);
            return;
        }
        if (!holder.type.equals("inventory")) return;
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < event.getView().getTopInventory().getSize() && !isMappedInventorySlot(rawSlot)) {
                event.setCancelled(true);
                return;
            }
        }
        if (!event.isCancelled()) {
            Inventory top = event.getView().getTopInventory();
            Bukkit.getScheduler().runTask(plugin, () -> syncInventoryView(holder, top));
        }
    }

    public void save() {
        saveData();
    }
}
