package net.breezysmp.staff.command;

import net.breezysmp.staff.BreezyStaffPlugin;
import net.breezysmp.staff.RolesStore;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public final class StaffRoleCommand implements CommandExecutor {
    private final BreezyStaffPlugin plugin;
    private final RolesStore roles;

    public StaffRoleCommand(BreezyStaffPlugin plugin, RolesStore roles) {
        this.plugin = plugin;
        this.roles = roles;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("breezystaff.manage")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /staffrole <player> <role>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "That player must be online.");
            return true;
        }
        String role = args[1].toLowerCase();
        if (!plugin.isConfiguredRole(role)) {
            sender.sendMessage(ChatColor.RED + "That role is not configured in BreezyStaff.");
            return true;
        }
        if (role.equals("owner")) {
            sender.sendMessage(ChatColor.RED + "Owner is assigned only through owner-uuid in config.yml.");
            return true;
        }
        String currentRole = sender instanceof Player p
                ? roles.getRole(p.getUniqueId()) : "owner";
        if (sender instanceof Player && plugin.rolePriority(currentRole) <= plugin.rolePriority(role)) {
            sender.sendMessage(ChatColor.RED + "You cannot assign a role equal to or above your own.");
            return true;
        }
        roles.setRole(target.getUniqueId(), role);
        plugin.applyRole(target);
        sender.sendMessage(ChatColor.GREEN + "Set " + target.getName() + "'s BreezyStaff role to " + role + ".");
        target.sendMessage(ChatColor.GREEN + "Your BreezyStaff role is now " + role + ".");
        return true;
    }
}
