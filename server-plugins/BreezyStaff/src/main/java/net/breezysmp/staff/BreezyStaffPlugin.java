package net.breezysmp.staff;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.GameMode;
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
    private final java.util.Map<UUID, PermissionAttachment> coreAdminAttachments = new java.util.HashMap<>();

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
        applyGrimAlerts(joining);
        for (UUID uuid : vanished) {
            Player hidden = Bukkit.getPlayer(uuid);
            if (hidden != null && !hasStaffPermission(joining.getUniqueId(), "staff.vanish")) {
                joining.hidePlayer(this, hidden);
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        PermissionAttachment attachment = coreAdminAttachments.remove(event.getPlayer().getUniqueId());
        if (attachment != null) event.getPlayer().removeAttachment(attachment);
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

    private final java.util.Map<UUID, String> pendingPunishmentReasons = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<UUID, String> pendingStaffNotes = new java.util.concurrent.ConcurrentHashMap<>();

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        UUID senderId = event.getPlayer().getUniqueId();
        String noteTarget = pendingStaffNotes.remove(senderId);
        if (noteTarget != null) {
            event.setCancelled(true);
            String note = event.getMessage().trim();
            Player sender = event.getPlayer();
            if (note.equalsIgnoreCase("cancel")) { sender.sendMessage("§7Note cancelled."); return; }
            if (note.isBlank()) { pendingStaffNotes.put(senderId,noteTarget); sender.sendMessage("§cNote cannot be blank. Type a note or 'cancel'."); return; }
            Bukkit.getScheduler().runTask(this, () -> {
                OfflinePlayer target=Bukkit.getOfflinePlayer(noteTarget);
                String key="notes."+target.getUniqueId(),entry=key+".entries.";
                int count=users.getInt(key+".count",0)+1;
                users.set(key+".count",count);users.set(entry+count,sender.getName()+": "+note);
                save(users,usersFile);log(sender.getName(),"NOTE",noteTarget,"Added staff note");
                sender.sendMessage("§aStaff note added for "+noteTarget+".");
            });
            return;
        }
        String pendingCommand = pendingPunishmentReasons.remove(senderId);
        if (pendingCommand != null) {
            event.setCancelled(true);
            String reason = event.getMessage().trim();
            Player sender = event.getPlayer();
            if (reason.equalsIgnoreCase("cancel")) { sender.sendMessage("§7Punishment cancelled."); return; }
            if (reason.isBlank()) { pendingPunishmentReasons.put(senderId,pendingCommand); sender.sendMessage("§cReason cannot be blank. Type a reason or 'cancel'."); return; }
            Bukkit.getScheduler().runTask(this, () -> Bukkit.dispatchCommand(sender,pendingCommand+" "+reason));
            return;
        }
        String root = "mutes." + senderId;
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

    // Offer only valid arguments for staff commands visible to this staff member.
    public java.util.List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase(java.util.Locale.ROOT);
        if (sender instanceof Player player && !showStaffCommand(player, cmd)) return java.util.List.of();
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(java.util.Locale.ROOT);
        java.util.List<String> choices = new java.util.ArrayList<>();
        java.util.function.Consumer<String> addPlayers = ignored ->
                Bukkit.getOnlinePlayers().stream().map(Player::getName).forEach(choices::add);
        if (args.length == 1) {
            switch (cmd) {
                case "punish", "staffrole", "staffhistory", "stafflookup", "staffactivity", "warns", "staffnotes", "alts", "ecsee", "echestsee", "ecs",
                     "ban", "unban", "kick", "warn", "mute", "unmute", "freeze", "invsee", "is", "stafftp", "report",
                     "stafflogs", "staffstats" -> addPlayers.accept("");
                case "reportclose" -> {
                    org.bukkit.configuration.ConfigurationSection entries = reports.getConfigurationSection("entries");
                    if (entries != null) for (String id : entries.getKeys(false))
                        if ("OPEN".equalsIgnoreCase(reports.getString("entries." + id + ".status", "OPEN"))) choices.add(id);
                }
                default -> { }
            }
        } else if (args.length == 2) {
            switch (cmd) {
                case "staffrole" -> choices.addAll(java.util.List.of("OWNER", "CO_OWNER", "ADMIN", "SR_MOD", "MOD", "JR_MOD", "HELPER", "MEMBER"));
                case "ban" -> choices.addAll(java.util.List.of("30m", "1h", "6h", "1d", "7d", "perm"));
                case "mute" -> choices.addAll(java.util.List.of("10m", "30m", "1h", "6h", "1d"));
                case "alts" -> choices.add("link");
                default -> { }
            }
            if (cmd.equals("stafflogs") || cmd.equals("staffstats")) addPlayers.accept("");
        } else if (args.length == 3 && cmd.equals("alts") && args[1].equalsIgnoreCase("link")) {
            addPlayers.accept("");
        }
        return choices.stream().filter(value -> value.toLowerCase(java.util.Locale.ROOT).startsWith(prefix))
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase()) {
            case "staffmode", "staffpanel", "punish", "stafflist", "staffstats", "stafflogs", "alts", "staffnotes", "ecsee" -> toolsCommand(sender, command.getName().toLowerCase(), args);
            case "staffrole" -> roleCommand(sender, args);
            case "staffhistory" -> historyCommand(sender, args);
            case "stafflookup" -> staffLookupCommand(sender, args);
            case "staffactivity" -> staffActivityCommand(sender, args);
            case "warns" -> warnsCommand(sender, args);
            case "staffchat" -> staffChat(sender, args);
            case "announce" -> announceCommand(sender, args);
            case "vanish" -> vanish(sender);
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
        openAuditMenu(p, "history", args[0], 0);
        return true;
    }
    private boolean staffLookupCommand(CommandSender sender,String[] args) {
        if(!(sender instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"reports.review")){sender.sendMessage("§cNo permission.");return true;}
        if(args.length!=1){openPlayerSelectMenu(p,"lookup",0);return true;}openPlayerLookupMenu(p,args[0]);return true;
    }
    private boolean staffActivityCommand(CommandSender sender,String[] args) {
        if(!(sender instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"reports.review")){sender.sendMessage("§cNo permission.");return true;}
        openAuditMenu(p,"activity",args.length>0?args[0]:"",0);return true;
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

    private final Set<UUID> staffMode = new HashSet<>();
    private static final class StaffMenu implements org.bukkit.inventory.InventoryHolder {
        final String target;
        final boolean punish;
        StaffMenu(String target, boolean punish) { this.target=target; this.punish=punish; }
        public org.bukkit.inventory.Inventory getInventory() { return null; }
    }
    private static final class AuditMenu implements org.bukkit.inventory.InventoryHolder {
        final String mode; final String filter; final int page; final java.util.List<String> keys;
        AuditMenu(String mode,String filter,int page,java.util.List<String> keys){this.mode=mode;this.filter=filter;this.page=page;this.keys=keys;}
        public org.bukkit.inventory.Inventory getInventory(){return null;}
    }
    private static final class PlayerSelectMenu implements org.bukkit.inventory.InventoryHolder {
        final String mode;final int page;final java.util.List<UUID> players;
        PlayerSelectMenu(String mode,int page,java.util.List<UUID> players){this.mode=mode;this.page=page;this.players=players;}
        public org.bukkit.inventory.Inventory getInventory(){return null;}
    }
    private static final class PlayerLookupMenu implements org.bukkit.inventory.InventoryHolder {
        final String target;final UUID uuid;
        PlayerLookupMenu(String target,UUID uuid){this.target=target;this.uuid=uuid;}
        public org.bukkit.inventory.Inventory getInventory(){return null;}
    }
    private static final class NotesMenu implements org.bukkit.inventory.InventoryHolder {
        final String target;final UUID uuid;final int page;final int count;
        NotesMenu(String target,UUID uuid,int page,int count){this.target=target;this.uuid=uuid;this.page=page;this.count=count;}
        public org.bukkit.inventory.Inventory getInventory(){return null;}
    }
    private static final class ReportsMenu implements org.bukkit.inventory.InventoryHolder {
        final int page;final java.util.List<String> ids;
        ReportsMenu(int page,java.util.List<String> ids){this.page=page;this.ids=ids;}
        public org.bukkit.inventory.Inventory getInventory(){return null;}
    }
    private static final class ReportDetailMenu implements org.bukkit.inventory.InventoryHolder {
        final String id;ReportDetailMenu(String id){this.id=id;}
        public org.bukkit.inventory.Inventory getInventory(){return null;}
    }
    private org.bukkit.inventory.ItemStack icon(org.bukkit.Material material,String name) {
        var item=new org.bukkit.inventory.ItemStack(material);var meta=item.getItemMeta();meta.setDisplayName(name);item.setItemMeta(meta);return item;
    }
    private org.bukkit.inventory.ItemStack icon(org.bukkit.Material material,String name,java.util.List<String> lore) {
        var item=new org.bukkit.inventory.ItemStack(material);var meta=item.getItemMeta();meta.setDisplayName(name);meta.setLore(lore);item.setItemMeta(meta);return item;
    }
    private void openPlayerSelectMenu(Player viewer,String mode,int requestedPage) {
        java.util.List<UUID> ids=Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).sorted((a,b)->{
            Player pa=Bukkit.getPlayer(a),pb=Bukkit.getPlayer(b);return String.CASE_INSENSITIVE_ORDER.compare(pa==null?"":pa.getName(),pb==null?"":pb.getName());
        }).toList();
        int pages=Math.max(1,(ids.size()+44)/45),page=Math.max(0,Math.min(requestedPage,pages-1));
        var inv=Bukkit.createInventory(new PlayerSelectMenu(mode,page,ids),54,mode.equals("punish")?"§8Select player to punish":"§8Select player");
        for(int i=page*45;i<Math.min(page*45+45,ids.size());i++){Player q=Bukkit.getPlayer(ids.get(i));if(q!=null)inv.setItem(i-page*45,icon(org.bukkit.Material.PLAYER_HEAD,"§e"+q.getName(),java.util.List.of("§7Click to open player tools")));}
        if(ids.isEmpty())inv.setItem(22,icon(org.bukkit.Material.BARRIER,"§cNo players online"));
        if(page>0)inv.setItem(45,icon(org.bukkit.Material.ARROW,"§ePrevious page"));
        inv.setItem(49,icon(org.bukkit.Material.BOOK,"§7"+ids.size()+" online players"));
        if(page+1<pages)inv.setItem(53,icon(org.bukkit.Material.ARROW,"§eNext page"));viewer.openInventory(inv);
    }
    private void openPlayerLookupMenu(Player viewer,String name) {
        OfflinePlayer target=Bukkit.getOfflinePlayer(name);UUID uuid=target.getUniqueId();String shown=target.getName()==null?name:target.getName();
        int warnings=punishments.getInt("warnings."+uuid+".count",0),reportCount=0;
        var reportsSection=reports.getConfigurationSection("entries");
        if(reportsSection!=null)for(String id:reportsSection.getKeys(false))if(reports.getString("entries."+id+".target-name","").equalsIgnoreCase(shown)
                && !"CLOSED".equalsIgnoreCase(reports.getString("entries."+id+".status","OPEN")))reportCount++;
        var inv=Bukkit.createInventory(new PlayerLookupMenu(shown,uuid),27,"§8Player: "+shown);
        inv.setItem(4,icon(org.bukkit.Material.PLAYER_HEAD,"§e"+shown,java.util.List.of("§7Online: §f"+(Bukkit.getPlayer(uuid)!=null),
                "§7Warnings: §f"+warnings,"§7Ban: §f"+(punishments.contains("bans."+uuid)?"Active":"None"),
                "§7Mute: §f"+(punishments.contains("mutes."+uuid)?"Active":"None"),"§7Active reports: §f"+reportCount)));
        inv.setItem(11,icon(org.bukkit.Material.BOOK,"§eStaff history"));
        inv.setItem(13,icon(org.bukkit.Material.ANVIL,"§ePunishment tools"));
        inv.setItem(15,icon(org.bukkit.Material.WRITABLE_BOOK,"§eStaff notes"));
        inv.setItem(17,icon(org.bukkit.Material.PAPER,"§eView reports"));
        inv.setItem(22,icon(org.bukkit.Material.ARROW,"§7Back to staff panel"));viewer.openInventory(inv);
    }
    private void openStaffNotesMenu(Player viewer,String target,UUID uuid,int requestedPage) {
        String key="notes."+uuid;int count=users.getInt(key+".count",0),pages=Math.max(1,(count+44)/45),page=Math.max(0,Math.min(requestedPage,pages-1));
        var inv=Bukkit.createInventory(new NotesMenu(target,uuid,page,count),54,"§8Notes: "+target+" §7"+(page+1)+"/"+pages);
        int start=page*45,end=Math.min(start+45,count);
        for(int i=start;i<end;i++){String note=users.getString(key+".entries."+(i+1),"");inv.setItem(i-start,icon(org.bukkit.Material.PAPER,"§eNote #"+(i+1),java.util.List.of("§f"+note)));}
        if(count==0)inv.setItem(22,icon(org.bukkit.Material.BARRIER,"§7No staff notes"));
        if(page>0)inv.setItem(45,icon(org.bukkit.Material.ARROW,"§ePrevious page"));
        inv.setItem(49,icon(org.bukkit.Material.WRITABLE_BOOK,"§eAdd note"));
        if(page+1<pages)inv.setItem(53,icon(org.bukkit.Material.ARROW,"§eNext page"));
        viewer.openInventory(inv);
    }
    private java.util.List<String> openReportIds() {
        var section=reports.getConfigurationSection("entries");if(section==null)return new java.util.ArrayList<>();
        var ids=new java.util.ArrayList<String>(section.getKeys(false));
        ids.removeIf(id->{String st=reports.getString("entries."+id+".status","OPEN");return !st.equalsIgnoreCase("OPEN")&&!st.equalsIgnoreCase("CLAIMED");});
        ids.sort((a,b)->{try{return Integer.compare(Integer.parseInt(b),Integer.parseInt(a));}catch(NumberFormatException ex){return b.compareTo(a);}});return ids;
    }
    private void openReportsMenu(Player viewer,int requestedPage) {
        java.util.List<String> ids=openReportIds();int pages=Math.max(1,(ids.size()+44)/45),page=Math.max(0,Math.min(requestedPage,pages-1));
        var inv=Bukkit.createInventory(new ReportsMenu(page,ids),54,"§8Player Reports §7"+(page+1)+"/"+pages);
        for(int i=page*45;i<Math.min(page*45+45,ids.size());i++){String id=ids.get(i),root="entries."+id,st=reports.getString(root+".status","OPEN");
            inv.setItem(i-page*45,icon(st.equalsIgnoreCase("CLAIMED")?org.bukkit.Material.WRITABLE_BOOK:org.bukkit.Material.PAPER,"§eReport #"+id,
                    java.util.List.of("§7From: §f"+reports.getString(root+".reporter-name","Unknown"),"§7Target: §f"+reports.getString(root+".target-name","Unknown"),
                    "§7Status: §f"+st,"§7Reason: §f"+reports.getString(root+".reason",""),"§eClick to review")));}
        if(ids.isEmpty())inv.setItem(22,icon(org.bukkit.Material.BARRIER,"§aNo open reports"));
        if(page>0)inv.setItem(45,icon(org.bukkit.Material.ARROW,"§ePrevious page"));inv.setItem(49,icon(org.bukkit.Material.BOOK,"§7"+ids.size()+" active reports"));
        if(page+1<pages)inv.setItem(53,icon(org.bukkit.Material.ARROW,"§eNext page"));viewer.openInventory(inv);
    }
    private void openReportDetailMenu(Player viewer,String id) {
        String root="entries."+id;if(!reports.contains(root+".status")){openReportsMenu(viewer,0);return;}String st=reports.getString(root+".status","OPEN");
        var inv=Bukkit.createInventory(new ReportDetailMenu(id),27,"§8Report #"+id);
        inv.setItem(4,icon(org.bukkit.Material.PAPER,"§e"+reports.getString(root+".reporter-name","Unknown")+" → "+reports.getString(root+".target-name","Unknown"),
                java.util.List.of("§7Status: §f"+st,"§7Reason: §f"+reports.getString(root+".reason",""),"§7Created: §f"+reports.getString(root+".created",""),
                "§7Claimed by: §f"+reports.getString(root+".claimed-by-name","Nobody"))));
        if(st.equalsIgnoreCase("OPEN"))inv.setItem(11,icon(org.bukkit.Material.NAME_TAG,"§eClaim report"));
        if(st.equalsIgnoreCase("OPEN")||st.equalsIgnoreCase("CLAIMED"))inv.setItem(15,icon(org.bukkit.Material.LIME_CONCRETE,"§aResolve report"));
        inv.setItem(22,icon(org.bukkit.Material.ARROW,"§7Back to reports"));viewer.openInventory(inv);
    }
    private void openPunishmentMenu(Player viewer,String target) {
        var inv=Bukkit.createInventory(new StaffMenu(target,true),27,"§8Punish: "+target);
        inv.setItem(10,icon(org.bukkit.Material.PAPER,"§eWarn",java.util.List.of("§7Click, then type a reason in chat")));
        inv.setItem(12,icon(org.bukkit.Material.IRON_DOOR,"§cKick",java.util.List.of("§7Click, then type a reason in chat")));
        inv.setItem(14,icon(org.bukkit.Material.ANVIL,"§cBan (1 hour)",java.util.List.of("§7Click, then type a reason in chat")));
        inv.setItem(16,icon(org.bukkit.Material.CLOCK,"§6Mute (30 minutes)",java.util.List.of("§7Click, then type a reason in chat")));
        inv.setItem(21,icon(org.bukkit.Material.MILK_BUCKET,"§aUnmute"));inv.setItem(23,icon(org.bukkit.Material.BARRIER,"§aUnban"));viewer.openInventory(inv);
    }
    private java.util.List<String> auditKeys(String mode, String filter) {
        var section = audit.getConfigurationSection("entries");
        if (section == null) return new java.util.ArrayList<>();
        var keys = new java.util.ArrayList<>(section.getKeys(false));
        keys.sort((a,b) -> {
            try { return Integer.compare(Integer.parseInt(b), Integer.parseInt(a)); }
            catch (NumberFormatException ex) { return b.compareTo(a); }
        });
        keys.removeIf(key -> {
            String field = mode.equals("history") ? ".target" : ".actor";
            return !filter.isBlank() && !filter.equalsIgnoreCase(audit.getString("entries." + key + field, ""));
        });
        return keys;
    }

    private void openAuditMenu(Player player, String mode, String filter, int requestedPage) {
        java.util.List<String> keys = auditKeys(mode, filter);
        int pageCount = Math.max(1, (keys.size() + 44) / 45);
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));
        String heading = mode.equals("history") ? "§8History: " + filter : mode.equals("activity") ? "§8Staff Activity" : "§8Staff Logs";
        if (heading.length() > 32) heading = heading.substring(0, 32);
        var inventory = Bukkit.createInventory(new AuditMenu(mode, filter, page, keys), 54,
                heading + " §7" + (page + 1) + "/" + pageCount);
        int start = page * 45;
        int end = Math.min(start + 45, keys.size());
        for (int index = start; index < end; index++) {
            String key = keys.get(index);
            String root = "entries." + key;
            String actor = audit.getString(root + ".actor", "Unknown");
            String action = audit.getString(root + ".action", "Unknown");
            String target = audit.getString(root + ".target", "Unknown");
            String details = audit.getString(root + ".details", "");
            String time = audit.getString(root + ".time", "");
            var item = new org.bukkit.inventory.ItemStack(org.bukkit.Material.PAPER);
            var meta = item.getItemMeta();
            meta.setDisplayName("§e" + action + " §7→ §f" + target);
            meta.setLore(java.util.List.of(
                    "§7Staff: §f" + actor,
                    "§7When: §f" + time,
                    "§7Details:",
                    "§f" + (details.isBlank() ? "None" : details),
                    "§8Log #" + key
            ));
            item.setItemMeta(meta);
            inventory.setItem(index - start, item);
        }
        if (keys.isEmpty()) inventory.setItem(22, icon(org.bukkit.Material.BARRIER, "§cNo matching staff actions"));
        if (page > 0) inventory.setItem(45, icon(org.bukkit.Material.ARROW, "§ePrevious page"));
        inventory.setItem(49, icon(org.bukkit.Material.BOOK, "§7" + keys.size() + " total entries"));
        if (page + 1 < pageCount) inventory.setItem(53, icon(org.bukkit.Material.ARROW, "§eNext page"));
        player.openInventory(inventory);
    }

    private void panel(Player p,String target,boolean punish) {
        if(punish){openPunishmentMenu(p,target);return;}
        var inv=Bukkit.createInventory(new StaffMenu("",false),27,"§8Breezy Staff Panel");
        inv.setItem(10,icon(org.bukkit.Material.COMPASS,"§eToggle staff mode"));
        inv.setItem(11,icon(org.bukkit.Material.PLAYER_HEAD,"§ePlayer lookup"));
        inv.setItem(12,icon(org.bukkit.Material.SHIELD,"§eOnline staff"));
        inv.setItem(13,icon(org.bukkit.Material.WRITABLE_BOOK,"§eReports"));
        inv.setItem(14,icon(org.bukkit.Material.BOOK,"§eStaff activity"));
        inv.setItem(15,icon(org.bukkit.Material.ANVIL,"§ePunishment tools"));
        inv.setItem(16,icon(org.bukkit.Material.PAPER,"§eStaff logs"));p.openInventory(inv);
    }
    private boolean toolsCommand(CommandSender sender, String cmd, String[] args) {
        if (!(sender instanceof Player p) || !hasStaffPermission(p.getUniqueId(),"staff.chat")) {
            sender.sendMessage("§cNo permission."); return true;
        }
        UUID id=p.getUniqueId();
        if (!p.isOp() && (cmd.equals("staffpanel") || cmd.equals("punish") || cmd.equals("stafflogs") || cmd.equals("staffstats") || cmd.equals("alts")) && rolePriority(role(id)) < 60) {
            p.sendMessage("§cNo permission."); return true;
        }
        if (!p.isOp() && cmd.equals("staffmode") && rolePriority(role(id)) < 50) {
            p.sendMessage("§cNo permission."); return true;
        }
        switch(cmd) {
            case "staffmode" -> {
                if (staffMode.remove(id)) p.sendMessage("§cStaff mode off.");
                else { staffMode.add(id); p.sendMessage("§aStaff mode on. Use /staffpanel for tools."); }
                log(p.getName(),"STAFF_MODE",p.getName(),staffMode.contains(id)?"ON":"OFF");
            }
            case "staffpanel" -> panel(p,"",false);
            case "punish" -> {
                if(args.length!=1) { p.sendMessage("§e/punish <player>"); return true; }
                openPunishmentMenu(p,args[0]);
            }
            case "stafflist" -> {
                p.sendMessage("§6Online staff:");
                for(Player q:Bukkit.getOnlinePlayers()) if(hasStaffPermission(q.getUniqueId(),"staff.chat"))
                    p.sendMessage("§e"+q.getName()+" §7"+role(q.getUniqueId()));
            }
            case "stafflogs" -> {
                if(!hasStaffPermission(id,"reports.review")) { p.sendMessage("§cNo permission."); return true; }
                openAuditMenu(p, "logs", args.length > 0 ? args[0] : "", 0);
            }
            case "staffstats" -> {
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
                p.openInventory(target.getEnderChest()); log(p.getName(),"ENDERCHEST_INSPECT",target.getName(),"Opened ender chest");
            }
        }
        return true;
    }
    @EventHandler public void staffMenuClick(org.bukkit.event.inventory.InventoryClickEvent e) {
        if(e.getInventory().getHolder() instanceof PlayerSelectMenu h) {
            e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"reports.review"))return;
            int slot=e.getRawSlot();if(slot==45&&h.page>0){openPlayerSelectMenu(p,h.mode,h.page-1);return;}
            if(slot==53&&(h.page+1)*45<h.players.size()){openPlayerSelectMenu(p,h.mode,h.page+1);return;}
            if(slot<0||slot>=45)return;int index=h.page*45+slot;if(index>=h.players.size())return;
            Player target=Bukkit.getPlayer(h.players.get(index));if(target==null){openPlayerSelectMenu(p,h.mode,h.page);return;}
            if(h.mode.equals("punish"))openPunishmentMenu(p,target.getName());else openPlayerLookupMenu(p,target.getName());return;
        }
        if(e.getInventory().getHolder() instanceof PlayerLookupMenu h) {
            e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"reports.review"))return;
            if(e.getRawSlot()==11)openAuditMenu(p,"history",h.target,0);
            else if(e.getRawSlot()==13)openPunishmentMenu(p,h.target);
            else if(e.getRawSlot()==15)openStaffNotesMenu(p,h.target,h.uuid,0);
            else if(e.getRawSlot()==17)openReportsMenu(p,0);
            else if(e.getRawSlot()==22)panel(p,"",false);return;
        }
        if(e.getInventory().getHolder() instanceof NotesMenu h) {
            e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"reports.review"))return;
            if(e.getRawSlot()==45&&h.page>0){openStaffNotesMenu(p,h.target,h.uuid,h.page-1);return;}
            if(e.getRawSlot()==53&&(h.page+1)*45<h.count){openStaffNotesMenu(p,h.target,h.uuid,h.page+1);return;}
            if(e.getRawSlot()==49){pendingStaffNotes.put(p.getUniqueId(),h.target);p.closeInventory();p.sendMessage("§eType the staff note in chat. Type §fcancel §eto stop.");}
            return;
        }
        if(e.getInventory().getHolder() instanceof ReportsMenu h) {
            e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"reports.review"))return;
            int slot=e.getRawSlot();if(slot==45&&h.page>0){openReportsMenu(p,h.page-1);return;}
            if(slot==53&&(h.page+1)*45<h.ids.size()){openReportsMenu(p,h.page+1);return;}
            if(slot>=0&&slot<45){int index=h.page*45+slot;if(index<h.ids.size())openReportDetailMenu(p,h.ids.get(index));}return;
        }
        if(e.getInventory().getHolder() instanceof ReportDetailMenu h) {
            e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"reports.review"))return;
            String root="entries."+h.id;
            if(e.getRawSlot()==11&&"OPEN".equalsIgnoreCase(reports.getString(root+".status",""))) {
                reports.set(root+".status","CLAIMED");reports.set(root+".claimed-by",p.getUniqueId().toString());reports.set(root+".claimed-by-name",p.getName());
                reports.set(root+".claimed-at",Instant.now().toString());save(reports,reportsFile);log(p.getName(),"REPORT_CLAIMED",h.id,"Claimed report");openReportDetailMenu(p,h.id);
            }else if(e.getRawSlot()==15&&("OPEN".equalsIgnoreCase(reports.getString(root+".status",""))||"CLAIMED".equalsIgnoreCase(reports.getString(root+".status","")))){
                reports.set(root+".status","CLOSED");reports.set(root+".closed-by",p.getUniqueId().toString());reports.set(root+".closed-at",Instant.now().toString());
                reports.set(root+".resolution","Reviewed and resolved by staff");save(reports,reportsFile);log(p.getName(),"REPORT_CLOSED",h.id,"Resolved from reports GUI");openReportsMenu(p,0);
            }else if(e.getRawSlot()==22)openReportsMenu(p,0);return;
        }
        if (e.getInventory().getHolder() instanceof AuditMenu h) {
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player p) || !hasStaffPermission(p.getUniqueId(), "reports.review")) return;
            if (e.getRawSlot() == 45 && h.page > 0) openAuditMenu(p, h.mode, h.filter, h.page - 1);
            else if (e.getRawSlot() == 53 && (h.page + 1) * 45 < h.keys.size()) openAuditMenu(p, h.mode, h.filter, h.page + 1);
            return;
        }
        if(!(e.getInventory().getHolder() instanceof StaffMenu h))return;
        e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!hasStaffPermission(p.getUniqueId(),"staff.chat"))return;
        int slot=e.getRawSlot();
        if(h.punish){
            String command=switch(slot){case 10->"warn "+h.target;case 12->"kick "+h.target;case 14->"ban "+h.target+" 1h";case 16->"mute "+h.target+" 30m";default->"";};
            if(!command.isEmpty()){pendingPunishmentReasons.put(p.getUniqueId(),command);p.closeInventory();p.sendMessage("§eType the reason in chat. Type §fcancel §eto stop.");}
            else if(slot==21){p.closeInventory();Bukkit.dispatchCommand(p,"unmute "+h.target);}
            else if(slot==23){p.closeInventory();Bukkit.dispatchCommand(p,"unban "+h.target);}
        }else{
            switch(slot){
                case 10->{p.closeInventory();toolsCommand(p,"staffmode",new String[0]);}
                case 11->openPlayerSelectMenu(p,"lookup",0);
                case 12->{p.closeInventory();toolsCommand(p,"stafflist",new String[0]);}
                case 13->{if(hasStaffPermission(p.getUniqueId(),"reports.review"))openReportsMenu(p,0);}
                case 14->{if(hasStaffPermission(p.getUniqueId(),"reports.review"))openAuditMenu(p,"activity","",0);}
                case 15->openPlayerSelectMenu(p,"punish",0);
                case 16->{if(hasStaffPermission(p.getUniqueId(),"reports.review"))openAuditMenu(p,"logs","",0);}
                default->{}
            }
        }
    }
    @EventHandler public void staffMenuDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if(e.getInventory().getHolder() instanceof StaffMenu || e.getInventory().getHolder() instanceof AuditMenu
                || e.getInventory().getHolder() instanceof PlayerSelectMenu || e.getInventory().getHolder() instanceof PlayerLookupMenu
                || e.getInventory().getHolder() instanceof NotesMenu || e.getInventory().getHolder() instanceof ReportsMenu
                || e.getInventory().getHolder() instanceof ReportDetailMenu) e.setCancelled(true);
    }
    private void updateTabName(Player player) {
        String staffRole = role(player.getUniqueId());
        String rank = staffRole;
        if (staffRole.equals("MEMBER")) {
            if (player.hasPermission("breezy.rank.storm")) rank = "STORM";
            else if (player.hasPermission("breezy.rank.gust")) rank = "GUST";
            else if (player.hasPermission("breezy.rank.breeze")) rank = "BREEZE";
        }
        int order = switch (rank) {
            case "OWNER" -> 0;
            case "CO_OWNER" -> 1;
            case "ADMIN" -> 2;
            case "SR_MOD" -> 3;
            case "JR_MOD" -> 4;
            case "MOD", "MODERATOR" -> 5;
            case "HELPER" -> 6;
            case "STORM" -> 7;
            case "GUST" -> 8;
            case "BREEZE" -> 9;
            default -> 10;
        };
        String prefix = switch (rank) {
            case "OWNER" -> "§4[OWNER] ";
            case "CO_OWNER" -> "§c[CO-OWNER] ";
            case "ADMIN" -> "§c[ADMIN] ";
            case "SR_MOD" -> "§6[SR MOD] ";
            case "JR_MOD" -> "§a[JR MOD] ";
            case "MOD", "MODERATOR" -> "§2[MOD] ";
            case "HELPER" -> "§a[HELPER] ";
            case "STORM" -> "§5[STORM] ";
            case "GUST" -> "§b[GUST] ";
            case "BREEZE" -> "§3[BREEZE] ";
            default -> "§7[MEMBER] ";
        };
        player.setPlayerListName(prefix + "§f" + player.getName());
        player.setPlayerListOrder(order);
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
        Player actor = sender instanceof Player player ? player : null;
        if (actor != null && !hasStaffPermission(actor.getUniqueId(), "moderation.ban")) {
            sender.sendMessage("You do not have permission to ban players.");
            return true;
        }
        if (args.length < 3) { sender.sendMessage("Usage: /ban <player> <duration|perm> <reason>"); return true; }
        int actorPriority = actor == null ? Integer.MAX_VALUE : rolePriority(role(actor.getUniqueId()));
        boolean tempBanOnly = actor != null && !actor.isOp() && (actorPriority == 50 || actorPriority == 60);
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
        punishments.set(root + ".actor", actor == null ? "CONSOLE" : actor.getUniqueId().toString());
        save(punishments, punishmentsFile);
        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) online.kickPlayer("§cYou are banned from Breezy SMP.\n§7Reason: " + reason);
        log(actor == null ? "CONSOLE" : actor.getName(), "BAN", args[0], reason + " | expires=" + expires);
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
        actor.openInventory(target.getInventory());
        log(actor.getName(), "INVENTORY_INSPECT", target.getName(), "Opened player inventory");
        return true;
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
        if (!(sender instanceof Player player) || !hasStaffPermission(player.getUniqueId(), "staff.gamemode")) {
            sender.sendMessage("§cYou do not have permission to use staff gamemode tools.");
            return true;
        }
        player.setGameMode(mode);
        player.sendMessage(mode == GameMode.SPECTATOR
                ? "§aStaff spectator mode enabled. Use /staffsurvival to return to survival."
                : "§aReturned to survival mode.");
        log(player.getName(), "STAFF_GAMEMODE", player.getName(), mode.name());
        return true;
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
        openReportsMenu(staff, 0);
        return true;
    }


    private boolean reportCloseCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player staff) || !hasStaffPermission(staff.getUniqueId(), "reports.review")) {
            sender.sendMessage("You do not have permission to close reports."); return true;
        }
        if (args.length < 1) { sender.sendMessage("Usage: /reportclose <id> [resolution]"); return true; }
        String root = "entries." + args[0];
        String currentStatus=reports.getString(root+".status","");
        if(!reports.contains(root+".status")||(!"OPEN".equalsIgnoreCase(currentStatus)&&!"CLAIMED".equalsIgnoreCase(currentStatus))){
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

    // Filter command suggestions only. Execution checks remain unchanged.
    private boolean showStaffCommand(Player player, String command) {
        if (player.isOp()) return true;
        UUID id = player.getUniqueId();
        String permission = switch (command) {
            case "announce" -> "staff.announce";
            case "staffchat", "sc", "stafflist" -> "staff.chat";
            case "staffmode" -> rolePriority(role(id)) >= 50 ? "staff.chat" : "";
            case "staffpanel", "punish" -> rolePriority(role(id)) >= 60 ? "staff.chat" : "";
            case "staffstats", "stafflogs", "alts" -> rolePriority(role(id)) >= 60 && hasStaffPermission(id, "staff.chat") ? "reports.review" : "";
            case "staffnotes" -> hasStaffPermission(id, "staff.chat") ? "reports.review" : "";
            case "ecsee", "echestsee", "ecs" -> hasStaffPermission(id, "staff.chat") ? "moderation.inventory" : "";
            case "staffhistory", "stafflookup", "staffactivity", "reports", "reportclose" -> "reports.review";
            case "staffrole" -> "staff.roles.manage";
            case "warns", "warn" -> "moderation.warn";
            case "ban" -> "moderation.ban";
            case "unban" -> "moderation.unban";
            case "kick" -> "moderation.kick";
            case "mute", "unmute" -> "moderation.mute";
            case "freeze" -> "moderation.freeze";
            case "invsee", "is" -> "moderation.inventory";
            case "stafftp" -> "moderation.teleport";
            case "staffspec", "staffsurvival" -> "staff.gamemode";
            case "vanish" -> "staff.vanish";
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
