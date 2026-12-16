package net.breezysmp.staff;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class BreezyStaffPlugin extends JavaPlugin {
    private YamlConfiguration users;
    private YamlConfiguration audit;
    private File usersFile;
    private File auditFile;
    private final Set<UUID> vanished = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().severe("Could not create BreezyStaff data directory.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        usersFile = new File(getDataFolder(), getConfig().getString("storage.users-file", "users.yml"));
        auditFile = new File(getDataFolder(), getConfig().getString("storage.audit-file", "audit.yml"));
        users = YamlConfiguration.loadConfiguration(usersFile);
        audit = YamlConfiguration.loadConfiguration(auditFile);
        getLogger().info("BreezyStaff enabled with independent role and audit storage.");
    }

    @Override
    public void onDisable() {
        save(users, usersFile);
        save(audit, auditFile);
        for (UUID uuid : vanished) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                for (Player viewer : Bukkit.getOnlinePlayers()) viewer.showPlayer(this, player);
            }
        }
    }

    private void save(YamlConfiguration yaml, File file) {
        if (yaml == null || file == null) return;
        try {
            yaml.save(file);
        } catch (IOException exception) {
            getLogger().severe("Could not save " + file.getName() + ": " + exception.getMessage());
        }
    }

    private String role(UUID uuid) {
        if (getConfig().getStringList("owners").contains(uuid.toString())) return "OWNER";
        if (getConfig().getStringList("co-owners").contains(uuid.toString())) return "CO_OWNER";
        return users.getString("roles." + uuid, "MEMBER").toUpperCase();
    }

    private boolean hasStaffPermission(UUID uuid, String permission) {
        String role = role(uuid);
        if (role.equals("OWNER") || role.equals("CO_OWNER")) return true;
        return getConfig().getStringList("roles." + role + ".permissions").contains("*")
                || getConfig().getStringList("roles." + role + ".permissions").contains(permission);
    }

    private void log(String actor, String action, String target, String details) {
        int next = audit.getMapList("entries").size();
        audit.set("entries." + next + ".time", Instant.now().toString());
        audit.set("entries." + next + ".actor", actor);
        audit.set("entries." + next + ".action", action);
        audit.set("entries." + next + ".target", target);
        audit.set("entries." + next + ".details", details);
        save(audit, auditFile);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase()) {
            case "staffrole" -> roleCommand(sender, args);
            case "staffchat" -> staffChat(sender, args);
            case "vanish" -> vanish(sender);
            default -> false;
        };
    }

    private boolean roleCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        if (!hasStaffPermission(actor.getUniqueId(), "staff.roles.manage")) {
            sender.sendMessage("You do not have permission to manage staff roles.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /staffrole <player> <OWNER|CO_OWNER|ADMIN|MODERATOR|HELPER|MEMBER>");
            return true;
        }
        String requested = args[1].toUpperCase();
        if (!getConfig().isConfigurationSection("roles." + requested)) {
            sender.sendMessage("Unknown role.");
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        users.set("roles." + target.getUniqueId(), requested);
        save(users, usersFile);
        log(actor.getName(), "ROLE_CHANGE", target.getName() == null ? args[0] : target.getName(), requested);
        sender.sendMessage("Assigned " + requested + " to " + (target.getName() == null ? args[0] : target.getName()) + ".");
        return true;
    }

    private boolean staffChat(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        if (!hasStaffPermission(actor.getUniqueId(), "staff.chat")) {
            sender.sendMessage("You do not have permission to use staff chat.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage("Usage: /staffchat <message>");
            return true;
        }
        String message = String.join(" ", args);
        String formatted = "§8[§cStaff§8] §f" + actor.getName() + "§7: §f" + message;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (hasStaffPermission(online.getUniqueId(), "staff.chat")) online.sendMessage(formatted);
        }
        log(actor.getName(), "STAFF_CHAT", "STAFF", message);
        return true;
    }

    private boolean vanish(CommandSender sender) {
        if (!(sender instanceof Player actor)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        if (!hasStaffPermission(actor.getUniqueId(), "staff.vanish")) {
            sender.sendMessage("You do not have permission to vanish.");
            return true;
        }
        if (vanished.remove(actor.getUniqueId())) {
            for (Player viewer : Bukkit.getOnlinePlayers()) viewer.showPlayer(this, actor);
            actor.sendMessage("§aYou are now visible.");
            log(actor.getName(), "VANISH_OFF", actor.getName(), "");
        } else {
            vanished.add(actor.getUniqueId());
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!hasStaffPermission(viewer.getUniqueId(), "staff.vanish")) viewer.hidePlayer(this, actor);
            }
            actor.sendMessage("§aYou are now vanished.");
            log(actor.getName(), "VANISH_ON", actor.getName(), "");
        }
        return true;
    }
}
