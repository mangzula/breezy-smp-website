package net.breezysmp.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class TeamService implements Listener, TabCompleter {
    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, String> chatMode = new ConcurrentHashMap<>();
    private static final int MAX_MEMBERS = 25;
    private static final String MAIN_TITLE = "§8✦ Breezy Teams";
    private static final String INVITES_TITLE = "§8✦ Team Invitations";
    private static final String INVITE_PLAYERS_TITLE = "§8✦ Invite Players";
    private static final String MEMBERS_TITLE = "§8✦ Team Members";
    private static final String CONFIRM_TITLE = "§8✦ Confirm Team Action";
    private final Set<UUID> awaitingTeamName = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> confirmActions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> homeCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> joinedAt = new ConcurrentHashMap<>();
    private final Map<UUID, String> bankInput = new ConcurrentHashMap<>();
    private static final long HOME_COOLDOWN_MS = 60_000L;
    private static final String BANK_TITLE = "§8✦ Team Bank", IDENTITY_TITLE = "§8✦ Team Identity";
    private static final String LEADERBOARD_TITLE = "§8✦ Team Leaderboards", ALLIANCES_TITLE = "§8✦ Team Alliances";

    public TeamService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        if (plugin.getCommand("team") != null) plugin.getCommand("team").setTabCompleter(this);
    }

    public void save() {
        try { data.save(file); }
        catch (IOException ex) { plugin.getLogger().severe("Could not save teams.yml: " + ex.getMessage()); }
    }

    private String teamId(UUID player) {
        ConfigurationSection teams = data.getConfigurationSection("teams");
        if (teams == null) return null;
        for (String id : teams.getKeys(false))
            if (data.getStringList("teams." + id + ".members").contains(player.toString())) return id;
        return null;
    }

    public String teamName(UUID player) {
        String id = teamId(player);
        return id == null ? "None" : data.getString("teams." + id + ".name", "Unknown");
    }
    public String teamScoreboardLabel(UUID player) {
        String id = teamId(player);
        if (id == null) return "None";
        return data.getString(root(id) + ".color", "§b") + "⚑ " + data.getString(root(id) + ".name", "Unknown");
    }

    public boolean isSameTeam(UUID first, UUID second) {
        String firstTeam = teamId(first);
        return firstTeam != null && firstTeam.equals(teamId(second));
    }

    private String root(String id) { return "teams." + id; }
    private boolean leader(Player p, String id) {
        return p.getUniqueId().toString().equals(data.getString(root(id) + ".leader"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)) return List.of();
        List<String> suggestions = new ArrayList<>();
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            suggestions.addAll(List.of("info", "create", "invite", "accept", "leave", "kick", "disband", "chat", "sethome", "home", "bank", "deposit", "withdraw", "alliance", "leaderboard"));
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String id = teamId(player.getUniqueId());
            if (sub.equals("invite")) {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (!online.equals(player) && teamId(online.getUniqueId()) == null) suggestions.add(online.getName());
                }
            } else if (sub.equals("kick") && id != null && leader(player, id)) {
                for (String raw : data.getStringList(root(id) + ".members")) {
                    try {
                        UUID memberId = UUID.fromString(raw);
                        if (!memberId.equals(player.getUniqueId())) {
                            OfflinePlayer member = Bukkit.getOfflinePlayer(memberId);
                            if (member.getName() != null) suggestions.add(member.getName());
                        }
                    } catch (IllegalArgumentException ignored) {}
                }
            } else if (sub.equals("accept")) {
                ConfigurationSection invites = data.getConfigurationSection("invites." + player.getUniqueId());
                if (invites != null) {
                    for (String teamId : invites.getKeys(false)) {
                        if (data.getLong("invites." + player.getUniqueId() + "." + teamId, 0L) >= System.currentTimeMillis()) {
                            String name = data.getString(root(teamId) + ".name");
                            if (name != null) suggestions.add(name);
                        }
                    }
                }
            }
        }
        return suggestions.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public boolean command(Player p, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("info") || args[0].equalsIgnoreCase("gui")) {
            openMainMenu(p); return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length < 2) { p.sendMessage("§cUsage: /team create <name>"); return true; }
                if (teamId(p.getUniqueId()) != null) { p.sendMessage("§cYou are already in a team."); return true; }
                String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
                if (name.length() < 3 || name.length() > 16 || !name.matches("[A-Za-z0-9 _-]+")) {
                    p.sendMessage("§cTeam names must be 3–16 characters and use letters, numbers, spaces, _ or -.");
                    return true;
                }
                ConfigurationSection teams = data.getConfigurationSection("teams");
                if (teams == null) teams = data.createSection("teams");
                for (String id : teams.getKeys(false))
                    if (data.getString(root(id) + ".name", "").equalsIgnoreCase(name)) {
                        p.sendMessage("§cThat team name is already taken."); return true;
                    }
                String id = UUID.randomUUID().toString();
                data.set(root(id) + ".name", name);
                data.set(root(id) + ".leader", p.getUniqueId().toString());
                data.set(root(id) + ".members", List.of(p.getUniqueId().toString()));
                data.set(root(id) + ".bank", "0.00");
                data.set(root(id) + ".color", "§b");
                data.set(root(id) + ".banner", "LIGHT_BLUE_BANNER");
                data.set(root(id) + ".kills", 0);
                data.set(root(id) + ".playtime-ms", 0L);
                data.set(root(id) + ".created", System.currentTimeMillis());
                joinedAt.put(p.getUniqueId(), System.currentTimeMillis());
                save();
                p.sendMessage("§aCreated team §f" + name + "§a. Use §f/team invite <player>§a to invite members.");
                return true;
            }
            case "invite" -> {
                if (args.length != 2) { p.sendMessage("§cUsage: /team invite <player>"); return true; }
                String id = teamId(p.getUniqueId());
                if (id == null || !leader(p, id)) { p.sendMessage("§cOnly your team leader can invite players."); return true; }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null || target.equals(p)) { p.sendMessage("§cThat player must be online and cannot be you."); return true; }
                if (teamId(target.getUniqueId()) != null) { p.sendMessage("§cThat player is already in a team."); return true; }
                List<String> members = data.getStringList(root(id) + ".members");
                if (members.size() >= MAX_MEMBERS) { p.sendMessage("§cYour team is full (25/25)."); return true; }
                data.set("invites." + target.getUniqueId() + "." + id, System.currentTimeMillis() + 300000L);
                save();
                target.sendMessage("§a" + p.getName() + " invited you to §f" + data.getString(root(id) + ".name") + "§a. Use §f/team accept " + data.getString(root(id) + ".name") + "§a within 5 minutes.");
                p.sendMessage("§aInvitation sent to " + target.getName() + ".");
                return true;
            }
            case "accept" -> {
                if (args.length != 2) { p.sendMessage("§cUsage: /team accept <team-name>"); return true; }
                if (teamId(p.getUniqueId()) != null) { p.sendMessage("§cLeave your current team first."); return true; }
                String id = findTeam(args[1]);
                if (id == null || data.getLong("invites." + p.getUniqueId() + "." + id, 0L) < System.currentTimeMillis()) {
                    p.sendMessage("§cYou do not have a valid invitation to that team."); return true;
                }
                List<String> members = data.getStringList(root(id) + ".members");
                if (members.size() >= MAX_MEMBERS) { p.sendMessage("§cThat team is full."); return true; }
                members.add(p.getUniqueId().toString());
                joinedAt.put(p.getUniqueId(), System.currentTimeMillis());
                data.set(root(id) + ".members", members);
                data.set("invites." + p.getUniqueId(), null);
                save();
                broadcast(id, "§a" + p.getName() + " joined the team.");
                p.sendMessage("§aYou joined §f" + data.getString(root(id) + ".name") + "§a.");
                return true;
            }
            case "leave" -> {
                String id = teamId(p.getUniqueId());
                if (id == null) { p.sendMessage("§cYou are not in a team."); return true; }
                if (leader(p, id)) { p.sendMessage("§cThe leader must use /team disband or transfer leadership first."); return true; }
                removeMember(id, p.getUniqueId());
                broadcast(id, "§e" + p.getName() + " left the team.");
                p.sendMessage("§eYou left the team.");
                return true;
            }
            case "kick" -> {
                if (args.length != 2) { p.sendMessage("§cUsage: /team kick <player>"); return true; }
                String id = teamId(p.getUniqueId());
                if (id == null || !leader(p, id)) { p.sendMessage("§cOnly the leader can kick members."); return true; }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                if (!data.getStringList(root(id) + ".members").contains(target.getUniqueId().toString()) || target.getUniqueId().equals(p.getUniqueId())) {
                    p.sendMessage("§cThat player is not a kickable member of your team."); return true;
                }
                removeMember(id, target.getUniqueId());
                Player online = target.getPlayer();
                if (online != null) online.sendMessage("§cYou were removed from your team.");
                broadcast(id, "§e" + (target.getName() == null ? args[1] : target.getName()) + " was removed.");
                p.sendMessage("§aMember removed.");
                return true;
            }
            case "disband" -> {
                String id = teamId(p.getUniqueId());
                if (id == null || !leader(p, id)) { p.sendMessage("§cOnly your team leader can disband the team."); return true; }
                broadcast(id, "§cThe team was disbanded by its leader.");
                data.set(root(id), null);
                save();
                p.sendMessage("§eTeam disbanded.");
                return true;
            }
            case "chat" -> {
                String id = teamId(p.getUniqueId());
                if (id == null) { p.sendMessage("§cYou are not in a team."); return true; }
                if (chatMode.remove(p.getUniqueId()) != null) p.sendMessage("§aTeam chat disabled. Public chat restored.");
                else { chatMode.put(p.getUniqueId(), id); p.sendMessage("§aTeam chat enabled. Run §f/team chat §aagain to return to public chat."); }
                return true;
            }
            case "deposit", "withdraw" -> {
                if (args.length != 2) { p.sendMessage("§cUsage: /team " + args[0] + " <amount>"); return true; }
                String id = teamId(p.getUniqueId()); if (id == null) { p.sendMessage("§cYou are not in a team."); return true; }
                BigDecimal amount;
                try { amount = BreezyCorePlugin.parseCompactAmount(args[1]); }
                catch (NumberFormatException | ArithmeticException ex) { p.sendMessage("§cEnter a valid amount with up to 2 decimals."); return true; }
                if (amount.signum() <= 0) { p.sendMessage("§cAmount must be positive."); return true; }
                boolean deposit = args[0].equalsIgnoreCase("deposit");
                if (!deposit && !leader(p,id)) { p.sendMessage("§cOnly the leader can withdraw."); return true; }
                changeBank(id,p,amount,deposit); return true;
            }
            case "bank" -> { openBankMenu(p); return true; }
            case "leaderboard", "top" -> { openLeaderboard(p); return true; }
            case "alliance" -> {
                if (args.length < 2) { openAlliancesMenu(p); return true; }
                String id=teamId(p.getUniqueId()); if(id==null||!leader(p,id)){p.sendMessage("§cOnly the leader can manage alliances.");return true;}
                String other=args.length>2?findTeam(args[2]):null;
                if(other==null||other.equals(id)){p.sendMessage("§cTeam not found.");return true;}
                if(args[1].equalsIgnoreCase("request")){
                    List<String> r=data.getStringList(root(other)+".alliance-requests");if(!r.contains(id))r.add(id);
                    data.set(root(other)+".alliance-requests",r);save();broadcast(other,"§eAlliance request from "+data.getString(root(id)+".name")+".");p.sendMessage("§aAlliance request sent.");
                } else if(args[1].equalsIgnoreCase("accept")&&data.getStringList(root(id)+".alliance-requests").contains(other)){
                    addAlliance(id,other);broadcast(id,"§aAlliance formed with "+data.getString(root(other)+".name")+".");broadcast(other,"§aAlliance formed with "+data.getString(root(id)+".name")+".");
                } else if(args[1].equalsIgnoreCase("remove")){removeAlliance(id,other);p.sendMessage("§eAlliance removed.");}
                else p.sendMessage("§c/team alliance <request|accept|remove> <team>");
                return true;
            }
            case "home" -> {
                String id = teamId(p.getUniqueId());
                if (id == null) { p.sendMessage("§cYou are not in a team."); return true; }
                long now=System.currentTimeMillis(), until=homeCooldowns.getOrDefault(p.getUniqueId(),0L);
                if(until>now){p.sendMessage("§cTeam home cooldown: "+((until-now+999)/1000)+"s.");return true;}
                String world = data.getString(root(id) + ".home.world");
                if (world == null || Bukkit.getWorld(world) == null) { p.sendMessage("§cYour team has no home set."); return true; }
                Location loc = new Location(Bukkit.getWorld(world), data.getDouble(root(id) + ".home.x"), data.getDouble(root(id) + ".home.y"), data.getDouble(root(id) + ".home.z"), (float)data.getDouble(root(id) + ".home.yaw"), (float)data.getDouble(root(id) + ".home.pitch"));
                p.teleportAsync(loc).thenAccept(success -> { if(success){homeCooldowns.put(p.getUniqueId(),System.currentTimeMillis()+HOME_COOLDOWN_MS);p.sendMessage("§aTeleported to team home. §7Cooldown: 60 seconds.");} });
                return true;
            }
            case "sethome" -> {
                String id = teamId(p.getUniqueId());
                if (id == null || !leader(p, id)) { p.sendMessage("§cOnly your team leader can set the team home."); return true; }
                Location l = p.getLocation();
                data.set(root(id) + ".home.world", l.getWorld().getName());
                data.set(root(id) + ".home.x", l.getX()); data.set(root(id) + ".home.y", l.getY()); data.set(root(id) + ".home.z", l.getZ());
                data.set(root(id) + ".home.yaw", l.getYaw()); data.set(root(id) + ".home.pitch", l.getPitch());
                save(); p.sendMessage("§aTeam home set."); return true;
            }
            default -> {
                p.sendMessage("§6/team §7| §fcreate <name>, invite <player>, accept <name>, leave, kick <player>, disband, chat, sethome, home");
                return true;
            }
        }
    }


    private ItemStack menuItem(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private void openMainMenu(Player p) {
        String id = teamId(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(null, 45, MAIN_TITLE);
        inv.setItem(4, menuItem(Material.WHITE_BANNER, "§b§lTEAM CENTER",
                "§7Manage your team from one menu.", "§7Maximum team size: §f25"));
        if (id == null) {
            inv.setItem(20, menuItem(Material.EMERALD_BLOCK, "§a§lCreate a Team",
                    "§7Start your own team.", "§eClick to enter a team name."));
            inv.setItem(24, menuItem(Material.WRITABLE_BOOK, "§e§lInvitations",
                    "§7View and accept pending team invites."));
        } else {
            String name = data.getString(root(id) + ".name", "Team");
            List<String> members = data.getStringList(root(id) + ".members");
            boolean isLeader = leader(p, id);
            inv.setItem(4, menuItem(Material.WHITE_BANNER, "§b§l" + name,
                    "§7Members: §f" + members.size() + "/" + MAX_MEMBERS,
                    "§7Role: " + (isLeader ? "§6Leader" : "§aMember")));
            inv.setItem(19, menuItem(Material.PLAYER_HEAD, "§b§lMembers",
                    "§7View everyone in your team.",
                    isLeader ? "§eClick to manage members." : "§eClick to view members."));
            inv.setItem(21, menuItem(Material.NAME_TAG, "§a§lInvite Players",
                    "§7Invite online players who are not in a team.",
                    isLeader ? "§eClick to choose a player." : "§cOnly the leader can invite."));
            inv.setItem(23, menuItem(Material.COMPASS, "§d§lTeam Home",
                    "§7Teleport to your team's home."));
            inv.setItem(25, menuItem(Material.RED_BED, "§e§lSet Team Home",
                    isLeader ? "§7Set the shared team home here." : "§cOnly the leader can set the home."));
            inv.setItem(29, menuItem(Material.FEATHER, chatMode.containsKey(p.getUniqueId()) ? "§c§lDisable Team Chat" : "§b§lEnable Team Chat",
                    "§7Toggle private team chat."));
            inv.setItem(31, menuItem(Material.WRITABLE_BOOK, "§e§lInvitations",
                    "§7View invitations sent to you."));
            inv.setItem(33, menuItem(Material.IRON_DOOR, "§c§lLeave Team",
                    isLeader ? "§7Leaders must disband the team." : "§eClick to leave your team."));
            if (isLeader) inv.setItem(40, menuItem(Material.TNT, "§4§lDisband Team",
                    "§cPermanently disband " + name + ".", "§eClick to confirm."));
        }
        if(id!=null){
            inv.setItem(10,menuItem(Material.SHIELD,"§b§lTeam Identity","§7Choose team color and banner."));
            inv.setItem(12,menuItem(Material.GOLD_INGOT,"§6§lTeam Bank","§7Balance: §a$"+data.getString(root(id)+".bank","0.00")));
            inv.setItem(14,menuItem(Material.GOLD_BLOCK,"§e§lLeaderboards","§7Richest, largest, kills and playtime."));
            inv.setItem(16,menuItem(Material.LIGHT_BLUE_BANNER,"§d§lAlliances","§7Manage allied teams."));
        }
        inv.setItem(44, menuItem(Material.BARRIER, "§cClose"));
        p.openInventory(inv);
    }

    private void openInvitesMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, INVITES_TITLE);
        ConfigurationSection invites = data.getConfigurationSection("invites." + p.getUniqueId());
        int slot = 10;
        if (invites != null) for (String id : invites.getKeys(false)) {
            long expiry = data.getLong("invites." + p.getUniqueId() + "." + id, 0L);
            String name = data.getString(root(id) + ".name");
            if (expiry < System.currentTimeMillis() || name == null) continue;
            inv.setItem(slot++, menuItem(Material.PAPER, "§a§l" + name,
                    "§7Invitation expires in " + Math.max(1, (expiry - System.currentTimeMillis()) / 1000) + "s.",
                    "§eClick to accept."));
            if (slot == 17) break;
        }
        inv.setItem(22, menuItem(Material.ARROW, "§eBack"));
        inv.setItem(26, menuItem(Material.BARRIER, "§cClose"));
        p.openInventory(inv);
    }

    private void openInvitePlayers(Player p) {
        String id = teamId(p.getUniqueId());
        if (id == null || !leader(p, id)) { p.sendMessage("§cOnly your team leader can invite players."); return; }
        Inventory inv = Bukkit.createInventory(null, 54, INVITE_PLAYERS_TITLE);
        int slot = 0;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.equals(p) || teamId(target.getUniqueId()) != null) continue;
            inv.setItem(slot++, menuItem(Material.PLAYER_HEAD, "§a" + target.getName(),
                    "§7Click to invite this player."));
            if (slot >= 45) break;
        }
        inv.setItem(49, menuItem(Material.ARROW, "§eBack"));
        inv.setItem(53, menuItem(Material.BARRIER, "§cClose"));
        p.openInventory(inv);
    }

    private void openMembersMenu(Player p) {
        String id = teamId(p.getUniqueId());
        if (id == null) { openMainMenu(p); return; }
        Inventory inv = Bukkit.createInventory(null, 54, MEMBERS_TITLE);
        List<String> members = data.getStringList(root(id) + ".members");
        int slot = 0;
        for (String raw : members) {
            try {
                UUID uuid = UUID.fromString(raw);
                OfflinePlayer member = Bukkit.getOfflinePlayer(uuid);
                String name = member.getName() == null ? "Unknown" : member.getName();
                boolean isLeader = uuid.toString().equals(data.getString(root(id) + ".leader"));
                inv.setItem(slot++, menuItem(Material.PLAYER_HEAD, (isLeader ? "§6★ " : "§f") + name,
                        isLeader ? "§6Team Leader" : "§7Team Member",
                        leader(p, id) && !uuid.equals(p.getUniqueId()) ? "§cClick to remove this member." : "§7"));
                if (slot >= 45) break;
            } catch (IllegalArgumentException ignored) {}
        }
        inv.setItem(49, menuItem(Material.ARROW, "§eBack"));
        inv.setItem(53, menuItem(Material.BARRIER, "§cClose"));
        p.openInventory(inv);
    }

    private void openConfirmMenu(Player p, String action) {
        confirmActions.put(p.getUniqueId(), action);
        Inventory inv = Bukkit.createInventory(null, 27, CONFIRM_TITLE);
        inv.setItem(11, menuItem(Material.LIME_CONCRETE, "§a§lConfirm",
                "§7Proceed with this action."));
        inv.setItem(15, menuItem(Material.RED_CONCRETE, "§c§lCancel",
                "§7Return to the team menu."));
        p.openInventory(inv);
    }

    @EventHandler
    public void onTeamMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        String title = event.getView().getTitle();
        if (!title.equals(MAIN_TITLE) && !title.equals(INVITES_TITLE)
                && !title.equals(INVITE_PLAYERS_TITLE) && !title.equals(MEMBERS_TITLE)
                && !title.equals(CONFIRM_TITLE) && !title.equals(BANK_TITLE) && !title.equals(IDENTITY_TITLE)
                && !title.equals(LEADERBOARD_TITLE) && !title.startsWith(LEADERBOARD_PREFIX) && !title.equals(ALLIANCES_TITLE) && !title.equals("§8✦ Team Banner")) return;
        event.setCancelled(true);
        if (event.getCurrentItem() == null || !event.getCurrentItem().hasItemMeta()) return;
        String name = event.getCurrentItem().getItemMeta().getDisplayName();
        int slot = event.getRawSlot();
        if (title.equals(MAIN_TITLE)) {
            String id = teamId(p.getUniqueId());
            if (id == null) {
                if (slot == 20) {
                    awaitingTeamName.add(p.getUniqueId());
                    p.closeInventory();
                    p.sendMessage("§b§lTEAM SETUP §8» §7Type your new team name in chat (3–16 characters). Type §ccancel §7to stop.");
                } else if (slot == 24) openInvitesMenu(p);
            } else {
                if(slot==10)openIdentityMenu(p);
                else if(slot==12)openBankMenu(p);
                else if(slot==14)openLeaderboard(p);
                else if(slot==16)openAlliancesMenu(p);
                else if (slot == 19) openMembersMenu(p);
                else if (slot == 21) openInvitePlayers(p);
                else if (slot == 23) command(p, new String[]{"home"});
                else if (slot == 25) command(p, new String[]{"sethome"});
                else if (slot == 29) { command(p, new String[]{"chat"}); openMainMenu(p); }
                else if (slot == 31) openInvitesMenu(p);
                else if (slot == 33 && !leader(p, id)) openConfirmMenu(p, "leave");
                else if (slot == 40 && leader(p, id)) openConfirmMenu(p, "disband");
            }
            if (slot == 44) p.closeInventory();
        } else if (title.equals(INVITES_TITLE)) {
            if (slot == 22) openMainMenu(p);
            else if (slot == 26) p.closeInventory();
            else if (event.getCurrentItem().getType() == Material.PAPER) {
                String team = name.substring(4);
                command(p, new String[]{"accept", team});
                openMainMenu(p);
            }
        } else if (title.equals(INVITE_PLAYERS_TITLE)) {
            if (slot == 49) openMainMenu(p);
            else if (slot == 53) p.closeInventory();
            else if (event.getCurrentItem().getType() == Material.PLAYER_HEAD) {
                String target = name.replace("§a", "");
                command(p, new String[]{"invite", target});
                openInvitePlayers(p);
            }
        } else if (title.equals(MEMBERS_TITLE)) {
            if (slot == 49) openMainMenu(p);
            else if (slot == 53) p.closeInventory();
            else if (event.getCurrentItem().getType() == Material.PLAYER_HEAD) {
                String target = name.replace("§6★ ", "").replace("§f", "");
                String id = teamId(p.getUniqueId());
                if (id != null && leader(p, id) && !target.equalsIgnoreCase(p.getName()))
                    openConfirmMenu(p, "kick:" + target);
            }
        } else if(title.equals(BANK_TITLE)){
            if(slot==22)openMainMenu(p);
            else if(slot==11){bankInput.put(p.getUniqueId(),"deposit");p.closeInventory();p.sendMessage("§eType deposit amount in chat (or cancel).");}
            else if(slot==15&&leader(p,teamId(p.getUniqueId()))){bankInput.put(p.getUniqueId(),"withdraw");p.closeInventory();p.sendMessage("§eType withdrawal amount in chat (or cancel).");}
            else if(slot==13)showBankHistory(p);
        } else if(title.equals(IDENTITY_TITLE)){
            if(slot==22)openMainMenu(p);
            else if(slot>=0&&slot<16&&leader(p,teamId(p.getUniqueId()))){
                String[] c={"§f","§6","§d","§b","§e","§a","§d","§8","§7","§3","§5","§9","§6","§2","§c","§0"};
                data.set(root(teamId(p.getUniqueId()))+".color",c[slot]);save();openIdentityMenu(p);
            } else if(slot==25)openBannerMenu(p);
        } else if(title.equals("§8✦ Team Banner")){
            if(slot==22)openIdentityMenu(p);
            else if(slot>=0&&slot<16&&leader(p,teamId(p.getUniqueId()))){data.set(root(teamId(p.getUniqueId()))+".banner",event.getCurrentItem().getType().name());save();openIdentityMenu(p);}
        } else if(title.equals(LEADERBOARD_TITLE)){
            if(slot==49||slot==22)openMainMenu(p);
            else if(slot==20)openLeaderboardCategory(p,0);
            else if(slot==22)openLeaderboardCategory(p,1);
            else if(slot==24)openLeaderboardCategory(p,2);
            else if(slot==40)openLeaderboardCategory(p,3);
        } else if(title.startsWith(LEADERBOARD_PREFIX)){
            if(slot==49)openLeaderboard(p);
        } else if(title.equals(ALLIANCES_TITLE)){
            if(slot==49||slot==22)openMainMenu(p);
            else if(event.getCurrentItem().getType()==Material.PAPER) {
                String requested=event.getCurrentItem().getItemMeta().getDisplayName().replace("§eRequest: ","");
                command(p,new String[]{"alliance","accept",requested});openAlliancesMenu(p);
            } else if(title.equals(ALLIANCES_TITLE)&&slot==31){p.closeInventory();p.sendMessage("§e/team alliance request <team> | accept <team> | remove <team>");}
        } else if (title.equals(CONFIRM_TITLE)) {
            String action = confirmActions.remove(p.getUniqueId());
            if (slot == 11 && action != null) {
                if (action.equals("leave")) command(p, new String[]{"leave"});
                else if (action.equals("disband")) command(p, new String[]{"disband"});
                else if (action.startsWith("kick:")) command(p, new String[]{"kick", action.substring(5)});
            }
            openMainMenu(p);
        }
    }

    private String findTeam(String name) {
        ConfigurationSection teams = data.getConfigurationSection("teams");
        if (teams == null) return null;
        for (String id : teams.getKeys(false))
            if (data.getString(root(id) + ".name", "").equalsIgnoreCase(name)) return id;
        return null;
    }

    private void removeMember(String id, UUID member) {
        List<String> members = data.getStringList(root(id) + ".members");
        members.remove(member.toString());
        data.set(root(id) + ".members", members);
        save();
    }

    private void broadcast(String id, String message) {
        for (String raw : data.getStringList(root(id) + ".members")) {
            try { Player online = Bukkit.getPlayer(UUID.fromString(raw)); if (online != null) online.sendMessage("§8[§bTeam§8] " + message); }
            catch (IllegalArgumentException ignored) {}
        }
    }

    private void showInfo(Player p) {
        String id = teamId(p.getUniqueId());
        if (id == null) { p.sendMessage("§6§lTeam §8» §7You are not in a team. Create one with §f/team create <name>§7."); return; }
        p.sendMessage("§8§m------------------------------");
        p.sendMessage("§b§l" + data.getString(root(id) + ".name") + " §8| §f" + data.getStringList(root(id) + ".members").size() + "/" + MAX_MEMBERS);
        OfflinePlayer leader = Bukkit.getOfflinePlayer(UUID.fromString(data.getString(root(id) + ".leader")));
        p.sendMessage("§7Leader: §f" + (leader.getName() == null ? "Unknown" : leader.getName()));
        p.sendMessage("§7Members:");
        for (String raw : data.getStringList(root(id) + ".members")) {
            try { OfflinePlayer member = Bukkit.getOfflinePlayer(UUID.fromString(raw)); p.sendMessage(" §8• §f" + (member.getName() == null ? raw : member.getName())); }
            catch (IllegalArgumentException ignored) {}
        }
        p.sendMessage("§7Bank: §6" + data.getString(root(id) + ".bank", "0.00") + " §8| §7Use §f/team chat §7for private chat.");
        p.sendMessage("§8§m------------------------------");
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeamChat(AsyncPlayerChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        if(bankInput.containsKey(playerId)){
            event.setCancelled(true);String input=event.getMessage().trim();String action=bankInput.remove(playerId);
            Bukkit.getScheduler().runTask(plugin,()->{Player pl=Bukkit.getPlayer(playerId);if(pl==null)return;if(input.equalsIgnoreCase("cancel")){pl.sendMessage("§7Cancelled.");return;}command(pl,new String[]{action,input});openBankMenu(pl);});
            return;
        }
        if (awaitingTeamName.remove(playerId)) {
            event.setCancelled(true);
            String input = event.getMessage().trim();
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player player = Bukkit.getPlayer(playerId);
                if (player == null) return;
                if (input.equalsIgnoreCase("cancel")) { player.sendMessage("§7Team creation cancelled."); return; }
                command(player, new String[]{"create", input});
                openMainMenu(player);
            });
            return;
        }
        String id = chatMode.get(playerId);
        if (id == null) return;
        event.setCancelled(true);
        String teamName = data.getString(root(id) + ".name", "Team");
        String message = "§8[§b" + teamName + "§8] §f" + event.getPlayer().getName() + " §8» §7" + event.getMessage();
        for (String raw : data.getStringList(root(id) + ".members")) {
            try { Player recipient = Bukkit.getPlayer(UUID.fromString(raw)); if (recipient != null) recipient.sendMessage(message); }
            catch (IllegalArgumentException ignored) {}
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = event.getDamager() instanceof Player p ? p : null;
        if (attacker == null && event.getDamager() instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof Player p) attacker = p;
        if (attacker != null) {
            String a = teamId(attacker.getUniqueId());
            String v=teamId(victim.getUniqueId());
            if (a != null && a.equals(v)) {
                // Team members cannot damage each other; the team leader may.
                if (!leader(attacker, a)) event.setCancelled(true);
            } else if (a != null && v != null && data.getStringList(root(a) + ".alliances").contains(v)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent e){joinedAt.put(e.getPlayer().getUniqueId(),System.currentTimeMillis());}
    @EventHandler
    public void onQuit(PlayerQuitEvent e){
        chatMode.remove(e.getPlayer().getUniqueId());Long start=joinedAt.remove(e.getPlayer().getUniqueId());String id=teamId(e.getPlayer().getUniqueId());
        if(start!=null&&id!=null){data.set(root(id)+".playtime-ms",data.getLong(root(id)+".playtime-ms",0L)+System.currentTimeMillis()-start);save();}
    }
    @EventHandler
    public void onTeamKill(org.bukkit.event.entity.PlayerDeathEvent e){
        Player killer=e.getEntity().getKiller();if(killer==null)return;String id=teamId(killer.getUniqueId());
        if(id!=null&&!id.equals(teamId(e.getEntity().getUniqueId()))){data.set(root(id)+".kills",data.getInt(root(id)+".kills",0)+1);save();}
    }
    private void changeBank(String id,Player p,BigDecimal amount,boolean deposit){
        BreezyCorePlugin core=(BreezyCorePlugin)plugin;BigDecimal bank=new BigDecimal(data.getString(root(id)+".bank","0.00"));
        if(deposit){if(!core.teamWithdrawMoney(p.getUniqueId(),amount)){p.sendMessage("§cNot enough Money.");return;}bank=bank.add(amount);data.set(root(id)+".bank",bank.toPlainString());p.sendMessage("§aDeposited $"+amount.toPlainString()+".");addBankHistory(id,p,"DEPOSIT",amount);}
        else{if(bank.compareTo(amount)<0){p.sendMessage("§cInsufficient team bank funds.");return;}bank=bank.subtract(amount);data.set(root(id)+".bank",bank.toPlainString());core.teamCreditMoney(p.getUniqueId(),amount);p.sendMessage("§aWithdrew $"+amount.toPlainString()+".");addBankHistory(id,p,"WITHDRAW",amount);}
        save();
    }
    private void addBankHistory(String id,Player p,String action,BigDecimal amount){
        List<String> h=data.getStringList(root(id)+".bank-history");h.add(0,System.currentTimeMillis()+"|"+action+"|"+p.getName()+"|"+amount.toPlainString());if(h.size()>50)h=new ArrayList<>(h.subList(0,50));data.set(root(id)+".bank-history",h);
    }
    private void showBankHistory(Player p){
        String id=teamId(p.getUniqueId());if(id==null)return;p.closeInventory();p.sendMessage("§6§lTEAM BANK HISTORY");
        for(String row:data.getStringList(root(id)+".bank-history").stream().limit(10).toList()){String[] a=row.split("\\|",4);if(a.length==4)p.sendMessage("§7"+a[2]+" §f"+a[1]+" §a$"+a[3]);}
    }
    private void addAlliance(String a,String b){
        List<String>x=data.getStringList(root(a)+".alliances"),y=data.getStringList(root(b)+".alliances");if(!x.contains(b))x.add(b);if(!y.contains(a))y.add(a);
        data.set(root(a)+".alliances",x);data.set(root(b)+".alliances",y);List<String>r=data.getStringList(root(a)+".alliance-requests");r.remove(b);data.set(root(a)+".alliance-requests",r);save();
    }
    private void removeAlliance(String a,String b){List<String>x=data.getStringList(root(a)+".alliances"),y=data.getStringList(root(b)+".alliances");x.remove(b);y.remove(a);data.set(root(a)+".alliances",x);data.set(root(b)+".alliances",y);save();}
    private void openBankMenu(Player p){
        String id=teamId(p.getUniqueId());if(id==null)return;Inventory inv=Bukkit.createInventory(null,27,BANK_TITLE);
        inv.setItem(4,menuItem(Material.GOLD_BLOCK,"§6§lTEAM BANK","§7Balance: §a$"+data.getString(root(id)+".bank","0.00")));
        inv.setItem(11,menuItem(Material.EMERALD,"§a§lDeposit","§7Deposit your Money."));inv.setItem(13,menuItem(Material.BOOK,"§e§lTransaction History"));
        if(leader(p,id))inv.setItem(15,menuItem(Material.GOLD_INGOT,"§6§lWithdraw","§7Leader only."));inv.setItem(22,menuItem(Material.ARROW,"§eBack"));p.openInventory(inv);
    }
    private void openIdentityMenu(Player p){
        String id=teamId(p.getUniqueId());if(id==null)return;Inventory inv=Bukkit.createInventory(null,36,IDENTITY_TITLE);
        Material[] d={Material.WHITE_DYE,Material.ORANGE_DYE,Material.MAGENTA_DYE,Material.LIGHT_BLUE_DYE,Material.YELLOW_DYE,Material.LIME_DYE,Material.PINK_DYE,Material.GRAY_DYE,Material.LIGHT_GRAY_DYE,Material.CYAN_DYE,Material.PURPLE_DYE,Material.BLUE_DYE,Material.BROWN_DYE,Material.GREEN_DYE,Material.RED_DYE,Material.BLACK_DYE};
        String[] n={"White","Orange","Magenta","Light Blue","Yellow","Lime","Pink","Gray","Light Gray","Cyan","Purple","Blue","Brown","Green","Red","Black"};
        for(int i=0;i<16;i++)inv.setItem(i,menuItem(d[i],"§f"+n[i],"§7Choose team color."));inv.setItem(25,menuItem(Material.WHITE_BANNER,"§b§lChoose Banner"));inv.setItem(22,menuItem(Material.ARROW,"§eBack"));p.openInventory(inv);
    }
    private void openBannerMenu(Player p){
        Inventory inv=Bukkit.createInventory(null,27,"§8✦ Team Banner");Material[] b={Material.WHITE_BANNER,Material.ORANGE_BANNER,Material.MAGENTA_BANNER,Material.LIGHT_BLUE_BANNER,Material.YELLOW_BANNER,Material.LIME_BANNER,Material.PINK_BANNER,Material.GRAY_BANNER,Material.LIGHT_GRAY_BANNER,Material.CYAN_BANNER,Material.PURPLE_BANNER,Material.BLUE_BANNER,Material.BROWN_BANNER,Material.GREEN_BANNER,Material.RED_BANNER,Material.BLACK_BANNER};
        for(int i=0;i<16;i++)inv.setItem(i,menuItem(b[i],"§f"+b[i].name().replace("_BANNER","").replace('_',' '),"§7Select banner."));inv.setItem(22,menuItem(Material.ARROW,"§eBack"));p.openInventory(inv);
    }
    private static final String LEADERBOARD_PREFIX = "§8✦ Top Teams: ";
    private static final String[] LEADERBOARD_KEYS = {"bank","members","kills","playtime-ms"};
    private static final String[] LEADERBOARD_NAMES = {"Richest Teams","Most Members","Most Kills","Most Playtime"};
    private static final Material[] LEADERBOARD_MATERIALS = {Material.GOLD_INGOT,Material.PLAYER_HEAD,Material.DIAMOND_SWORD,Material.CLOCK};
    private void openLeaderboard(Player p){
        Inventory inv=Bukkit.createInventory(null,54,LEADERBOARD_TITLE);
        inv.setItem(4,menuItem(Material.NETHER_STAR,"§b§lTEAM LEADERBOARDS","§7Choose a category to view."));
        int[] slots={20,22,24,40};
        for(int i=0;i<4;i++) inv.setItem(slots[i],menuItem(LEADERBOARD_MATERIALS[i],"§e§l"+LEADERBOARD_NAMES[i],"§7Open a dedicated team ranking page.","§eClick to view."));
        inv.setItem(49,menuItem(Material.ARROW,"§eBack"));p.openInventory(inv);
    }
    private void openLeaderboardCategory(Player p,int category){
        String key=LEADERBOARD_KEYS[category];
        String title=LEADERBOARD_PREFIX+LEADERBOARD_NAMES[category];
        Inventory inv=Bukkit.createInventory(null,54,title);
        ConfigurationSection sec=data.getConfigurationSection("teams");
        List<String> ids=sec==null?new ArrayList<>():new ArrayList<>(sec.getKeys(false));
        ids.sort((a,b)->compareMetric(b,a,key));
        int[] slots={10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43,46,47,48,50,51,52};
        int rank=1;
        for(String id:ids.stream().limit(slots.length).toList()){
            String teamName=data.getString(root(id)+".name","Unknown");
            Material icon=LEADERBOARD_MATERIALS[category];
            inv.setItem(slots[rank-1],menuItem(icon,"§e§l#"+rank+" §f"+teamName,
                    "§8━━━━━━━━━━━━━━━━","§7Ranking: §f"+LEADERBOARD_NAMES[category],
                    "§7Value: §a"+metricValue(id,key),"§7Members: §f"+data.getStringList(root(id)+".members").size()+"/"+MAX_MEMBERS));
            rank++;
        }
        if(rank==1) inv.setItem(22,menuItem(Material.BARRIER,"§cNo teams yet."));
        inv.setItem(49,menuItem(Material.ARROW,"§eBack to Leaderboards"));
        p.openInventory(inv);
    }
    private int compareMetric(String a,String b,String k){return switch(k){case "bank"->new BigDecimal(data.getString(root(a)+".bank","0")).compareTo(new BigDecimal(data.getString(root(b)+".bank","0")));case "members"->Integer.compare(data.getStringList(root(a)+".members").size(),data.getStringList(root(b)+".members").size());case "kills"->Integer.compare(data.getInt(root(a)+".kills",0),data.getInt(root(b)+".kills",0));default->Long.compare(data.getLong(root(a)+".playtime-ms",0L),data.getLong(root(b)+".playtime-ms",0L));};}
    private String metricValue(String id,String k){return switch(k){case "bank"->"$"+data.getString(root(id)+".bank","0.00");case "members"->data.getStringList(root(id)+".members").size()+" members";case "kills"->data.getInt(root(id)+".kills",0)+" kills";default->data.getLong(root(id)+".playtime-ms",0L)/3600000L+"h";};}
    private void openAlliancesMenu(Player p){
        String id=teamId(p.getUniqueId());if(id==null)return;Inventory inv=Bukkit.createInventory(null,54,ALLIANCES_TITLE);int slot=10;
        for(String ally:data.getStringList(root(id)+".alliances")){String name=data.getString(root(ally)+".name");if(name!=null&&slot<45)inv.setItem(slot++,menuItem(Material.LIGHT_BLUE_BANNER,"§b"+name,"§7Allied team"));}
        for(String req:data.getStringList(root(id)+".alliance-requests")){String name=data.getString(root(req)+".name");if(name!=null&&slot<45)inv.setItem(slot++,menuItem(Material.PAPER,"§eRequest: "+name,"§7/team alliance accept "+name));}
        if(slot==10)inv.setItem(22,menuItem(Material.PAPER,"§7No alliances yet."));inv.setItem(31,menuItem(Material.NAME_TAG,"§e§lAlliance Commands","§7/team alliance request <team>","§7/team alliance accept <team>","§7/team alliance remove <team>"));inv.setItem(49,menuItem(Material.ARROW,"§eBack"));p.openInventory(inv);
    }
}
