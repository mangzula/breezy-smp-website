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
            suggestions.addAll(List.of("info", "create", "invite", "accept", "leave", "kick", "disband", "chat", "sethome", "home"));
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
            showInfo(p);
            return true;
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
                data.set(root(id) + ".created", System.currentTimeMillis());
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
            case "deposit" -> {
                if (args.length != 2) { p.sendMessage("§cUsage: /team deposit <amount>"); return true; }
                String id = teamId(p.getUniqueId());
                if (id == null) { p.sendMessage("§cYou are not in a team."); return true; }
                BigDecimal amount;
                try { amount = new BigDecimal(args[1]); } catch (NumberFormatException ex) { p.sendMessage("§cEnter a valid amount."); return true; }
                if (amount.scale() > 2 || amount.signum() <= 0) { p.sendMessage("§cAmount must be positive with up to 2 decimals."); return true; }
                p.sendMessage("§eTeam bank deposits will be connected to BreezyCore's Money balance in the next economy integration pass; no money was moved.");
                return true;
            }
            case "home" -> {
                String id = teamId(p.getUniqueId());
                if (id == null) { p.sendMessage("§cYou are not in a team."); return true; }
                String world = data.getString(root(id) + ".home.world");
                if (world == null || Bukkit.getWorld(world) == null) { p.sendMessage("§cYour team has no home set."); return true; }
                Location loc = new Location(Bukkit.getWorld(world), data.getDouble(root(id) + ".home.x"), data.getDouble(root(id) + ".home.y"), data.getDouble(root(id) + ".home.z"), (float)data.getDouble(root(id) + ".home.yaw"), (float)data.getDouble(root(id) + ".home.pitch"));
                p.teleportAsync(loc);
                p.sendMessage("§aTeleported to your team home.");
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
        String id = chatMode.get(event.getPlayer().getUniqueId());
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
            if (a != null && a.equals(teamId(victim.getUniqueId()))) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { chatMode.remove(event.getPlayer().getUniqueId()); }
}
