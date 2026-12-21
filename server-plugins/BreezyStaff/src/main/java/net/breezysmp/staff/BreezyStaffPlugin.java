package net.breezysmp.staff;

import net.breezysmp.staff.command.StaffRoleCommand;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class BreezyStaffPlugin extends JavaPlugin {
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();
    private RolesStore roles;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.roles = new RolesStore(this);
        getCommand("staffrole").setExecutor(new StaffRoleCommand(this, roles));
        Bukkit.getPluginManager().registerEvents(new PlayerRoleListener(this, roles), this);
        for (Player player : Bukkit.getOnlinePlayers()) applyRole(player);
        getLogger().info("BreezyStaff enabled with an independent roles database.");
    }

    @Override
    public void onDisable() {
        for (Map.Entry<UUID, PermissionAttachment> entry : attachments.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) player.removeAttachment(entry.getValue());
        }
        attachments.clear();
        if (roles != null) roles.save();
    }

    public void applyRole(Player player) {
        String ownerUuid = getConfig().getString("owner-uuid", "").trim();
        if (!ownerUuid.isEmpty() && ownerUuid.equalsIgnoreCase(player.getUniqueId().toString())) {
            roles.setRole(player.getUniqueId(), "owner");
        }

        PermissionAttachment previous = attachments.remove(player.getUniqueId());
        if (previous != null) player.removeAttachment(previous);

        String role = roles.getRole(player.getUniqueId());
        List<String> permissions = getConfig().getStringList("roles." + role.toLowerCase(Locale.ROOT) + ".permissions");
        PermissionAttachment attachment = player.addAttachment(this);
        if (permissions.contains("*")) {
            attachment.setPermission("*", true);
            attachment.setPermission("breezystaff.manage", true);
        } else {
            for (String permission : permissions) {
                if (permission != null && !permission.isBlank()) attachment.setPermission(permission, true);
            }
        }
        attachments.put(player.getUniqueId(), attachment);
    }

    public boolean isConfiguredRole(String role) {
        return getConfig().isConfigurationSection("roles." + role.toLowerCase(Locale.ROOT));
    }

    public int rolePriority(String role) {
        return getConfig().getInt("roles." + role.toLowerCase(Locale.ROOT) + ".priority", -1);
    }
}
