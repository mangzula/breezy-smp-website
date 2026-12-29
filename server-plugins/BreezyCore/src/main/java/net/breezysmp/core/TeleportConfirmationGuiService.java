package net.breezysmp.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bedrock-friendly inventory confirmation for incoming teleport requests. */
public final class TeleportConfirmationGuiService implements Listener {
    private static final String TITLE = "§8✦ §bTeleport Request";
    private final Map<UUID, Actions> actions = new HashMap<>();

    private record Actions(Runnable confirm, Runnable deny) {}
    private static final class RequestHolder implements InventoryHolder {
        private final UUID target;
        private Inventory inventory;
        private RequestHolder(UUID target) { this.target = target; }
        @Override public Inventory getInventory() { return inventory; }
    }

    public void open(Player target, Player requester, Runnable confirm, Runnable deny) {
        RequestHolder holder = new RequestHolder(target.getUniqueId());
        Inventory inventory = Bukkit.createInventory(holder, 27, TITLE);
        holder.inventory = inventory;

        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, "§8 ");
        for (int slot = 0; slot < 27; slot++) inventory.setItem(slot, filler);

        ItemStack denyItem = item(Material.RED_CONCRETE, "§c§l✖ DENY",
                "§7Decline this teleport request");
        inventory.setItem(11, denyItem);

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skull = (SkullMeta) head.getItemMeta();
        if (skull != null) {
            skull.setOwningPlayer(requester);
            skull.setDisplayName("§b§l" + requester.getName());
            skull.setLore(List.of("§7wants to teleport", "§7to you"));
            head.setItemMeta(skull);
        }
        inventory.setItem(13, head);

        ItemStack acceptItem = item(Material.LIME_CONCRETE, "§a§l✔ CONFIRM",
                "§7Accept and begin the normal 3-second delay");
        inventory.setItem(15, acceptItem);
        actions.put(target.getUniqueId(), new Actions(confirm, deny));
        target.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getView().getTopInventory().getHolder() instanceof RequestHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) return;
        Actions callbacks = actions.remove(holder.target);
        if (callbacks == null) { player.closeInventory(); return; }
        player.closeInventory();
        if (event.getRawSlot() == 11) callbacks.deny().run();
        else if (event.getRawSlot() == 15) callbacks.confirm().run();
        else actions.put(holder.target, callbacks);
    }

    public void forget(UUID playerId) { actions.remove(playerId); }

    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore.length > 0) meta.setLore(List.of(lore));
            stack.setItemMeta(meta);
        }
        return stack;
    }
}