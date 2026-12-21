package net.breezysmp.staff;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class PlayerRoleListener implements Listener {
    private final BreezyStaffPlugin plugin;
    private final RolesStore roles;

    public PlayerRoleListener(BreezyStaffPlugin plugin, RolesStore roles) {
        this.plugin = plugin;
        this.roles = roles;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (roles.getRole(event.getPlayer().getUniqueId()).isBlank()) {
            roles.setRole(event.getPlayer().getUniqueId(), "member");
        }
        plugin.applyRole(event.getPlayer());
    }
}
