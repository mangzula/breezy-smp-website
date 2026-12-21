package net.breezysmp.staff;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class BreezyStaffPlugin extends JavaPlugin implements org.bukkit.event.Listener {
    private YamlConfiguration users;
    private YamlConfiguration audit;
    private File usersFile;
    private File auditFile;
    private File punishmentsFile;
    private File reportsFile;
    private YamlConfiguration reports;
    private YamlConfiguration punishments;
    private final Set<UUID> frozen = new HashSet<>();
    private final Set<UUID> vanished = new HashSet<>();
    private final Map<UUID, Integer> reportPages = new HashMap<>();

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
        punishmentsFile = new File(getDataFolder(), "punishments.yml");
        punishments = YamlConfiguration.loadConfiguration(punishmentsFile);
        reportsFile = new File(getDataFolder(), "reports.yml");
        reports = YamlConfiguration.loadConfiguration(reportsFile);
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("BreezyStaff enabled with independent role and audit storage.");
    }

    @Override
    public void onDisable() {
        save(users, usersFile);
        save(audit, auditFile);
        save(punishments, punishmentsFile);
        save(reports, reportsFile);
        for (UUID uuid : vanished) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                for (Player viewer : Bukkit.getOnlinePlayers()) viewer.showPlayer(this, player);
            }
        }
    }


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player joining = event.getPlayer();
        updateTabName(joining);
        for (UUID uuid : vanished) {
            Player hidden = Bukkit.getPlayer(uuid);
            if (hidden != null && !hasStaffPermission(joining.getUniqueId(), "staff.vanish")) {
                joining.hidePlayer(this, hidden);
            }
        }
    }

    @EventHandler
    public void onPlayerLogin(PlayerLoginEvent event) {
        String root = "bans." + event.getPlayer().getUniqueId();
        if (!punishments.contains(root)) return;
        long expires = punishments.getLong(root + ".expires", 0L);
        if (expires > 0 && expires <= System.currentTimeMillis()) {
            punishments.set(root, null);
            save(punishments, punishmentsFile);
            return;
        }
        String reason = punishments.getString(root + ".reason", "Banned from Breezy SMP");
        event.disallow(PlayerLoginEvent.Result.KICK_BANNED, "§cYou are banned from Breezy SMP.\n§7Reason: " + reason);
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        String root = "mutes." + event.getPlayer().getUniqueId();
        long expires;
        synchronized (punishments) {
            if (!punishments.contains(root)) return;
            expires = punishments.getLong(root + ".expires", 0L);
        }
        if (expires > 0 && expires <= System.currentTimeMillis()) {
            synchronized (punishments) { punishments.set(root, null); save(punishments, punishmentsFile); }
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendMessage("§cYou are muted on Breezy SMP.");
    }

    @EventHandler
    public void onFrozenMove(PlayerMoveEvent event) {
        if (!frozen.contains(event.getPlayer().getUniqueId()) || event.getTo() == null) return;
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockY() != event.getTo().getBlockY()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
            event.setTo(event.getFrom());
        }
    }

    private long parseDuration(String input) {
        if (input.equalsIgnoreCase("perm") || input.equalsIgnoreCase("permanent")) return 0L;
        if (input.length() < 2) throw new IllegalArgumentException("Invalid duration");
        long amount = Long.parseLong(input.substring(0, input.length() - 1));
        if (amount <= 0) throw new IllegalArgumentException("Invalid duration");
        long multiplier = switch (Character.toLowerCase(input.charAt(input.length() - 1))) {
            case 'm' -> 60_000L;
            case 'h' -> 3_600_000L;
            case 'd' -> 86_400_000L;
            default -> throw new IllegalArgumentException("Use m, h, d, or perm");
        };
        return System.currentTimeMillis() + Math.multiplyExact(amount, multiplier);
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
        var existing = audit.getConfigurationSection("entries");
        int next = existing == null ? 0 : existing.getKeys(false).size();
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
            case "ban" -> banCommand(sender, args);
            case "unban" -> unbanCommand(sender, args);
            case "kick" -> kickCommand(sender, args);
            case "warn" -> warnCommand(sender, args);
            case "mute" -> muteCommand(sender, args);
            case "unmute" -> unmuteCommand(sender, args);
            case "freeze" -> freezeCommand(sender, args);
            case "invsee" -> inventoryCommand(sender, args);
            case "stafftp" -> teleportCommand(sender, args);
            case "report" -> reportCommand(sender, args);
            case "reports" -> reportsCommand(sender, args);
            case "reportclose" -> reportCloseCommand(sender, args);
            default -> false;
        };
    }


    private void updateTabName(Player player) {
        String role = role(player.getUniqueId());
        String prefix = switch (role) {
            case "OWNER" -> "§4[OWNER] ";
            case "CO_OWNER" -> "§c[CO-OWNER] ";
            case "ADMIN" -> "§c[ADMIN] ";
            case "MODERATOR" -> "§2[MOD] ";
            case "HELPER" -> "§a[HELPER] ";
            default -> "§7[MEMBER] ";
        };
        player.setPlayerListName(prefix + "§f" + player.getName());
    }

    private boolean roleCommand(CommandSender sender, String[] args) {
        Player actor = sender instanceof Player player ? player : null;
        if (actor != null && !hasStaffPermission(actor.getUniqueId(), "staff.roles.manage")) {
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
        if (actor != null) {
            int actorPriority = rolePriority(role(actor.getUniqueId()));
            int targetPriority = rolePriority(role(target.getUniqueId()));
            int requestedPriority = rolePriority(requested);
            if (targetPriority >= actorPriority || requestedPriority >= actorPriority) {
                sender.sendMessage("You cannot change a role equal to or above your own.");
                return true;
            }
        }
        users.set("roles." + target.getUniqueId(), requested);
        save(users, usersFile);
        Player onlineTarget = Bukkit.getPlayer(target.getUniqueId());
        if (onlineTarget != null) updateTabName(onlineTarget);
        log(sender.getName(), "ROLE_CHANGE", target.getName() == null ? args[0] : target.getName(), requested);
        sender.sendMessage("Assigned " + requested + " to " + (target.getName() == null ? args[0] : target.getName()) + ".");
        return true;
    }

    private int rolePriority(String role) {
        return switch (role.toUpperCase()) {
            case "OWNER" -> 100;
            case "CO_OWNER" -> 90;
            case "ADMIN" -> 80;
            case "MODERATOR" -> 60;
            case "HELPER" -> 40;
            default -> 0;
        };
    }

    private boolean canModerateTarget(Player actor, UUID targetId) {
        return rolePriority(role(actor.getUniqueId())) > rolePriority(role(targetId));
    }

    private boolean denyIfProtectedTarget(Player actor, UUID targetId, String targetName) {
        if (canModerateTarget(actor, targetId)) return false;
        actor.sendMessage("§cYou cannot moderate " + targetName + " because their staff role is equal to or higher than yours.");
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


    private boolean banCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.ban")) {
            sender.sendMessage("You do not have permission to ban players.");
            return true;
        }
        if (args.length < 3) { sender.sendMessage("Usage: /ban <player> <duration|perm> <reason>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (denyIfProtectedTarget(actor, target.getUniqueId(), args[0])) return true;
        long expires;
        try { expires = parseDuration(args[1]); }
        catch (RuntimeException ex) { sender.sendMessage("Invalid duration. Use 30m, 2h, 7d, or perm."); return true; }
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        String root = "bans." + target.getUniqueId();
        punishments.set(root + ".expires", expires);
        punishments.set(root + ".reason", reason);
        punishments.set(root + ".actor", actor.getUniqueId().toString());
        save(punishments, punishmentsFile);
        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) online.kickPlayer("§cYou are banned from Breezy SMP.\n§7Reason: " + reason);
        log(actor.getName(), "BAN", args[0], reason + " | expires=" + expires);
        sender.sendMessage("Banned " + args[0] + ".");
        return true;
    }

    private boolean unbanCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.unban")) {
            sender.sendMessage("You do not have permission to unban players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /unban <player>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (denyIfProtectedTarget(actor, target.getUniqueId(), args[0])) return true;
        punishments.set("bans." + target.getUniqueId(), null);
        save(punishments, punishmentsFile);
        log(actor.getName(), "UNBAN", args[0], "");
        sender.sendMessage("Unbanned " + args[0] + ".");
        return true;
    }

    private boolean kickCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.kick")) {
            sender.sendMessage("You do not have permission to kick players."); return true;
        }
        if (args.length < 2) { sender.sendMessage("Usage: /kick <player> <reason>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (denyIfProtectedTarget(actor, target.getUniqueId(), target.getName())) return true;
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        target.kickPlayer("§cYou were kicked.\n§7Reason: " + reason);
        log(actor.getName(), "KICK", target.getName(), reason);
        sender.sendMessage("Kicked " + target.getName() + ".");
        return true;
    }

    private boolean warnCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.warn")) {
            sender.sendMessage("You do not have permission to warn players."); return true;
        }
        if (args.length < 2) { sender.sendMessage("Usage: /warn <player> <reason>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (denyIfProtectedTarget(actor, target.getUniqueId(), args[0])) return true;
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        int count = punishments.getInt("warnings." + target.getUniqueId() + ".count", 0) + 1;
        punishments.set("warnings." + target.getUniqueId() + ".count", count);
        punishments.set("warnings." + target.getUniqueId() + ".entries." + count + ".reason", reason);
        punishments.set("warnings." + target.getUniqueId() + ".entries." + count + ".actor", actor.getUniqueId().toString());
        punishments.set("warnings." + target.getUniqueId() + ".entries." + count + ".time", Instant.now().toString());
        save(punishments, punishmentsFile);
        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) online.sendMessage("§cYou have been warned: §f" + reason);
        log(actor.getName(), "WARN", args[0], reason);
        sender.sendMessage("Warned " + args[0] + ".");
        return true;
    }

    private boolean muteCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.mute")) {
            sender.sendMessage("You do not have permission to mute players."); return true;
        }
        if (args.length < 3) { sender.sendMessage("Usage: /mute <player> <duration> <reason>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (denyIfProtectedTarget(actor, target.getUniqueId(), args[0])) return true;
        long expires;
        try { expires = parseDuration(args[1]); }
        catch (RuntimeException ex) { sender.sendMessage("Use a duration like 30m, 2h, or 7d."); return true; }
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        String root = "mutes." + target.getUniqueId();
        punishments.set(root + ".expires", expires);
        punishments.set(root + ".reason", reason);
        save(punishments, punishmentsFile);
        log(actor.getName(), "MUTE", args[0], reason + " | expires=" + expires);
        sender.sendMessage("Muted " + args[0] + ".");
        return true;
    }

    private boolean unmuteCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.mute")) {
            sender.sendMessage("You do not have permission to unmute players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /unmute <player>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        punishments.set("mutes." + target.getUniqueId(), null);
        save(punishments, punishmentsFile);
        log(actor.getName(), "UNMUTE", args[0], "");
        sender.sendMessage("Unmuted " + args[0] + ".");
        return true;
    }

    private boolean freezeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.freeze")) {
            sender.sendMessage("You do not have permission to freeze players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /freeze <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (denyIfProtectedTarget(actor, target.getUniqueId(), target.getName())) return true;
        if (frozen.remove(target.getUniqueId())) {
            target.sendMessage("§aYou have been unfrozen by staff.");
            sender.sendMessage("Unfroze " + target.getName() + ".");
            log(actor.getName(), "UNFREEZE", target.getName(), "");
        } else {
            frozen.add(target.getUniqueId());
            target.sendMessage("§cYou have been frozen by staff.");
            sender.sendMessage("Froze " + target.getName() + ".");
            log(actor.getName(), "FREEZE", target.getName(), "");
        }
        return true;
    }


    private boolean inventoryCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.inventory")) {
            sender.sendMessage("You do not have permission to inspect inventories."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /invsee <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (denyIfProtectedTarget(actor, target.getUniqueId(), target.getName())) return true;
        actor.openInventory(target.getInventory());
        log(actor.getName(), "INVENTORY_INSPECT", target.getName(), "Opened player inventory");
        return true;
    }

    private boolean teleportCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.teleport")) {
            sender.sendMessage("You do not have permission to teleport to players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /stafftp <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (denyIfProtectedTarget(actor, target.getUniqueId(), target.getName())) return true;
        actor.teleport(target.getLocation());
        log(actor.getName(), "STAFF_TELEPORT", target.getName(), "Teleported to player");
        sender.sendMessage("Teleported to " + target.getName() + ".");
        return true;
    }


    private boolean reportCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player reporter)) {
            sender.sendMessage("This command can only be used in-game."); return true;
        }
        if (args.length < 2) { sender.sendMessage("Usage: /report <player> <reason>"); return true; }
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        if (reason.length() > 300) { sender.sendMessage("Keep reports under 300 characters."); return true; }
        int id = reports.getInt("next-id", 1);
        String root = "entries." + id;
        reports.set(root + ".reporter-uuid", reporter.getUniqueId().toString());
        reports.set(root + ".reporter-name", reporter.getName());
        reports.set(root + ".target-name", args[0]);
        reports.set(root + ".reason", reason);
        reports.set(root + ".status", "OPEN");
        reports.set(root + ".created", Instant.now().toString());
        reports.set("next-id", id + 1);
        save(reports, reportsFile);
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (hasStaffPermission(staff.getUniqueId(), "reports.review")) {
                staff.sendMessage("§c[Report #" + id + "] §f" + reporter.getName() + " reported " + args[0] + ": " + reason);
            }
        }
        sender.sendMessage("§aReport #" + id + " submitted to staff.");
        return true;
    }

    private boolean reportsCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player staff) || !hasStaffPermission(staff.getUniqueId(), "reports.review")) {
            sender.sendMessage("You do not have permission to view reports."); return true;
        }
        int page = 1;
        if (args.length > 0) {
            try { page = Math.max(1, Integer.parseInt(args[0])); }
            catch (NumberFormatException ex) { sender.sendMessage("Usage: /reports [page]"); return true; }
        }
        openReportsMenu(staff, page);
        return true;
    }

    private ItemStack menuItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private List<String> openReportIds() {
        List<String> ids = new ArrayList<>();
        var entries = reports.getConfigurationSection("entries");
        if (entries == null) return ids;
        for (String id : entries.getKeys(false)) {
            if ("OPEN".equalsIgnoreCase(reports.getString("entries." + id + ".status", "OPEN"))) ids.add(id);
        }
        ids.sort((left, right) -> {
            try { return Integer.compare(Integer.parseInt(right), Integer.parseInt(left)); }
            catch (NumberFormatException ex) { return left.compareTo(right); }
        });
        return ids;
    }

    private void openReportsMenu(Player staff, int page) {
        List<String> ids = openReportIds();
        int pageSize = 45;
        int maxPage = Math.max(1, (ids.size() + pageSize - 1) / pageSize);
        int safePage = Math.min(Math.max(1, page), maxPage);
        reportPages.put(staff.getUniqueId(), safePage);
        Inventory menu = Bukkit.createInventory(null, 54, "§cBreezy SMP Reports");
        int start = (safePage - 1) * pageSize;
        for (int index = start; index < Math.min(start + pageSize, ids.size()); index++) {
            String id = ids.get(index);
            String root = "entries." + id;
            String reporter = reports.getString(root + ".reporter-name", "Unknown");
            String target = reports.getString(root + ".target-name", "Unknown");
            String reason = reports.getString(root + ".reason", "No reason supplied");
            menu.setItem(index - start, menuItem(Material.PAPER, "§eReport #" + id, List.of(
                    "§7From: §f" + reporter,
                    "§7About: §f" + target,
                    "§7Reason: §f" + reason,
                    "§8Click to review"
            )));
        }
        menu.setItem(45, menuItem(Material.ARROW, "§ePrevious page", List.of("§7Page " + safePage + " of " + maxPage)));
        menu.setItem(49, menuItem(Material.BOOK, "§fOpen reports: §e" + ids.size(),
                List.of("§7Select a report to review it.")));
        menu.setItem(53, menuItem(Material.ARROW, "§eNext page", List.of("§7Page " + safePage + " of " + maxPage)));
        staff.openInventory(menu);
    }

    private void openReportDetail(Player staff, String id) {
        String root = "entries." + id;
        if (!reports.contains(root + ".status") || !"OPEN".equalsIgnoreCase(reports.getString(root + ".status"))) {
            staff.sendMessage("§cThat report is no longer open.");
            openReportsMenu(staff, 1);
            return;
        }
        Inventory menu = Bukkit.createInventory(null, 27, "§cReport #" + id);
        menu.setItem(11, menuItem(Material.BARRIER, "§cClose report", List.of(
                "§7Mark this report as reviewed.",
                "§eClick to confirm."
        )));
        menu.setItem(15, menuItem(Material.ARROW, "§eBack to reports", List.of("§7Return to the open report list.")));
        List<String> details = new ArrayList<>(List.of(
                "§7Reporter: §f" + reports.getString(root + ".reporter-name", "Unknown"),
                "§7Target: §f" + reports.getString(root + ".target-name", "Unknown"),
                "§7Reason: §f" + reports.getString(root + ".reason", ""),
                "§7Created: §f" + reports.getString(root + ".created", "Unknown"),
                "§7Target online at report: §f" + reports.getBoolean(root + ".evidence.target-online", false)
        ));
        List<String> evidence = reports.getStringList(root + ".evidence.recent-public-chat");
        details.add("§6Recent public chat evidence:");
        if (evidence.isEmpty()) details.add("§8No recent public chat captured.");
        else for (String line : evidence.stream().limit(5).toList()) {
            String safeLine = line.length() > 90 ? line.substring(0, 87) + "..." : line;
            details.add("§8" + safeLine);
        }
        menu.setItem(4, menuItem(Material.WRITTEN_BOOK, "§fReport details", details));
        staff.openInventory(menu);
    }

    private void openReportCloseConfirm(Player staff, String id) {
        Inventory menu = Bukkit.createInventory(null, 27, "§4Close #" + id + "?");
        menu.setItem(11, menuItem(Material.GREEN_WOOL, "§aConfirm close", List.of(
                "§7This marks the report as reviewed.",
                "§cThis cannot be undone from this menu."
        )));
        menu.setItem(15, menuItem(Material.RED_WOOL, "§cCancel", List.of("§7Return to report details.")));
        staff.openInventory(menu);
    }

    @EventHandler
    public void onReportMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player staff)) return;
        String title = event.getView().getTitle();
        if (!title.equals("§cBreezy SMP Reports") && !title.startsWith("§cReport #") && !title.startsWith("§4Close #")) return;
        event.setCancelled(true);
        if (!hasStaffPermission(staff.getUniqueId(), "reports.review")) {
            staff.closeInventory();
            staff.sendMessage("§cYou no longer have permission to review reports.");
            return;
        }
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        if (title.startsWith("§4Close #")) {
            String id = title.substring("§4Close #".length(), title.length() - 1);
            if (slot == 15) { openReportDetail(staff, id); return; }
            if (slot == 11) {
                String root = "entries." + id;
                if (!"OPEN".equalsIgnoreCase(reports.getString(root + ".status", "OPEN"))) {
                    staff.sendMessage("§cThat report has already been closed.");
                    openReportsMenu(staff, reportPages.getOrDefault(staff.getUniqueId(), 1));
                    return;
                }
                reports.set(root + ".status", "CLOSED");
                reports.set(root + ".closed-by", staff.getUniqueId().toString());
                reports.set(root + ".closed-at", Instant.now().toString());
                reports.set(root + ".resolution", "Reviewed through staff report menu");
                save(reports, reportsFile);
                log(staff.getName(), "REPORT_CLOSED", id, "Reviewed through staff report menu");
                String reporterUuid = reports.getString(root + ".reporter-uuid", "");
                try {
                    Player reporter = Bukkit.getPlayer(UUID.fromString(reporterUuid));
                    if (reporter != null) reporter.sendMessage("§aYour report #" + id + " was reviewed by staff.");
                } catch (IllegalArgumentException ignored) {
                    getLogger().warning("Report #" + id + " has an invalid reporter UUID.");
                }
                staff.sendMessage("§aClosed report #" + id + ".");
                openReportsMenu(staff, reportPages.getOrDefault(staff.getUniqueId(), 1));
            }
            return;
        }
        if (title.equals("§cBreezy SMP Reports")) {
            if (slot == 45) { openReportsMenu(staff, reportPages.getOrDefault(staff.getUniqueId(), 1) - 1); return; }
            if (slot == 53) { openReportsMenu(staff, reportPages.getOrDefault(staff.getUniqueId(), 1) + 1); return; }
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() != Material.PAPER || !clicked.hasItemMeta()) return;
            String name = clicked.getItemMeta().getDisplayName();
            if (!name.startsWith("§eReport #")) return;
            openReportDetail(staff, name.substring("§eReport #".length()));
            return;
        }
        String id = title.substring("§cReport #".length());
        if (slot == 15) { openReportsMenu(staff, reportPages.getOrDefault(staff.getUniqueId(), 1)); return; }
        if (slot == 11) { openReportCloseConfirm(staff, id); }
    }


    private boolean reportCloseCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player staff) || !hasStaffPermission(staff.getUniqueId(), "reports.review")) {
            sender.sendMessage("You do not have permission to close reports."); return true;
        }
        if (args.length < 1) { sender.sendMessage("Usage: /reportclose <id> [resolution]"); return true; }
        String root = "entries." + args[0];
        if (!reports.contains(root + ".status") || !"OPEN".equalsIgnoreCase(reports.getString(root + ".status"))) {
            sender.sendMessage("That report is not open."); return true;
        }
        String resolution = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "Reviewed by staff";
        reports.set(root + ".status", "CLOSED");
        reports.set(root + ".closed-by", staff.getUniqueId().toString());
        reports.set(root + ".closed-at", Instant.now().toString());
        reports.set(root + ".resolution", resolution);
        save(reports, reportsFile);
        log(staff.getName(), "REPORT_CLOSED", args[0], resolution);
        sender.sendMessage("Closed report #" + args[0] + ".");
        return true;
    }


    @EventHandler
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (hasStaffPermission(player.getUniqueId(), "server.commands.inspect")) return;
        String commandLine = event.getMessage().trim().toLowerCase();
        String first = commandLine.split("\\s+", 2)[0];
        Set<String> hidden = Set.of("/plugins", "/pl", "/bukkit:plugins", "/bukkit:pl", "/version", "/ver",
                "/about", "/bukkit:version", "/bukkit:ver", "/minecraft:plugins", "/icanhasbukkit", "/paper");
        if (hidden.contains(first)) {
            event.setCancelled(true);
            player.sendMessage("§cThat command is unavailable.");
        }
    }

    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (hasStaffPermission(event.getPlayer().getUniqueId(), "server.commands.inspect")) return;
        event.getCommands().removeIf(command -> {
            String normalized = command.toLowerCase();
            return normalized.equals("plugins") || normalized.equals("pl") || normalized.equals("bukkit:plugins") || normalized.equals("bukkit:pl")
                    || normalized.equals("version") || normalized.equals("ver") || normalized.equals("about")
                    || normalized.equals("bukkit:version") || normalized.equals("minecraft:plugins") || normalized.equals("icanhasbukkit") || normalized.equals("paper");
        });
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
