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
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.entity.Projectile;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class ChamberService implements Listener {
    private static final String WORLD_NAME = "BreezyChamber";
    private static final int MINED_TO_RELEASE = 250;
    private static final int MIN_X = -50, MAX_X = 49, MIN_Y = 100, MAX_Y = 199, MIN_Z = -50, MAX_Z = 49;
    private static final int WALL_THICKNESS = 3;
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
            int cell = data.getInt("sessions." + id + ".cell", 0);
            buildFloor(world, cellOriginX(cell), cellOriginZ(cell));
            Player p = Bukkit.getPlayer(id);
            if (p != null) Bukkit.getScheduler().runTask(plugin, () -> sendToChamber(p));
        }
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : active) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    p.setFoodLevel(20);
                    p.setSaturation(20.0f);
                    p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false, false));
                    p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 60, 4, true, false, false));
                }
            }
        }, 20L, 20L);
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
            int cell = findFreeCell();
            String root = "sessions." + target.getUniqueId();
            data.set(root + ".cell", cell);
            data.set(root + ".staff", sender instanceof Player staff ? staff.getUniqueId().toString() : null);
            buildRoom(world, cellOriginX(cell), cellOriginZ(cell));
            data.set(root + ".name", target.getName());
            data.set(root + ".started", System.currentTimeMillis());
            data.set(root + ".mined", 0);
            data.set(root + ".world", WORLD_NAME);
            saveInventory(target);
            active.add(target.getUniqueId());
            save();
            stripInventory(target);
            sendToChamber(target);
            if (sender instanceof Player staff) safeTeleport(staff, chamberSpawn(world, target.getUniqueId()).clone().add(2, 0, 0));
            sender.sendMessage("§a" + target.getName() + " was sent to the X-ray review chamber.");
            target.sendMessage("§c§lBREEZY SMP — X-RAY REVIEW");
            target.sendMessage("§7Review reason: suspected X-ray mining.");
            target.sendMessage("§7Review: mine any 250 obsidian blocks from the sealed chamber shell to earn release.");
            target.sendMessage("§7The chamber extends 50 blocks in every horizontal direction and 50 blocks below your spawn.");
            target.sendMessage("§7Your original items are secured; ores are removed when released.");
            target.sendMessage("§7You receive an unbreakable Efficiency V / Unbreaking XV pickaxe.");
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
    private int findFreeCell() {
        Set<Integer> occupied = new HashSet<>();
        for (UUID id : active) occupied.add(data.getInt("sessions." + id + ".cell", 0));
        int cell = 0;
        while (occupied.contains(cell)) cell++;
        return cell;
    }
    private int cellOriginX(int cell) { return (cell % 8) * 128; }
    private int cellOriginZ(int cell) { return (cell / 8) * 128; }
    private Location chamberSpawn(World world, UUID id) {
        int cell = data.getInt("sessions." + id + ".cell", 0);
        return new Location(world, cellOriginX(cell), 150, cellOriginZ(cell));
    }
    private void buildRoom(World world, int originX, int originZ) {
        // Build a fully sealed 100x100x100 room with a three-block-thick obsidian shell.
        // Only shell blocks are touched; the interior remains untouched air.
        int minX = originX + MIN_X, maxX = originX + MAX_X;
        int minZ = originZ + MIN_Z, maxZ = originZ + MAX_Z;
        for (int y = MIN_Y; y < MIN_Y + WALL_THICKNESS; y++)
            fillLayer(world, minX, maxX, y, minZ, maxZ);
        for (int y = MAX_Y - WALL_THICKNESS + 1; y <= MAX_Y; y++)
            fillLayer(world, minX, maxX, y, minZ, maxZ);
        buildFloor(world, originX, originZ);
        for (int y = MIN_Y + WALL_THICKNESS; y <= MAX_Y - WALL_THICKNESS; y++) {
            for (int t = 0; t < WALL_THICKNESS; t++) {
                for (int x = minX; x <= maxX; x++) {
                    world.getBlockAt(x, y, minZ + t).setType(Material.OBSIDIAN, false);
                    world.getBlockAt(x, y, maxZ - t).setType(Material.OBSIDIAN, false);
                }
                for (int z = minZ + WALL_THICKNESS; z <= maxZ - WALL_THICKNESS; z++) {
                    world.getBlockAt(minX + t, y, z).setType(Material.OBSIDIAN, false);
                    world.getBlockAt(maxX - t, y, z).setType(Material.OBSIDIAN, false);
                }
            }
        }
    }
    private void buildFloor(World world, int originX, int originZ) {
        int minX = originX + MIN_X, maxX = originX + MAX_X;
        int minZ = originZ + MIN_Z, maxZ = originZ + MAX_Z;
        // Four solid obsidian layers seal the full chamber footprint from terrain and water below.
        // Players can mine the top three layers; the lowest layer is permanently reinforced.
        for (int y = MIN_Y + WALL_THICKNESS + 1; y <= MIN_Y + WALL_THICKNESS + 4; y++)
            fillLayer(world, minX, maxX, y, minZ, maxZ);
    }
    private void fillLayer(World world, int minX, int maxX, int y, int minZ, int maxZ) {
        for (int x = minX; x <= maxX; x++)
            for (int z = minZ; z <= maxZ; z++)
                world.getBlockAt(x, y, z).setType(Material.OBSIDIAN, false);
    }
    private void safeTeleport(Player player, Location location) {
        internalTeleports.add(player.getUniqueId());
        player.teleport(location);
        Bukkit.getScheduler().runTask(plugin, () -> internalTeleports.remove(player.getUniqueId()));
    }
    private void sendToChamber(Player player) {
        World world = chamberWorld();
        if (world == null) return;
        safeTeleport(player, chamberSpawn(world, player.getUniqueId()));
        stripInventory(player);
    }
    private void saveInventory(Player player) {
        String root = "sessions." + player.getUniqueId() + ".inventory";
        data.set(root + ".storage", Arrays.asList(player.getInventory().getStorageContents()));
        data.set(root + ".armor", Arrays.asList(player.getInventory().getArmorContents()));
        data.set(root + ".offhand", player.getInventory().getItemInOffHand());
        save();
    }
    private void stripInventory(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        ItemStack pickaxe = new ItemStack(Material.DIAMOND_PICKAXE);
        ItemMeta meta = pickaxe.getItemMeta();
        meta.setDisplayName("§b§lChamber Breaker");
        meta.setLore(List.of("§7Breezy SMP X-ray Review Tool", "§8Unbreakable • Efficiency V • Unbreaking XV"));
        meta.setUnbreakable(true);
        pickaxe.setItemMeta(meta);
        pickaxe.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
        pickaxe.addUnsafeEnchantment(Enchantment.UNBREAKING, 15);
        player.getInventory().setItem(0, pickaxe);
        player.setFoodLevel(20);
        player.setSaturation(20.0f);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, true, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 60, 4, true, false, false));
        player.updateInventory();
    }
    private boolean isOre(ItemStack item) {
        if (item == null) return false;
        String name = item.getType().name();
        return name.endsWith("_ORE") || name.startsWith("RAW_")
                || Set.of("DIAMOND", "EMERALD", "LAPIS_LAZULI", "REDSTONE", "COAL",
                "COPPER_INGOT", "IRON_INGOT", "GOLD_INGOT", "NETHERITE_INGOT").contains(name);
    }
    private void restoreInventory(Player player, UUID id) {
        String root = "sessions." + id + ".inventory";
        List<?> storage = data.getList(root + ".storage", List.of());
        List<?> armor = data.getList(root + ".armor", List.of());
        player.getInventory().clear();
        ItemStack[] contents = new ItemStack[player.getInventory().getStorageContents().length];
        for (int i = 0; i < Math.min(contents.length, storage.size()); i++)
            if (storage.get(i) instanceof ItemStack item && !isOre(item)) contents[i] = item;
        player.getInventory().setStorageContents(contents);
        ItemStack[] armorContents = new ItemStack[4];
        for (int i = 0; i < Math.min(armorContents.length, armor.size()); i++)
            if (armor.get(i) instanceof ItemStack item && !isOre(item)) armorContents[i] = item;
        player.getInventory().setArmorContents(armorContents);
        Object offhand = data.get(root + ".offhand");
        if (offhand instanceof ItemStack item && !isOre(item)) player.getInventory().setItemInOffHand(item);
        player.updateInventory();
    }
    private void release(UUID id, String message) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) restoreInventory(player, id);
        active.remove(id);
        data.set("sessions." + id, null);
        save();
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
        int cell = data.getInt("sessions." + id + ".cell", 0);
        int originX = cellOriginX(cell), originZ = cellOriginZ(cell);
        if (!b.getWorld().getName().equals(WORLD_NAME) || b.getType() != Material.OBSIDIAN
                || b.getX() < originX + MIN_X || b.getX() > originX + MAX_X || b.getY() < MIN_Y || b.getY() > MAX_Y
                || b.getZ() < originZ + MIN_Z || b.getZ() > originZ + MAX_Z) {
            event.setCancelled(true); return;
        }
        // Keep the outside skin of the enclosure permanently intact.
        // Players can mine the inner two shell layers for progress, but can never open an exit.
        int rx = b.getX() - originX;
        int rz = b.getZ() - originZ;
        if (rx == MIN_X || rx == MAX_X || rz == MIN_Z || rz == MAX_Z || b.getY() == MIN_Y || b.getY() == MAX_Y
                || b.getY() == MIN_Y + WALL_THICKNESS + 1) {
            event.setCancelled(true);
            p.sendMessage("§cThe chamber floor and outer wall are reinforced. Mine the inner obsidian layers.");
            return;
        }
        String root = "sessions." + id;
        int mined = data.getInt(root + ".mined") + 1;
        data.set(root + ".mined", mined);
        save();
        if (mined == 50 || mined == 100 || mined == 150 || mined == 200) {
            p.sendTitle("§6" + mined + " / " + MINED_TO_RELEASE, "§7Case file updated • keep going", 5, 35, 10);
            p.sendMessage("§bCASE FILE §7» Your mining progress has been logged for staff review.");
        }
        if (mined >= MINED_TO_RELEASE) {
            p.sendTitle("§a§lCHAMBER CLEARED", "§7You mined 250 obsidian. Early release earned.", 5, 50, 15);
            Bukkit.getScheduler().runTask(plugin, () -> release(id, "You mined 250 obsidian and earned early release."));
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChamberStaffDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player player) attacker = player;
        else if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player player) attacker = player;
        if (attacker == null || !active.contains(attacker.getUniqueId())) return;
        String staffId = data.getString("sessions." + attacker.getUniqueId() + ".staff");
        if (staffId != null && staffId.equals(victim.getUniqueId().toString())) {
            event.setCancelled(true);
            attacker.sendMessage("§cYou cannot attack the staff member handling your chamber case.");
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
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        if (active.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cPortals are disabled in the chamber.");
        }
    }
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (active.contains(event.getPlayer().getUniqueId())) Bukkit.getScheduler().runTaskLater(plugin, () -> sendToChamber(event.getPlayer()), 10L);
    }
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (!active.contains(event.getPlayer().getUniqueId())) return;
        World world = chamberWorld();
        if (world != null) event.setRespawnLocation(chamberSpawn(world, event.getPlayer().getUniqueId()));
    }
}
