package net.breezysmp.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class ChamberService implements Listener {
    private static final String WORLD_NAME = "BreezyChamber";
    private static final int MINED_TO_RELEASE = 250;
    private static final int MIN_X = -5, MAX_X = 5, MIN_Y = 95, MAX_Y = 105, MIN_Z = -5, MAX_Z = 5;
    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Set<UUID> internalTeleports = new HashSet<>();
    private final Set<UUID> active = new HashSet<>();

    public ChamberService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "chambers.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        var section = data.getConfigurationSection("sessions");
        if (section != null) active.addAll(section.getKeys(false).stream().map(k -> {
            try { return UUID.fromString(k); } catch (IllegalArgumentException ex) { return null; }
        }).filter(Objects::nonNull).toList());
    }

    public void enable() {
        World world = chamberWorld();
        if (world != null) {
            world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
            world.setStorm(false);
            world.setTime(18000L);
        }
        for (UUID id : new HashSet<>(active)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) Bukkit.getScheduler().runTask(plugin, () -> sendToChamber(p));
        }
    }

    public boolean command(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§c/chamber <start|visit|status|release|appeal|appeals>");
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("appeal")) {
            if (!(sender instanceof Player p) || args.length < 2) {
                sender.sendMessage("§eUsage: /chamber appeal <reason>");
                return true;
            }
            String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            if (reason.length() > 300) reason = reason.substring(0, 300);
            String key = "appeals." + p.getUniqueId();
            data.set(key + ".player", p.getName());
            data.set(key + ".reason", reason);
            data.set(key + ".time", System.currentTimeMillis());
            save();
            p.sendMessage("§aYour appeal was recorded. Staff will review it.");
            return true;
        }
        if (!sender.hasPermission("breezycore.chamber")) {
            sender.sendMessage("§cNo permission.");
            return true;
        }
        if (sub.equals("start")) {
            if (args.length != 2) { sender.sendMessage("§e/chamber start <online-player>"); return true; }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) { sender.sendMessage("§cThat player must be online."); return true; }
            if (active.contains(target.getUniqueId())) { sender.sendMessage("§cThat player is already in the chamber."); return true; }
            World world = chamberWorld();
            if (world == null) { sender.sendMessage("§cThe chamber dimension could not be loaded."); return true; }
            buildRoom(world);
            String root = "sessions." + target.getUniqueId();
            data.set(root + ".name", target.getName());
            data.set(root + ".started", System.currentTimeMillis());
            data.set(root + ".mined", 0);
            data.set(root + ".world", WORLD_NAME);
            active.add(target.getUniqueId());
            save();
            clearEscapeItems(target);
            sendToChamber(target);
            if (sender instanceof Player staff) safeTeleport(staff, chamberSpawn(world).clone().add(2, 0, 0));
            sender.sendMessage("§a" + target.getName() + " was sent to the X-ray review chamber.");
            target.sendMessage("§c§lBREEZY SMP — X-RAY REVIEW");
            target.sendMessage("§7Review reason: suspected X-ray mining.");
            target.sendMessage("§7Punishment: mine 250 obsidian blocks in this separate review dimension.");
            target.sendMessage("§aEarly release: mine all 250 blocks. §7No countdown timer.");
            target.sendMessage("§eAppeal: §f/chamber appeal <reason> §7— staff can review your appeal.");
            target.sendMessage("§cTeleports, pearls, portals, and other escape routes are disabled.");
            if (sender instanceof Player staff) {
                staff.sendMessage("§6CASE BRIEF §7— Explain the X-ray evidence, the 250-obsidian review, and the appeal command.");
                staff.sendMessage("§7Player: §f" + target.getName() + " §8| §7Appeal review: §f/chamber appeals");
            }
            return true;
        }
        if (sub.equals("visit")) {
            if (args.length != 2) { sender.sendMessage("§e/chamber visit <player>"); return true; }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null || !active.contains(target.getUniqueId())) { sender.sendMessage("§cThat player is not online in the chamber."); return true; }
            if (sender instanceof Player staff) safeTeleport(staff, target.getLocation());
            sender.sendMessage("§aTeleported to " + target.getName() + " in the chamber.");
            return true;
        }
        if (sub.equals("status")) {
            if (args.length != 2) { sender.sendMessage("§e/chamber status <player>"); return true; }
            UUID id = findSession(args[1]);
            if (id == null) { sender.sendMessage("§cNo active chamber session found."); return true; }
            sender.sendMessage("§6" + data.getString("sessions." + id + ".name", args[1]) + " §7— §f"
                    + data.getInt("sessions." + id + ".mined") + "/" + MINED_TO_RELEASE + " obsidian mined.");
            return true;
        }
        if (sub.equals("release")) {
            if (args.length != 2) { sender.sendMessage("§e/chamber release <player>"); return true; }
            UUID id = findSession(args[1]);
            if (id == null) { sender.sendMessage("§cNo active chamber session found."); return true; }
            release(id, "Staff released you from the chamber.");
            sender.sendMessage("§aReleased " + data.getString("sessions." + id + ".name", args[1]) + ".");
            return true;
        }
        if (sub.equals("appeals")) {
            var section = data.getConfigurationSection("appeals");
            if (section == null || section.getKeys(false).isEmpty()) { sender.sendMessage("§7No appeals recorded."); return true; }
            for (String id : section.getKeys(false))
                sender.sendMessage("§e" + data.getString("appeals." + id + ".player", id) + "§7: " + data.getString("appeals." + id + ".reason", ""));
            return true;
        }
        sender.sendMessage("§c/chamber <start|visit|status|release|appeal|appeals>");
        return true;
    }

    private UUID findSession(String name) {
        for (UUID id : active) if (data.getString("sessions." + id + ".name", "").equalsIgnoreCase(name)) return id;
        return null;
    }
    private World chamberWorld() {
        World world = Bukkit.getWorld(WORLD_NAME);
        if (world == null) world = new WorldCreator(WORLD_NAME).environment(World.Environment.NORMAL).createWorld();
        return world;
    }
    private Location chamberSpawn(World world) { return new Location(world, 0.5, 100, 0.5); }
    private void buildRoom(World world) {
        for (int x = MIN_X; x <= MAX_X; x++) for (int y = MIN_Y; y <= MAX_Y; y++) for (int z = MIN_Z; z <= MAX_Z; z++) {
            boolean shell = x == MIN_X || x == MAX_X || y == MIN_Y || y == MAX_Y || z == MIN_Z || z == MAX_Z;
            Block block = world.getBlockAt(x, y, z);
            block.setType(shell ? Material.OBSIDIAN : Material.AIR, false);
        }
        world.setSpawnLocation(0, 100, 0);
    }
    private void safeTeleport(Player player, Location location) {
        internalTeleports.add(player.getUniqueId());
        player.teleport(location);
        Bukkit.getScheduler().runTask(plugin, () -> internalTeleports.remove(player.getUniqueId()));
    }
    private void sendToChamber(Player player) {
        World world = chamberWorld();
        if (world == null) return;
        safeTeleport(player, chamberSpawn(world));
        clearEscapeItems(player);
    }
    private void clearEscapeItems(Player player) {
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (item != null && item.getType() == Material.ENDER_PEARL) player.getInventory().setItem(i, null);
        }
    }
    private void release(UUID id, String message) {
        active.remove(id);
        data.set("sessions." + id, null);
        save();
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            World world = Bukkit.getWorld(plugin.getConfig().getString("spawn-world", "world"));
            if (world == null && !Bukkit.getWorlds().isEmpty()) world = Bukkit.getWorlds().get(0);
            if (world != null) safeTeleport(player, world.getSpawnLocation());
            player.sendMessage("§a" + message);
        }
    }
    private void save() {
        try { data.save(file); } catch (IOException ex) { plugin.getLogger().severe("Could not save chambers.yml: " + ex.getMessage()); }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (active.contains(event.getPlayer().getUniqueId()) && !internalTeleports.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!active.contains(event.getPlayer().getUniqueId())) return;
        String command = event.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
        if (Set.of("/spawn", "/home", "/tpa", "/tpahere", "/tpaccept", "/tpdeny", "/rtp", "/back", "/warp", "/wild", "/hub", "/server", "/lobby").contains(command)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cTeleport commands are disabled while you are in the X-ray review chamber.");
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPearl(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof EnderPearl pearl && pearl.getShooter() instanceof Player p && active.contains(p.getUniqueId())) {
            event.setCancelled(true);
            p.getInventory().remove(Material.ENDER_PEARL);
            p.sendMessage("§cEnder pearls are disabled in the chamber.");
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        if (!active.contains(id)) return;
        Block b = event.getBlock();
        if (!b.getWorld().getName().equals(WORLD_NAME) || b.getType() != Material.OBSIDIAN
                || b.getX() < MIN_X || b.getX() > MAX_X || b.getY() < MIN_Y || b.getY() > MAX_Y
                || b.getZ() < MIN_Z || b.getZ() > MAX_Z) {
            event.setCancelled(true); return;
        }
        String root = "sessions." + id;
        int mined = data.getInt(root + ".mined") + 1;
        data.set(root + ".mined", mined);
        save();
        if (mined == 50 || mined == 100 || mined == 150 || mined == 200) {
            p.sendTitle("§6" + mined + " / " + MINED_TO_RELEASE, "§7Keep mining to earn early release", 5, 35, 10);
        }
        if (mined >= MINED_TO_RELEASE) {
            p.sendTitle("§a§lCHAMBER CLEARED", "§7You mined 250 obsidian. Early release earned.", 5, 50, 15);
            Bukkit.getScheduler().runTask(plugin, () -> release(id, "You mined 250 obsidian and earned early release."));
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (active.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (active.contains(event.getPlayer().getUniqueId()) && event.getItem() != null
                && (event.getItem().getType() == Material.CHORUS_FRUIT || event.getItem().getType() == Material.ENDER_PEARL))
            event.setCancelled(true);
    }
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (active.contains(event.getPlayer().getUniqueId())) Bukkit.getScheduler().runTaskLater(plugin, () -> sendToChamber(event.getPlayer()), 10L);
    }
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!active.contains(event.getPlayer().getUniqueId())) return;
        World world = chamberWorld();
        if (world != null) event.setRespawnLocation(chamberSpawn(world));
    }
}
