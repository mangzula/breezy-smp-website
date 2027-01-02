package net.breezysmp.staff;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
    private final Set<UUID> superVanished = new HashSet<>();
    private final java.util.Map<UUID, PermissionAttachment> coreAdminAttachments = new java.util.HashMap<>();
    private final java.util.Map<UUID, Integer> invseeSyncTasks = new java.util.HashMap<>();
    private final java.util.Map<UUID, GameMode> previousStaffModes = new java.util.HashMap<>();
    private record HybridState(GameMode previousMode, boolean allowFlight, boolean flying, boolean invulnerable) {}
    private final java.util.Map<UUID, HybridState> creativeSpecModes = new java.util.HashMap<>();
    private final Set<UUID> staffXray = new HashSet<>();
    private final java.util.Map<UUID, Set<XrayBlock>> xrayHiddenBlocks = new java.util.HashMap<>();
    private final java.util.Map<UUID, Set<XrayBlock>> creativeSpecHiddenBlocks = new java.util.HashMap<>();
    private record XrayBlock(UUID worldId, int x, int y, int z) {}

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
        for (String commandName : getDescription().getCommands().keySet()) {
            org.bukkit.command.PluginCommand registered = getCommand(commandName);
            if (registered != null) registered.setTabCompleter(this::onTabComplete);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        // Re-apply tab names after other plugins finish join-time permission setup.
        Bukkit.getScheduler().runTaskTimer(this,
                () -> Bukkit.getOnlinePlayers().forEach(this::updateTabName), 20L, 40L);
        getLogger().info("BreezyStaff enabled with independent role and audit storage.");
    }

    @Override
    public void onDisable() {
        save(users, usersFile);
        save(audit, auditFile);
        save(punishments, punishmentsFile);
        save(reports, reportsFile);
        for (int taskId : invseeSyncTasks.values()) Bukkit.getScheduler().cancelTask(taskId);
        invseeSyncTasks.clear();
        for (UUID uuid : vanished) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) for (Player viewer : Bukkit.getOnlinePlayers()) viewer.showPlayer(this, player);
        }
        for (UUID uuid : superVanished) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.removeMetadata("breezystaff-supervanish", this);
                for (Player viewer : Bukkit.getOnlinePlayers()) if (!viewer.equals(player)) viewer.showPlayer(this, player);
            }
        }
        for (UUID uuid : Set.copyOf(staffXray)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) disableXray(player);
        }
        for (UUID uuid : Set.copyOf(creativeSpecModes.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) restoreCreativeSpec(player);
        }
    }


    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player joining = event.getPlayer();
        if (superVanished.contains(joining.getUniqueId())) event.setJoinMessage(null);
        updateTabName(joining);
        Bukkit.getScheduler().runTask(this, () -> {
            if (joining.isOnline()) updateTabName(joining);
        });
        applyGrimAlerts(joining);
        applyChamberPermission(joining);
        for (UUID uuid : vanished) {
            Player hidden = Bukkit.getPlayer(uuid);
            if (hidden != null && !hasStaffPermission(joining.getUniqueId(), "staff.vanish")) joining.hidePlayer(this, hidden);
        }
        for (UUID uuid : superVanished) {
            Player hidden = Bukkit.getPlayer(uuid);
            if (hidden != null && !hidden.equals(joining)) joining.hidePlayer(this, hidden);
        }
        if (superVanished.contains(joining.getUniqueId())) {
            joining.setMetadata("breezystaff-supervanish", new org.bukkit.metadata.FixedMetadataValue(this, true));
            for (Player viewer : Bukkit.getOnlinePlayers()) if (!viewer.equals(joining)) viewer.hidePlayer(this, joining);
        }
    }

    private void applyChamberPermission(Player player) {
        PermissionAttachment previous = coreAdminAttachments.remove(player.getUniqueId());
        if (previous != null) player.removeAttachment(previous);
        String currentRole = role(player.getUniqueId());
        boolean allowed = Set.of("ADMIN", "SR_MOD", "MOD", "MODERATOR", "JR_MOD").contains(currentRole);
        if (allowed) {
            PermissionAttachment attachment = player.addAttachment(this);
            attachment.setPermission("breezycore.chamber", true);
            coreAdminAttachments.put(player.getUniqueId(), attachment);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (superVanished.contains(player.getUniqueId())) event.setQuitMessage(null);
        disableXray(player);
        restoreCreativeSpecBlocks(player);
        creativeSpecModes.remove(player.getUniqueId());
        player.setNoPhysics(false);
        previousStaffModes.remove(player.getUniqueId());
        staffMode.remove(player.getUniqueId());
        PermissionAttachment attachment = coreAdminAttachments.remove(player.getUniqueId());
        if (attachment != null) player.removeAttachment(attachment);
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
        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOp()) return true;
        String role = role(uuid);
        if (role.equals("OWNER") || role.equals("CO_OWNER")) return true;
        // Mod and Jr Mod can both vanish, including on servers retaining an older config.
        if ((role.equals("MOD") || role.equals("MODERATOR") || role.equals("JR_MOD")) && permission.equals("staff.vanish")) return true;
        if (getConfig().getStringList("roles." + role + ".permissions").contains("*")
                || getConfig().getStringList("roles." + role + ".permissions").contains(permission)) return true;
        // Built-in staff tool grants also apply to existing installs whose config.yml has not been refreshed.
        return switch (role) {
            case "MODERATOR", "MOD" -> Set.of("staff.vanish", "moderation.ban", "moderation.teleport", "staff.gamemode", "grim.alerts").contains(permission);
            case "JR_MOD" -> Set.of("staff.vanish", "moderation.ban", "staff.gamemode", "grim.alerts").contains(permission);
            case "SR_MOD" -> Set.of("staff.gamemode", "grim.alerts").contains(permission);
            default -> false;
        };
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

    public java.util.List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase(java.util.Locale.ROOT);
        if (sender instanceof Player player && !showStaffCommand(player, cmd)) return java.util.List.of();
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(java.util.Locale.ROOT);
        java.util.List<String> choices = new java.util.ArrayList<>();
        java.util.function.Consumer<String> addPlayers = ignored -> Bukkit.getOnlinePlayers().forEach(p -> choices.add(p.getName()));
        if (args.length == 1) {
            switch (cmd) {
                case "staff" -> {
                    if (sender instanceof Player p && isSeniorStaff(p.getUniqueId()))
                        choices.addAll(List.of("spec", "creative", "survival"));
                    if (sender instanceof Player p && isAdminTier(p.getUniqueId())) choices.add("xray");
                }
                case "punish", "staffrole", "staffhistory", "warns", "staffnotes", "alts", "ecsee", "echestsee", "ecs",
                     "ban", "unban", "kick", "warn", "mute", "unmute", "freeze", "invsee", "is", "stafftp", "report" -> addPlayers.accept("");
                case "stafflogs", "staffstats" -> addPlayers.accept("");
                case "reportclose" -> {
                    org.bukkit.configuration.ConfigurationSection entries = reports.getConfigurationSection("entries");
                    if (entries != null) for (String id : entries.getKeys(false))
                        if ("OPEN".equalsIgnoreCase(reports.getString("entries." + id + ".status", "OPEN"))) choices.add(id);
                }
                default -> { }
            }
        } else if (args.length == 2) {
            switch (cmd) {
                case "staffrole" -> {
                    org.bukkit.configuration.ConfigurationSection roles = getConfig().getConfigurationSection("roles");
                    if (roles != null) choices.addAll(roles.getKeys(false));
                    if (choices.isEmpty()) choices.addAll(java.util.List.of("OWNER", "CO_OWNER", "ADMIN", "SR_MOD", "MOD", "JR_MOD", "HELPER", "MEMBER"));
                }
                case "ban" -> choices.addAll(java.util.List.of("30m", "1h", "6h", "1d", "7d", "perm"));
                case "mute" -> choices.addAll(java.util.List.of("10m", "30m", "1h", "6h", "1d"));
                case "alts" -> { if (!args[0].isBlank()) choices.add("link"); }
                case "staffnotes", "reportclose", "announce", "staffchat", "sc", "kick", "warn", "report" -> { }
                default -> { }
            }
            if (cmd.equals("stafflogs") || cmd.equals("staffstats")) addPlayers.accept("");
        } else if (args.length == 3) {
            if (cmd.equals("alts") && args[1].equalsIgnoreCase("link")) addPlayers.accept("");
        }
        return choices.stream().filter(v -> v.toLowerCase(java.util.Locale.ROOT).startsWith(prefix))
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }


    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase()) {
            case "staff" -> staffRootCommand(sender, args);
            case "creativespec" -> creativeSpecCommand(sender);
            case "staffmode", "staffpanel", "punish", "stafflist", "staffstats", "stafflogs", "alts", "staffnotes", "ecsee" -> toolsCommand(sender, command.getName().toLowerCase(), args);
            case "staffrole" -> roleCommand(sender, args);
            case "staffhistory" -> historyCommand(sender, args);
            case "warns" -> warnsCommand(sender, args);
            case "staffchat" -> staffChat(sender, args);
            case "announce" -> announceCommand(sender, args);
            case "vanish" -> vanish(sender);
            case "supervanish" -> superVanish(sender);
            case "ban" -> banCommand(sender, args);
            case "unban" -> unbanCommand(sender, args);
            case "kick" -> kickCommand(sender, args);
            case "warn" -> warnCommand(sender, args);
            case "mute" -> muteCommand(sender, args);
            case "unmute" -> unmuteCommand(sender, args);
            case "freeze" -> freezeCommand(sender, args);
            case "verify" -> verifyCommand(sender, args);
            case "invsee" -> inventoryCommand(sender, args);
            case "stafftp" -> teleportCommand(sender, args);
            case "staffspec" -> staffGameMode(sender, GameMode.SPECTATOR);
            case "staffcreative" -> staffGameMode(sender, GameMode.CREATIVE);
            case "staffsurvival" -> staffGameMode(sender, GameMode.SURVIVAL);
            case "report" -> reportCommand(sender, args);
            case "reports" -> reportsCommand(sender);
            case "reportclose" -> reportCloseCommand(sender, args);
            default -> false;
        };
    }


    private boolean historyCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p) || !hasStaffPermission(p.getUniqueId(), "reports.review")) {
            sender.sendMessage("§cNo permission."); return true;
        }
        if (args.length != 1) { sender.sendMessage("§eUsage: /staffhistory <player>"); return true; }
        var entries = audit.getConfigurationSection("entries");
        int count = 0;
        if (entries != null) {
            var keys = new java.util.ArrayList<>(entries.getKeys(false));
            keys.sort((a,b) -> { try { return Integer.compare(Integer.parseInt(b), Integer.parseInt(a)); } catch (NumberFormatException ex) { return b.compareTo(a); } });
            for (String key : keys) {
                String root = "entries." + key;
                if (!args[0].equalsIgnoreCase(audit.getString(root + ".target", ""))) continue;
                sender.sendMessage("§e" + audit.getString(root + ".action") + " §7by " + audit.getString(root + ".actor") + " — " + audit.getString(root + ".details", ""));
                if (++count >= 15) break;
            }
        }
        if (count == 0) sender.sendMessage("§7No matching staff actions.");
        return true;
    }
    private boolean warnsCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p) || !hasStaffPermission(p.getUniqueId(), "moderation.warn")) {
            sender.sendMessage("§cNo permission."); return true;
        }
        if (args.length != 1) { sender.sendMessage("§eUsage: /warns <player>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        String root = "warnings." + target.getUniqueId();
        int count = punishments.getInt(root + ".count", 0);
        sender.sendMessage("§eWarnings for " + args[0] + ": " + count);
        for (int i = 1; i <= count; i++) {
            String entry = root + ".entries." + i;
            sender.sendMessage("§7#" + i + " §f" + punishments.getString(entry + ".reason", "Unknown") + " §8" + punishments.getString(entry + ".time", ""));
        }
        return true;
    }

    private static final class EnderChestView implements org.bukkit.inventory.InventoryHolder {
        final UUID targetId;
        EnderChestView(UUID targetId) { this.targetId = targetId; }
        @Override public org.bukkit.inventory.Inventory getInventory() { return null; }
    }

    private final Set<UUID> staffMode = new HashSet<>();
    private static final class StaffMenu implements org.bukkit.inventory.InventoryHolder {
        final String target;
        final boolean punish;
        StaffMenu(String target, boolean punish) { this.target=target; this.punish=punish; }
        public org.bukkit.inventory.Inventory getInventory() { return null; }
    }
    private org.bukkit.inventory.ItemStack icon(org.bukkit.Material material, String name) {
        var item = new org.bukkit.inventory.ItemStack(material);
        var meta = item.getItemMeta(); meta.setDisplayName(name); item.setItemMeta(meta); return item;
    }
    private void panel(Player p, String target, boolean punish) {
        var inv = Bukkit.createInventory(new StaffMenu(target,punish), 27, punish ? "§8Punish: "+target : "§8Breezy Staff");
        if (punish) {
            inv.setItem(10,icon(org.bukkit.Material.PAPER,"§eWarn (command)"));
            inv.setItem(13,icon(org.bukkit.Material.IRON_DOOR,"§cKick (command)"));
            inv.setItem(16,icon(org.bukkit.Material.BARRIER,"§cBan (command)"));
        } else {
            inv.setItem(10,icon(org.bukkit.Material.COMPASS,"§eToggle staff mode"));
            inv.setItem(12,icon(org.bukkit.Material.PLAYER_HEAD,"§eOnline staff"));
            inv.setItem(14,icon(org.bukkit.Material.BOOK,"§eStaff activity"));
            inv.setItem(16,icon(org.bukkit.Material.PAPER,"§eRecent staff logs"));
        }
        p.openInventory(inv);
    }
    private void sendStaffCommandDirectory(Player player) {
        player.sendMessage("§8§m--------------------------------");
        player.sendMessage("§c§lBREEZY STAFF §7» §fYour available commands");
        player.sendMessage("§7Only commands allowed by your staff role are listed.");
        sendStaffCommandGroup(player, "STAFF", new String[][]{
                {"/staff", "Toggle combined staff mode (Creative by default)", "staff.gamemode"},
                {"/staff spec", "Switch staff mode to Spectator", "staff.gamemode"},
                {"/staff creative", "Switch staff mode to Creative", "staff.gamemode"},
                {"/staff xray", "Reveal nearby ores while in staff Spectator mode (Admin+)", "staff.xray"},
                {"/staffpanel", "Open the staff tools menu", "staff.chat"},
                {"/stafflist", "List online staff", "staff.chat"},
                {"/staffchat <message>", "Send a private staff message", "staff.chat"},
                {"/vanish", "Toggle staff vanish", "staff.vanish"},
                {"/supervanish", "Hide completely from players and player lists", "staff.supervanish"},
                {"/announce <message>", "Broadcast a server announcement", "staff.announce"}
        });
        sendStaffCommandGroup(player, "MODERATION", new String[][]{
                {"/punish <player>", "Open punishment shortcuts", "staff.chat"},
                {"/warn <player> <reason>", "Issue a warning", "moderation.warn"},
                {"/warns <player>", "View a player's warnings", "moderation.warn"},
                {"/kick <player> <reason>", "Kick a player", "moderation.kick"},
                {"/ban <player> <duration|perm> <reason>", "Ban a player", "moderation.ban"},
                {"/unban <player>", "Remove a ban", "moderation.unban"},
                {"/mute <player> <duration> <reason>", "Mute a player", "moderation.mute"},
                {"/unmute <player>", "Remove a mute", "moderation.mute"},
                {"/freeze <player>", "Freeze or unfreeze a player", "moderation.freeze"}
        });
        sendStaffCommandGroup(player, "PLAYER TOOLS", new String[][]{
                {"/invsee <player>", "Inspect a player's inventory", "moderation.inventory"},
                {"/ecsee <player>", "Inspect a player's Ender Chest", "moderation.inventory"},
                {"/stafftp <player>", "Teleport to a player", "moderation.teleport"},
                {"/staffspec", "Enter staff spectator mode", "staff.gamemode"},
                {"/staffcreative", "Enter staff creative mode", "staff.gamemode"},
                {"/staffsurvival", "Return to survival mode", "staff.gamemode"}
        });
        sendStaffCommandGroup(player, "REPORTS & HISTORY", new String[][]{
                {"/reports", "View open player reports", "reports.review"},
                {"/reportclose <id> [resolution]", "Close a reviewed report", "reports.review"},
                {"/staffhistory <player>", "View actions against a player", "reports.review"},
                {"/staffnotes <player> [note]", "View or add private staff notes", "reports.review"}
        });
        sendStaffCommandGroup(player, "STAFF MANAGEMENT", new String[][]{
                {"/stafflogs [staff]", "View recent staff actions", "reports.review"},
                {"/staffstats [staff]", "Count staff actions", "reports.review"},
                {"/alts <player> [link <other>]", "Review manually linked accounts", "reports.review"},
                {"/staffrole <player> <role>", "Change a staff role", "staff.roles.manage"}
        });
        player.sendMessage("§8§m--------------------------------");
        player.sendMessage("§7Use §f/staffpanel §7for the staff menu.");
    }

    private void sendStaffCommandGroup(Player player, String title, String[][] commands) {
        java.util.List<String> available = new java.util.ArrayList<>();
        for (String[] command : commands) {
            String name = command[0].substring(1).split(" ", 2)[0];
            boolean allowed = hasStaffPermission(player.getUniqueId(), command[2]);
            if (name.equals("staffpanel") || name.equals("punish") || name.equals("stafflogs")
                    || name.equals("staffstats") || name.equals("alts")) {
                allowed = allowed && rolePriority(role(player.getUniqueId())) >= 60;
            }
            if (name.equals("staffpanel") && !hasStaffPermission(player.getUniqueId(), "staff.chat")) allowed = false;
            if (name.equals("punish") && !hasStaffPermission(player.getUniqueId(), "staff.chat")) allowed = false;
            if (allowed) available.add("§e" + command[0] + " §8— §7" + command[1]);
        }
        if (available.isEmpty()) return;
        player.sendMessage("§6§l" + title);
        for (String line : available) player.sendMessage(line);
    }

    private boolean toolsCommand(CommandSender sender, String cmd, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("§cThis command can only be used in-game."); return true;
        }
        String requiredPermission = cmd.equals("ecsee") ? "moderation.inventory" : "staff.chat";
        if (!hasStaffPermission(p.getUniqueId(), requiredPermission)) {
            sender.sendMessage("§cNo permission."); return true;
        }
        UUID id=p.getUniqueId();
        if (!p.isOp() && (cmd.equals("staffpanel") || cmd.equals("punish") || cmd.equals("stafflogs") || cmd.equals("staffstats") || cmd.equals("alts")) && rolePriority(role(id)) < 60) {
            p.sendMessage("§cNo permission."); return true;
        }
        switch(cmd) {
            case "staffmode" -> {
                staffRootCommand(p, new String[0]);
                sendStaffCommandDirectory(p);
            }
            case "staffpanel" -> panel(p,"",false);
            case "punish" -> {
                if(args.length!=1) { p.sendMessage("§e/punish <player>"); return true; }
                panel(p,args[0],true);
                p.sendMessage("§7Use /warn, /kick or /ban with a reason to complete punishment.");
            }
            case "stafflist" -> {
                p.sendMessage("§6Online staff:");
                for(Player q:Bukkit.getOnlinePlayers()) if(!q.hasMetadata("breezystaff-supervanish") && hasStaffPermission(q.getUniqueId(),"staff.chat"))
                    p.sendMessage("§e"+q.getName()+" §7"+role(q.getUniqueId()));
            }
            case "staffstats", "stafflogs" -> {
                if(!hasStaffPermission(id,"reports.review")) { p.sendMessage("§cNo permission."); return true; }
                var entries=audit.getConfigurationSection("entries");
                int count=0;
                if(entries!=null) {
                    var keys=new java.util.ArrayList<>(entries.getKeys(false));
                    keys.sort((a,b)->{try{return Integer.compare(Integer.parseInt(b),Integer.parseInt(a));}catch(Exception ex){return b.compareTo(a);}});
                    for(String key:keys) {
                        String root="entries."+key, actor=audit.getString(root+".actor","");
                        if(args.length>0 && !actor.equalsIgnoreCase(args[0])) continue;
                        count++;
                        if(cmd.equals("stafflogs") && count<=15) p.sendMessage("§e"+actor+" §7"+audit.getString(root+".action")+" "+audit.getString(root+".target",""));
                    }
                }
                p.sendMessage("§eMatching staff actions: §f"+count);
            }
            case "staffnotes" -> {
                if(!hasStaffPermission(id,"reports.review")) { p.sendMessage("§cNo permission."); return true; }
                if(args.length<1) { p.sendMessage("§e/staffnotes <player> [note]"); return true; }
                String key="notes."+Bukkit.getOfflinePlayer(args[0]).getUniqueId();
                if(args.length>1) {
                    int n=users.getInt(key+".count",0)+1;
                    users.set(key+".count",n); users.set(key+".entries."+n,p.getName()+": "+String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length)));
                    save(users,usersFile); log(p.getName(),"NOTE",args[0],"Added staff note");
                }
                int n=users.getInt(key+".count",0);
                p.sendMessage("§eStaff notes for "+args[0]+":");
                for(int i=1;i<=n;i++) p.sendMessage("§7"+users.getString(key+".entries."+i,""));
            }
            case "alts" -> {
                if(!hasStaffPermission(id,"reports.review")) { p.sendMessage("§cNo permission."); return true; }
                if(args.length<1) { p.sendMessage("§e/alts <player> [link <other-player>]"); return true; }
                String key="account-links."+Bukkit.getOfflinePlayer(args[0]).getUniqueId();
                if(args.length==3 && args[1].equalsIgnoreCase("link")) {
                    String other=Bukkit.getOfflinePlayer(args[2]).getUniqueId().toString();
                    var links=new java.util.ArrayList<>(users.getStringList(key));
                    if(!links.contains(other)) links.add(other);
                    users.set(key,links); save(users,usersFile);
                    log(p.getName(),"ACCOUNT_LINK",args[0],"Manually linked "+args[2]);
                }
                p.sendMessage("§eManually linked accounts for "+args[0]+":");
                for(String link:users.getStringList(key)) {
                    try { p.sendMessage("§7"+Bukkit.getOfflinePlayer(UUID.fromString(link)).getName()); }
                    catch(IllegalArgumentException ignored) {}
                }
                p.sendMessage("§7Links are staff-entered, not automatically verified.");
            }
            case "ecsee" -> {
                if(!hasStaffPermission(id,"moderation.inventory")) { p.sendMessage("§cNo permission."); return true; }
                if(args.length!=1) { p.sendMessage("§e/ecsee <player>"); return true; }
                Player target=Bukkit.getPlayerExact(args[0]);
                if(target==null) { p.sendMessage("§cPlayer must be online."); return true; }
                org.bukkit.plugin.Plugin core = Bukkit.getPluginManager().getPlugin("BreezyCore");
                if (core == null || !core.isEnabled()) {
                    p.sendMessage("§cBreezyCore is unavailable; cannot read the expanded Ender Chest.");
                    return true;
                }
                File enderChestFile = new File(core.getDataFolder(), "enderchests.yml");
                YamlConfiguration enderChestData = YamlConfiguration.loadConfiguration(enderChestFile);
                String root = "players." + target.getUniqueId() + ".slots.";
                org.bukkit.inventory.Inventory view = Bukkit.createInventory(
                        new EnderChestView(target.getUniqueId()), 36, "§8Ender Chest: §f" + target.getName());
                int occupied = 0;
                for (int slot = 0; slot < 36; slot++) {
                    org.bukkit.inventory.ItemStack item = enderChestData.getItemStack(root + slot);
                    if (item != null && !item.getType().isAir()) {
                        view.setItem(slot, item.clone());
                        occupied++;
                    }
                }
                p.openInventory(view);
                p.sendMessage("§7Showing §f" + occupied + "§7 occupied Ender Chest slots for §f" + target.getName() + "§7.");
                log(p.getName(),"ENDERCHEST_INSPECT",target.getName(),"Opened read-only BreezyCore Ender Chest; occupied slots=" + occupied);
            }
        }
        return true;
    }
    @EventHandler public void staffMenuClick(org.bukkit.event.inventory.InventoryClickEvent e) {
        if(!(e.getInventory().getHolder() instanceof StaffMenu h)) return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p) || !hasStaffPermission(p.getUniqueId(),"staff.chat")) return;
        int slot=e.getRawSlot();
        if(h.punish) {
            String cmd=switch(slot){case 10 -> "warn"; case 13 -> "kick"; case 16 -> "ban"; default -> "";};
            if(!cmd.isEmpty()) { p.closeInventory(); p.sendMessage("§eUse /"+cmd+" "+h.target+(cmd.equals("ban")?" <duration|perm>":"")+" <reason>"); }
        } else {
            String cmd=switch(slot){case 10 -> "staffmode"; case 12 -> "stafflist"; case 14 -> "staffstats"; case 16 -> "stafflogs"; default -> "";};
            if(!cmd.isEmpty()) { p.closeInventory(); toolsCommand(p,cmd,new String[0]); }
        }
    }
    @EventHandler public void staffMenuDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if(e.getInventory().getHolder() instanceof StaffMenu) e.setCancelled(true);
    }
    @EventHandler public void enderChestViewClick(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof EnderChestView) e.setCancelled(true);
    }
    @EventHandler public void enderChestViewDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof EnderChestView) e.setCancelled(true);
    }
    private void updateTabName(Player player) {
        String staffRole = role(player.getUniqueId());
        String rank = staffRole;
        if (staffRole.equals("MEMBER")) {
            if (player.hasPermission("breezy.rank.storm")) rank = "STORM";
            else if (player.hasPermission("breezy.rank.gust")) rank = "GUST";
            else if (player.hasPermission("breezy.rank.breeze")) rank = "BREEZE";
        }
        String prefix = switch (rank) {
            case "OWNER" -> "§4[OWNER] ";
            case "CO_OWNER" -> "§c[CO-OWNER] ";
            case "ADMIN" -> "§d[ADMIN] ";
            case "SR_MOD" -> "§6[SR MOD] ";
            case "JR_MOD" -> "§a[JR MOD] ";
            case "MOD", "MODERATOR" -> "§2[MOD] ";
            case "HELPER" -> "§a[HELPER] ";
            case "STORM" -> "§5[STORM] ";
            case "GUST" -> "§b[GUST] ";
            case "BREEZE" -> "§3[BREEZE] ";
            default -> "§7[MEMBER] ";
        };
        // Keep the tab list and chat name untouched. The rank belongs above the
        // player's head, so apply it as a scoreboard-team prefix on every viewer's board.
        player.setPlayerListName(player.getName());
        player.setDisplayName(player.getName());
        String nameTagPrefix = prefix.replace("[", "").replace("] ", " §8┃ ") + "§f";
        String teamName = "btag" + player.getUniqueId().toString().replace("-", "").substring(0, 12);
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            org.bukkit.scoreboard.Scoreboard board = viewer.getScoreboard();
            org.bukkit.scoreboard.Team nameTagTeam = board.getTeam(teamName);
            if (nameTagTeam == null) nameTagTeam = board.registerNewTeam(teamName);
            nameTagTeam.setPrefix(nameTagPrefix);
            nameTagTeam.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                    org.bukkit.scoreboard.Team.OptionStatus.ALWAYS);
            nameTagTeam.addEntry(player.getName());
        }
    }

    private boolean roleCommand(CommandSender sender, String[] args) {
        Player actor = sender instanceof Player player ? player : null;
        if (actor != null && !hasStaffPermission(actor.getUniqueId(), "staff.roles.manage")) {
            sender.sendMessage("You do not have permission to manage staff roles.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /staffrole <player> <OWNER|CO_OWNER|ADMIN|SR_MOD|MOD|JR_MOD|HELPER|MEMBER>");
            return true;
        }
        String requested = args[1].toUpperCase();
        if (!getConfig().isConfigurationSection("roles." + requested)) {
            sender.sendMessage("Unknown role.");
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (actor != null && !actor.isOp()) {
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
        if (onlineTarget != null) { updateTabName(onlineTarget); applyGrimAlerts(onlineTarget); }
        log(sender.getName(), "ROLE_CHANGE", target.getName() == null ? args[0] : target.getName(), requested);
        sender.sendMessage("Assigned " + requested + " to " + (target.getName() == null ? args[0] : target.getName()) + ".");
        return true;
    }

    private int rolePriority(String role) {
        return switch (role.toUpperCase()) {
            case "OWNER" -> 100;
            case "CO_OWNER" -> 90;
            case "ADMIN" -> 80;
            case "SR_MOD" -> 70;
            case "JR_MOD" -> 60;
            case "MOD", "MODERATOR" -> 50;
            case "HELPER" -> 40;
            default -> 0;
        };
    }

    private boolean announceCommand(CommandSender sender, String[] args) {
        if (sender instanceof Player p && !hasStaffPermission(p.getUniqueId(), "staff.announce")) {
            sender.sendMessage("§cNo permission.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage("§eUsage: /announce <message>");
            return true;
        }
        String message = String.join(" ", args);
        String formatted = "§8[§6§lBREEZY§8] §e" + message;
        Bukkit.broadcastMessage(formatted);
        if (!(sender instanceof Player)) sender.sendMessage("§aAnnouncement sent.");
        log(sender.getName(), "ANNOUNCE", "SERVER", message);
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
        int actorPriority = rolePriority(role(actor.getUniqueId()));
        boolean tempBanOnly = !actor.isOp() && (actorPriority == 50 || actorPriority == 60);
        if (tempBanOnly && (args[1].equalsIgnoreCase("perm") || args[1].equalsIgnoreCase("permanent"))) {
            sender.sendMessage("§cMods and Jr Mods can only issue temporary bans (maximum 7 days).");
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        long expires;
        try { expires = parseDuration(args[1]); }
        catch (RuntimeException ex) { sender.sendMessage("Invalid duration. Use 30m, 2h, 7d, or perm."); return true; }
        if (tempBanOnly && expires - System.currentTimeMillis() > 7L * 24 * 60 * 60 * 1000) {
            sender.sendMessage("§cMods and Jr Mods can ban for a maximum of 7 days.");
            return true;
        }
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

    private boolean verifyCommand(CommandSender sender, String[] args) {
        if(!(sender instanceof Player p) || !frozen.contains(p.getUniqueId())) return true;
        if(args.length!=1) { p.sendMessage("§e/verify <code>"); return true; }
        String code=verificationCodes.get(p.getUniqueId());
        if(code==null || !code.equalsIgnoreCase(args[0])) { p.sendMessage("§cIncorrect verification code."); return true; }
        verificationCodes.remove(p.getUniqueId());
        p.sendMessage("§aVerification submitted. Wait for staff.");
        for(Player q:Bukkit.getOnlinePlayers()) if(hasStaffPermission(q.getUniqueId(),"staff.chat"))
            q.sendMessage("§e"+p.getName()+" completed freeze verification.");
        log(p.getName(),"VERIFY",p.getName(),"Code accepted"); return true;
    }
    private final java.util.Map<UUID,String> verificationCodes=new java.util.HashMap<>();
    private boolean freezeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.freeze")) {
            sender.sendMessage("You do not have permission to freeze players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /freeze <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (frozen.remove(target.getUniqueId())) {
            verificationCodes.remove(target.getUniqueId());
            target.sendMessage("§aYou have been unfrozen by staff.");
            sender.sendMessage("Unfroze " + target.getName() + ".");
            log(actor.getName(), "UNFREEZE", target.getName(), "");
        } else {
            frozen.add(target.getUniqueId());
            String code=String.valueOf(java.util.concurrent.ThreadLocalRandom.current().nextInt(100000,1000000));
            verificationCodes.put(target.getUniqueId(),code);
            target.sendMessage("§eTo verify, type /verify "+code);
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
        Integer previousTask = invseeSyncTasks.remove(actor.getUniqueId());
        if (previousTask != null) Bukkit.getScheduler().cancelTask(previousTask);
        actor.openInventory(target.getInventory());
        int taskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(this, () -> {
            if (!actor.isOnline() || !target.isOnline()
                    || actor.getOpenInventory().getTopInventory() != target.getInventory()) {
                Integer running = invseeSyncTasks.remove(actor.getUniqueId());
                if (running != null) Bukkit.getScheduler().cancelTask(running);
                return;
            }
            // Refresh both clients so staff see live changes and the target sees staff edits immediately.
            actor.updateInventory();
            target.updateInventory();
        }, 1L, 2L);
        invseeSyncTasks.put(actor.getUniqueId(), taskId);
        log(actor.getName(), "INVENTORY_INSPECT", target.getName(), "Opened live editable player inventory");
        return true;
    }

    @EventHandler
    public void onInvseeClose(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player actor)) return;
        Integer taskId = invseeSyncTasks.remove(actor.getUniqueId());
        if (taskId != null) Bukkit.getScheduler().cancelTask(taskId);
    }


    private void applyGrimAlerts(Player player) {
        player.addAttachment(this, "grim.alerts", hasStaffPermission(player.getUniqueId(), "grim.alerts"));
        UUID id = player.getUniqueId();
        PermissionAttachment previous = coreAdminAttachments.remove(id);
        if (previous != null) player.removeAttachment(previous);
        if (rolePriority(role(id)) >= 80) {
            coreAdminAttachments.put(id, player.addAttachment(this, "breezycore.admin", true));
        }
    }

    private boolean staffGameMode(CommandSender sender, GameMode mode) {
        if (!(sender instanceof Player player) || !isSeniorStaff(player.getUniqueId())) {
            sender.sendMessage("§cYou do not have permission to use staff gamemode tools.");
            return true;
        }
        UUID id = player.getUniqueId();
        if (mode == GameMode.SURVIVAL) {
            disableXray(player);
            if (creativeSpecModes.containsKey(id)) {
                restoreCreativeSpec(player);
            } else {
                staffMode.remove(id);
                GameMode previous = previousStaffModes.remove(id);
                player.setGameMode(previous == null ? GameMode.SURVIVAL : previous);
                // Never leave staff invulnerability enabled after exiting staff mode.
                player.setInvulnerable(false);
                player.setNoPhysics(false);
            }
            player.sendMessage("§aStaff mode disabled.");
        } else {
            previousStaffModes.putIfAbsent(id, player.getGameMode());
            staffMode.add(id);
            if (mode != GameMode.SPECTATOR) disableXray(player);
            player.setGameMode(mode);
            player.sendMessage(mode == GameMode.SPECTATOR
                    ? "§aStaff mode: Spectator. Use /staff creative to switch to Creative."
                    : "§aStaff mode: Creative. Use /staff spec to switch to Spectator.");
        }
        log(player.getName(), "STAFF_GAMEMODE", player.getName(), mode.name());
        return true;
    }

    private boolean creativeSpecCommand(CommandSender sender) {
        if (!(sender instanceof Player player) || !isSeniorStaff(player.getUniqueId())) {
            sender.sendMessage("§cYou do not have permission to use Creative/Spectator hybrid mode.");
            return true;
        }
        UUID id = player.getUniqueId();
        if (creativeSpecModes.containsKey(id)) {
            restoreCreativeSpec(player);
            player.sendMessage("§cCreative/Spectator hybrid mode disabled.");
            log(player.getName(), "CREATIVESPEC", player.getName(), "OFF");
            return true;
        }

        creativeSpecModes.put(id, new HybridState(
                player.getGameMode(), player.getAllowFlight(), player.isFlying(), player.isInvulnerable()));
        previousStaffModes.putIfAbsent(id, player.getGameMode());
        staffMode.add(id);
        disableXray(player);
        player.setGameMode(GameMode.CREATIVE);
        player.setInvulnerable(true);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setNoPhysics(true);
        refreshCreativeSpecBlocks(player);
        player.sendMessage("§aCreative/Spectator hybrid enabled: free spectator movement, Creative inventory, and block building.");
        log(player.getName(), "CREATIVESPEC", player.getName(), "ON");
        return true;
    }

    private void restoreCreativeSpec(Player player) {
        UUID id = player.getUniqueId();
        HybridState state = creativeSpecModes.remove(id);
        restoreCreativeSpecBlocks(player);
        player.setNoPhysics(false);
        if (state != null) {
            player.setGameMode(state.previousMode());
            player.setInvulnerable(state.invulnerable());
            player.setAllowFlight(state.allowFlight());
            if (state.allowFlight()) player.setFlying(state.flying());
            else player.setFlying(false);
        }
        staffMode.remove(id);
        previousStaffModes.remove(id);
    }

    @EventHandler
    public void onCreativeSpecMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!creativeSpecModes.containsKey(player.getUniqueId()) || event.getTo() == null) return;
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockY() != event.getTo().getBlockY()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()
                || !event.getFrom().getWorld().equals(event.getTo().getWorld())) {
            refreshCreativeSpecBlocks(player);
        }
    }

    private void refreshCreativeSpecBlocks(Player player) {
        UUID id = player.getUniqueId();
        Set<XrayBlock> previous = creativeSpecHiddenBlocks.getOrDefault(id, Set.of());
        Set<XrayBlock> current = new HashSet<>();
        World world = player.getWorld();
        Location center = player.getLocation();
        int cx = center.getBlockX(), cy = center.getBlockY(), cz = center.getBlockZ();
        // Hide nearby collision blocks only on this player's client. The server remains authoritative,
        // while the small moving air bubble lets the Creative client move through solid terrain.
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int y = Math.max(world.getMinHeight(), cy - 2); y <= Math.min(world.getMaxHeight() - 1, cy + 2); y++) {
                for (int z = cz - 2; z <= cz + 2; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.getType().isSolid()) continue;
                    XrayBlock key = new XrayBlock(world.getUID(), x, y, z);
                    current.add(key);
                    if (!previous.contains(key)) player.sendBlockChange(block.getLocation(), Bukkit.createBlockData(Material.AIR));
                }
            }
        }
        for (XrayBlock old : previous) {
            if (current.contains(old)) continue;
            World oldWorld = Bukkit.getWorld(old.worldId());
            if (oldWorld != null && oldWorld.isChunkLoaded(old.x() >> 4, old.z() >> 4)) {
                Block block = oldWorld.getBlockAt(old.x(), old.y(), old.z());
                player.sendBlockChange(block.getLocation(), block.getBlockData());
            }
        }
        creativeSpecHiddenBlocks.put(id, current);
    }

    private void restoreCreativeSpecBlocks(Player player) {
        Set<XrayBlock> previous = creativeSpecHiddenBlocks.remove(player.getUniqueId());
        if (previous == null) return;
        for (XrayBlock old : previous) {
            World oldWorld = Bukkit.getWorld(old.worldId());
            if (oldWorld != null && oldWorld.isChunkLoaded(old.x() >> 4, old.z() >> 4)) {
                Block block = oldWorld.getBlockAt(old.x(), old.y(), old.z());
                player.sendBlockChange(block.getLocation(), block.getBlockData());
            }
        }
    }

    private boolean staffRootCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player) || !isSeniorStaff(player.getUniqueId())) {
            sender.sendMessage("§cYou do not have permission to use staff mode.");
            return true;
        }
        UUID id = player.getUniqueId();
        if (args.length == 0) {
            if (staffMode.contains(id)) return staffGameMode(sender, GameMode.SURVIVAL);
            previousStaffModes.putIfAbsent(id, player.getGameMode());
            staffMode.add(id);
            player.setGameMode(GameMode.CREATIVE);
            player.sendMessage("§aStaff mode enabled in Creative. Use /staff spec to switch to Spectator.");
            log(player.getName(), "STAFF_MODE", player.getName(), "ON");
            return true;
        }
        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "spec", "spectator" -> { return staffGameMode(sender, GameMode.SPECTATOR); }
            case "creative", "crea" -> { return staffGameMode(sender, GameMode.CREATIVE); }
            case "survival", "off", "disable" -> { return staffGameMode(sender, GameMode.SURVIVAL); }
            case "xray" -> { return toggleXray(player); }
            default -> {
                player.sendMessage("§eUsage: /staff [spec|creative|survival|xray]");
                return true;
            }
        }
    }

    private boolean isAdminTier(UUID id) {
        String current = role(id);
        return current.equals("OWNER") || current.equals("CO_OWNER") || current.equals("ADMIN")
                || (Bukkit.getPlayer(id) != null && Bukkit.getPlayer(id).isOp());
    }

    private boolean toggleXray(Player player) {
        UUID id = player.getUniqueId();
        if (!isAdminTier(id)) {
            player.sendMessage("§cOnly Admins and above can use staff X-ray.");
            return true;
        }
        if (!staffMode.contains(id) || player.getGameMode() != GameMode.SPECTATOR) {
            player.sendMessage("§cEnable staff mode and switch to Spectator first: /staff then /staff spec.");
            return true;
        }
        if (staffXray.remove(id)) {
            restoreXrayBlocks(player);
            player.sendMessage("§cStaff X-ray disabled.");
            log(player.getName(), "STAFF_XRAY", player.getName(), "OFF");
        } else {
            staffXray.add(id);
            refreshXray(player);
            player.sendMessage("§aStaff X-ray enabled. Nearby ores are visible through stone.");
            log(player.getName(), "STAFF_XRAY", player.getName(), "ON");
        }
        return true;
    }

    private boolean isOreBlock(Material material) {
        return material.name().endsWith("_ORE") || material == Material.ANCIENT_DEBRIS;
    }

    private void refreshXray(Player player) {
        if (!player.isOnline() || !staffXray.contains(player.getUniqueId())) return;
        UUID id = player.getUniqueId();
        Set<XrayBlock> previous = xrayHiddenBlocks.getOrDefault(id, Set.of());
        Set<XrayBlock> current = new HashSet<>();
        World world = player.getWorld();
        Location center = player.getLocation();
        int cx = center.getBlockX(), cy = center.getBlockY(), cz = center.getBlockZ();
        for (int x = cx - 8; x <= cx + 8; x++) {
            for (int y = Math.max(world.getMinHeight(), cy - 8); y <= Math.min(world.getMaxHeight() - 1, cy + 8); y++) {
                for (int z = cz - 8; z <= cz + 8; z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
                    Block block = world.getBlockAt(x, y, z);
                    XrayBlock key = new XrayBlock(world.getUID(), x, y, z);
                    if (isOreBlock(block.getType())) {
                        if (previous.contains(key)) player.sendBlockChange(block.getLocation(), block.getBlockData());
                        continue;
                    }
                    if (block.getType().isOccluding()) {
                        current.add(key);
                        if (!previous.contains(key)) player.sendBlockChange(block.getLocation(), Bukkit.createBlockData(Material.AIR));
                    }
                }
            }
        }
        for (XrayBlock old : previous) {
            if (current.contains(old)) continue;
            World oldWorld = Bukkit.getWorld(old.worldId());
            if (oldWorld != null && oldWorld.isChunkLoaded(old.x() >> 4, old.z() >> 4)) {
                Block block = oldWorld.getBlockAt(old.x(), old.y(), old.z());
                player.sendBlockChange(block.getLocation(), block.getBlockData());
            }
        }
        xrayHiddenBlocks.put(id, current);
    }

    private void restoreXrayBlocks(Player player) {
        UUID id = player.getUniqueId();
        Set<XrayBlock> previous = xrayHiddenBlocks.remove(id);
        if (previous != null) {
            for (XrayBlock old : previous) {
                World oldWorld = Bukkit.getWorld(old.worldId());
                if (oldWorld != null && oldWorld.isChunkLoaded(old.x() >> 4, old.z() >> 4)) {
                    Block block = oldWorld.getBlockAt(old.x(), old.y(), old.z());
                    player.sendBlockChange(block.getLocation(), block.getBlockData());
                }
            }
        }
        staffXray.remove(id);
    }

    private void disableXray(Player player) {
        restoreXrayBlocks(player);
    }

    @EventHandler
    public void onXrayMove(PlayerMoveEvent event) {
        if (!staffXray.contains(event.getPlayer().getUniqueId()) || event.getTo() == null) return;
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockY() != event.getTo().getBlockY()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) refreshXray(event.getPlayer());
    }

    private boolean teleportCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.teleport")) {
            sender.sendMessage("You do not have permission to teleport to players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /stafftp <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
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

    private boolean reportsCommand(CommandSender sender) {
        if (!(sender instanceof Player staff) || !hasStaffPermission(staff.getUniqueId(), "reports.review")) {
            sender.sendMessage("You do not have permission to view reports."); return true;
        }
        sender.sendMessage("§6§lOpen Breezy SMP Reports");
        var entries = reports.getConfigurationSection("entries");
        if (entries == null) { sender.sendMessage("§7No reports have been submitted."); return true; }
        int shown = 0;
        for (String id : entries.getKeys(false)) {
            String root = "entries." + id;
            if (!"OPEN".equalsIgnoreCase(reports.getString(root + ".status", "OPEN"))) continue;
            sender.sendMessage("§e#" + id + " §f" + reports.getString(root + ".reporter-name", "Unknown")
                    + " → " + reports.getString(root + ".target-name", "Unknown") + " §7— "
                    + reports.getString(root + ".reason", ""));
            shown++;
        }
        if (shown == 0) sender.sendMessage("§7No open reports.");
        return true;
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
        String commandLine = event.getMessage().trim().toLowerCase();
        String first = commandLine.split("\\s+", 2)[0];
        if (first.equals("/list") || first.equals("/bukkit:list") || first.equals("/minecraft:list") || first.equals("/essentials:list")) {
            event.setCancelled(true);
            java.util.List<String> visible = Bukkit.getOnlinePlayers().stream()
                    .filter(p -> !superVanished.contains(p.getUniqueId()))
                    .map(Player::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
            player.sendMessage("§eThere are §f" + visible.size() + " §eplayers online: §f" + String.join("§7, §f", visible));
            return;
        }
        if (hasStaffPermission(player.getUniqueId(), "server.commands.inspect")) return;
        Set<String> hidden = Set.of("/plugins", "/pl", "/bukkit:plugins", "/bukkit:pl", "/version", "/ver",
                "/about", "/bukkit:version", "/bukkit:ver", "/minecraft:plugins", "/icanhasbukkit", "/paper");
        if (hidden.contains(first)) {
            event.setCancelled(true);
            player.sendMessage("§cThat command is unavailable.");
        }
    }

    // Filter command suggestions only. Execution checks remain unchanged.
    private boolean showStaffCommand(Player player, String command) {
        if (player.isOp()) return true;
        UUID id = player.getUniqueId();
        String permission = switch (command) {
            case "announce" -> "staff.announce";
            case "staffchat", "sc", "stafflist" -> "staff.chat";
            case "staffmode" -> "staff.chat";
            case "staffpanel", "punish" -> rolePriority(role(id)) >= 60 ? "staff.chat" : "";
            case "staffstats", "stafflogs", "alts" -> rolePriority(role(id)) >= 60 && hasStaffPermission(id, "staff.chat") ? "reports.review" : "";
            case "staffnotes" -> hasStaffPermission(id, "staff.chat") ? "reports.review" : "";
            case "ecsee", "echestsee", "ecs" -> hasStaffPermission(id, "staff.chat") ? "moderation.inventory" : "";
            case "staffhistory", "reports", "reportclose" -> "reports.review";
            case "staffrole" -> "staff.roles.manage";
            case "warns", "warn" -> "moderation.warn";
            case "ban" -> "moderation.ban";
            case "unban" -> "moderation.unban";
            case "kick" -> "moderation.kick";
            case "mute", "unmute" -> "moderation.mute";
            case "freeze" -> "moderation.freeze";
            case "invsee", "is" -> "moderation.inventory";
            case "stafftp" -> "moderation.teleport";
            case "staffspec", "staffcreative", "staffsurvival", "staff", "creativespec" -> isSeniorStaff(id) ? "staff.gamemode" : "";
            case "vanish" -> "staff.vanish";
            case "supervanish" -> "staff.supervanish";
            default -> null;
        };
        return permission == null || (!permission.isEmpty() && hasStaffPermission(id, permission));
    }

    @EventHandler
    public void onCommandSend(PlayerCommandSendEvent event) {
        event.getCommands().removeIf(command -> {
            String normalized = command.toLowerCase(java.util.Locale.ROOT);
            String prefix = "breezystaff:";
            if (normalized.startsWith(prefix)) normalized = normalized.substring(prefix.length());
            return !showStaffCommand(event.getPlayer(), normalized);
        });
        if (hasStaffPermission(event.getPlayer().getUniqueId(), "server.commands.inspect")) return;
        event.getCommands().removeIf(command -> {
            String normalized = command.toLowerCase();
            return normalized.equals("plugins") || normalized.equals("pl") || normalized.equals("bukkit:plugins") || normalized.equals("bukkit:pl")
                    || normalized.equals("version") || normalized.equals("ver") || normalized.equals("about")
                    || normalized.equals("bukkit:version") || normalized.equals("minecraft:plugins") || normalized.equals("icanhasbukkit") || normalized.equals("paper");
        });
    }

    private boolean isSeniorStaff(UUID id) {
        String current = role(id);
        return current.equals("OWNER") || current.equals("CO_OWNER") || current.equals("ADMIN") || current.equals("SR_MOD");
    }

    private boolean superVanish(CommandSender sender) {
        if (!(sender instanceof Player actor)) { sender.sendMessage("This command can only be used in-game."); return true; }
        if (!hasStaffPermission(actor.getUniqueId(), "staff.supervanish")) { actor.sendMessage("§cYou do not have permission to use SuperVanish."); return true; }
        UUID id = actor.getUniqueId();
        if (superVanished.remove(id)) {
            actor.removeMetadata("breezystaff-supervanish", this);
            for (Player viewer : Bukkit.getOnlinePlayers()) if (!viewer.equals(actor)) viewer.showPlayer(this, actor);
            Bukkit.broadcastMessage("§e" + actor.getName() + " joined the game");
            actor.sendMessage("§aSuperVanish disabled. You are visible again.");
            log(actor.getName(), "SUPERVANISH_OFF", actor.getName(), "");
        } else {
            superVanished.add(id);
            actor.setMetadata("breezystaff-supervanish", new org.bukkit.metadata.FixedMetadataValue(this, true));
            for (Player viewer : Bukkit.getOnlinePlayers()) if (!viewer.equals(actor)) viewer.hidePlayer(this, actor);
            Bukkit.broadcastMessage("§e" + actor.getName() + " left the game");
            actor.sendMessage("§aSuperVanish enabled. Hidden from players, tab list, and /list.");
            log(actor.getName(), "SUPERVANISH_ON", actor.getName(), "");
        }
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