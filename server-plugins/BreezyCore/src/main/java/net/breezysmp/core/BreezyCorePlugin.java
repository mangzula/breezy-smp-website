package net.breezysmp.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.Material;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.Particle;
import org.bukkit.block.TileState;
import org.bukkit.block.Chest;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.entity.Item;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.Damageable;
import java.util.concurrent.ThreadLocalRandom;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Locale;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.HashMap;
import java.util.stream.Collectors;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class BreezyCorePlugin extends JavaPlugin implements Listener {
    private final Map<UUID, BigDecimal> balances = new LinkedHashMap<>();
    private final Set<UUID> earnedMoney = new HashSet<>();
    private final Map<UUID, Long> lastMovement = new HashMap<>();
    private final Map<UUID, Integer> activeMinutes = new HashMap<>();
    private final Map<UUID, Integer> mangcoins = new HashMap<>();
    private File mangcoinsFile;
    private YamlConfiguration mangcoinsConfig;
    private File placedBlocksFile;
    private YamlConfiguration placedBlocks;
    private final Map<UUID, Scoreboard> playerBoards = new HashMap<>();
    private final Map<UUID, Objective> playerObjectives = new HashMap<>();
    private final Map<UUID, List<String>> scoreboardLines = new HashMap<>();
    private File balancesFile;
    private YamlConfiguration balancesConfig;
    private BigDecimal startingBalance;
    private File transactionsFile;
    private YamlConfiguration transactions;
    private File auctionFile;
    private YamlConfiguration auctions;
    private final Map<UUID, String> pendingAuctionConfirmations = new HashMap<>();
    private final Map<UUID, String> pendingOrderConfirmations = new HashMap<>();
    private final Map<UUID, Integer> auctionGuiPages = new HashMap<>();
    private final Map<UUID, Integer> ordersGuiPages = new HashMap<>();
    private final Map<UUID, String> auctionGuiFilters = new HashMap<>();
    private final Map<UUID, String> ordersGuiFilters = new HashMap<>();
    private final Map<UUID, Map<Integer, String>> auctionGuiEntries = new HashMap<>();
    private final Map<UUID, Map<Integer, String>> ordersGuiEntries = new HashMap<>();
    private final Map<UUID, Map<Integer, String>> friendsGuiEntries = new HashMap<>();
    private final Map<UUID, UUID> pendingFriendRemovals = new HashMap<>();
    private final Map<UUID, Integer> settingsPages = new HashMap<>();
    private final Map<UUID, Integer> orderPickerPages = new HashMap<>();
    private final Map<UUID, String> orderPickerSelections = new HashMap<>();
    private final Map<UUID, String> orderDrafts = new java.util.concurrent.ConcurrentHashMap<>();
    private File ordersFile;
    private YamlConfiguration orders;
    private File homesFile;
    private File socialFile;
    private YamlConfiguration social;
    private final Map<UUID, UUID> lastMessaged = new HashMap<>();
    private final Map<UUID, Long> lastChatMessage = new java.util.concurrent.ConcurrentHashMap<>();
    private final HttpClient storeHttp = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private YamlConfiguration homes;
    private final Map<UUID, Long> combatUntil = new HashMap<>();
    private final Map<UUID, TpaRequest> tpaRequests = new HashMap<>();
    private record TpaRequest(UUID requester, long expiresAt) {}
    private final Map<UUID, org.bukkit.permissions.PermissionAttachment> rankAttachments = new HashMap<>();
    private final Map<UUID, String> appliedRankTiers = new HashMap<>();
    private NamespacedKey toolIdKey;
    private NamespacedKey toolExpiryKey;
    private NamespacedKey treasureOwnerKey;
    private NamespacedKey placedTerrainChunkKey;
    private final Map<String, Long> abilityCooldowns = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        toolIdKey = new NamespacedKey(this, "breezy_tool");
        toolExpiryKey = new NamespacedKey(this, "breezy_tool_expires");
        treasureOwnerKey = new NamespacedKey(this, "breezy_treasure_owner");
        placedTerrainChunkKey = new NamespacedKey(this, "breezy_placed_natural_terrain");
        startingBalance = money(getConfig().getString("economy.starting-balance", "0.00"));
        loadBalances();
        if (!isEnabled()) return;
        applyWorldRules();
        transactionsFile = new File(getDataFolder(), "transactions.yml");
        transactions = YamlConfiguration.loadConfiguration(transactionsFile);
        auctionFile = new File(getDataFolder(), "auctions.yml");
        auctions = YamlConfiguration.loadConfiguration(auctionFile);
        ordersFile = new File(getDataFolder(), "orders.yml");
        orders = YamlConfiguration.loadConfiguration(ordersFile);
        homesFile = new File(getDataFolder(), "homes.yml");
        homes = YamlConfiguration.loadConfiguration(homesFile);
        socialFile = new File(getDataFolder(), "social.yml");
        social = YamlConfiguration.loadConfiguration(socialFile);
        mangcoinsFile = new File(getDataFolder(), "mangcoins.yml");
        mangcoinsConfig = YamlConfiguration.loadConfiguration(mangcoinsFile);
        placedBlocksFile = new File(getDataFolder(), "placed-blocks.yml");
        placedBlocks = YamlConfiguration.loadConfiguration(placedBlocksFile);
        ConfigurationSection coinSection = mangcoinsConfig.getConfigurationSection("balances");
        if (coinSection != null) for (String key : coinSection.getKeys(false)) { try { mangcoins.put(UUID.fromString(key), Math.max(0, coinSection.getInt(key))); } catch (IllegalArgumentException ignored) {} }
        Bukkit.getScheduler().runTaskTimer(this, this::processActiveMinutes, 1200L, 1200L);
        Bukkit.getScheduler().runTaskTimer(this, this::refreshScoreboards, 20L, 40L);
        Bukkit.getScheduler().runTaskTimer(this, this::expireTools, 20L, 20L * 30L);
        Bukkit.getScheduler().runTaskTimer(this, this::queuePlayerDataSync, 20L, 1200L);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollStoreOrders, 40L,
                Math.max(20L, getConfig().getLong("website.store-poll-seconds", 60L) * 20L));
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) refreshStoreRank(player);
        }, 20L, 20L * 30L);
        Bukkit.getPluginManager().registerEvents(this, this);
        removeLoadedLegacyCrateVisuals();
        getLogger().info("BreezyCore economy foundation enabled. No external economy dependency is used.");
    }

    @Override
    public void onDisable() {
        saveBalances();
        saveTransactions();
        saveAuctions();
        saveOrders();
        saveHomes();
        saveSocial();
        saveMangcoins();
        savePlacedBlocks();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (!balances.containsKey(uuid)) {
            balances.put(uuid, startingBalance);
            saveBalances();
        }
        refreshStoreRank(event.getPlayer());
        claimPendingReturns(event.getPlayer());
        // Keep deliveries queued until the player chooses to claim them in /orders.
        List<?> pendingOrderItems = orders.getList("pending-items." + uuid, List.of());
        if (!pendingOrderItems.isEmpty()) {
            event.getPlayer().sendMessage("§eYou have pending order deliveries. Open /orders and use the deliveries button.");
        }
        expireAuctions();
        expireOrders();
        lastMovement.put(uuid, System.currentTimeMillis());
        createScoreboard(event.getPlayer());
        notifyFriends(event.getPlayer(), true);
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockY() != event.getTo().getBlockY()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
            lastMovement.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (inCombat(event.getPlayer())) {
            getLogger().info(event.getPlayer().getName() + " disconnected while combat-tagged; applying combat-log death.");
            event.getPlayer().setHealth(0.0);
        }
        UUID quittingId = event.getPlayer().getUniqueId();
        rankAttachments.remove(quittingId);
        appliedRankTiers.remove(quittingId);
        lastMovement.remove(quittingId);
        combatUntil.remove(quittingId);
        tpaRequests.remove(quittingId);
        tpaRequests.entrySet().removeIf(entry -> entry.getValue().requester().equals(quittingId));
        pendingAuctionConfirmations.remove(quittingId);
        pendingOrderConfirmations.remove(quittingId);
        auctionGuiPages.remove(quittingId); ordersGuiPages.remove(quittingId);
        auctionGuiFilters.remove(quittingId); ordersGuiFilters.remove(quittingId);
        auctionGuiEntries.remove(quittingId); ordersGuiEntries.remove(quittingId);
        friendsGuiEntries.remove(quittingId); pendingFriendRemovals.remove(quittingId); settingsPages.remove(quittingId);
        lastChatMessage.remove(quittingId);
        abilityCooldowns.keySet().removeIf(key -> key.startsWith(quittingId + ":"));
        lastMessaged.remove(quittingId);
        lastMessaged.values().removeIf(quittingId::equals);
        notifyFriends(event.getPlayer(), false);
        playerBoards.remove(event.getPlayer().getUniqueId());
        playerObjectives.remove(event.getPlayer().getUniqueId());
        scoreboardLines.remove(event.getPlayer().getUniqueId());
    }

    private void processActiveMinutes() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            long last = lastMovement.getOrDefault(uuid, now);
            if (now - last >= 600_000L) continue;
            // One Combat Key per 60 active minutes; event keys use /crate give.
            String playPath = "active-key-minutes." + uuid;
            int keyMinutes = Math.max(0, mangcoinsConfig.getInt(playPath, 0)) + 1;
            if (keyMinutes >= 60) {
                int oldKeys = crateKeys(uuid, "combat");
                if (oldKeys < Integer.MAX_VALUE) {
                    String keyPath = "crate-keys." + uuid + ".combat";
                    mangcoinsConfig.set(keyPath, oldKeys + 1);
                    mangcoinsConfig.set(playPath, 0);
                    if (saveMangcoins()) player.sendMessage("§6+1 Combat Key §7(60 active minutes)");
                    else { mangcoinsConfig.set(keyPath, oldKeys); mangcoinsConfig.set(playPath, 59); }
                }
            } else {
                mangcoinsConfig.set(playPath, keyMinutes);
                if (!saveMangcoins()) mangcoinsConfig.set(playPath, keyMinutes - 1);
            }
            int minutes = activeMinutes.getOrDefault(uuid, 0) + 1;
            if (minutes >= 10) {
                activeMinutes.put(uuid, 0);
                mangcoins.put(uuid, mangcoins.getOrDefault(uuid, 0) + 1);
                player.sendMessage("§6+1 Mangcoin §7(10 active minutes)");
                saveMangcoins();
            } else activeMinutes.put(uuid, minutes);
        }
    }

    private boolean saveMangcoins() {
        if (mangcoinsConfig == null || mangcoinsFile == null) return false;
        mangcoinsConfig.set("balances", null);
        for (Map.Entry<UUID, Integer> entry : mangcoins.entrySet()) mangcoinsConfig.set("balances." + entry.getKey(), entry.getValue());
        Path destination = mangcoinsFile.toPath();
        Path temporary = destination.resolveSibling(destination.getFileName() + ".tmp");
        try {
            Files.createDirectories(destination.getParent());
            Files.writeString(temporary, mangcoinsConfig.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException exception) {
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) {}
            getLogger().severe("Could not atomically save Mangcoin balances and delivery ledger: " + exception.getMessage());
            return false;
        }
    }

    private BigDecimal money(String input) {
        try {
            return new BigDecimal(input).setScale(2, RoundingMode.DOWN);
        } catch (NumberFormatException exception) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);
        }
    }

    private BigDecimal balance(UUID uuid) {
        return balances.computeIfAbsent(uuid, ignored -> startingBalance);
    }

    private void loadBalances() {
        balancesFile = new File(getDataFolder(), getConfig().getString("storage.balances-file", "balances.yml"));
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().severe("Could not create plugin data directory; disabling BreezyCore to protect economy data.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        balancesConfig = YamlConfiguration.loadConfiguration(balancesFile);
        ConfigurationSection section = balancesConfig.getConfigurationSection("balances");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                try {
                    balances.put(UUID.fromString(key), money(String.valueOf(section.get(key))));
                } catch (IllegalArgumentException exception) {
                    getLogger().warning("Skipping invalid balance UUID: " + key);
                }
            }
        }
        ConfigurationSection earnedSection = balancesConfig.getConfigurationSection("earned-money");
        if (earnedSection != null) {
            for (String key : earnedSection.getKeys(false)) {
                try {
                    if (earnedSection.getBoolean(key)) earnedMoney.add(UUID.fromString(key));
                } catch (IllegalArgumentException exception) {
                    getLogger().warning("Skipping invalid earned-money UUID: " + key);
                }
            }
        }
    }

    private void saveBalances() {
        if (balancesConfig == null || balancesFile == null) return;
        balancesConfig.set("balances", null);
        for (Map.Entry<UUID, BigDecimal> entry : balances.entrySet()) {
            balancesConfig.set("balances." + entry.getKey(), entry.getValue().toPlainString());
        }
        balancesConfig.set("earned-money", null);
        for (UUID uuid : earnedMoney) balancesConfig.set("earned-money." + uuid, true);
        try {
            balancesConfig.save(balancesFile);
        } catch (IOException exception) {
            getLogger().severe("Could not save economy balances: " + exception.getMessage());
        }
    }

    private String format(BigDecimal amount) {
        return "$" + amount.setScale(2, RoundingMode.DOWN).toPlainString();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase()) {
            case "announcement" -> announcementCommand(sender, args);
            case "rank" -> rankCommand(sender);
            case "daily" -> dailyCommand(sender, args);
            case "money" -> moneyCommand(sender);
            case "pay" -> payCommand(sender, args);
            case "baltop" -> baltopCommand(sender);
            case "sell" -> sellCommand(sender, args);
            case "crate" -> crateCommand(sender, args);
            case "transactions" -> transactionsCommand(sender);
            case "ah" -> auctionCommand(sender, args);
            case "mangshop" -> mangshopCommand(sender);
            case "mangcoins" -> mangcoinsCommand(sender);
            case "orders" -> ordersCommand(sender, new String[0]);
            case "sethome" -> setHomeCommand(sender, args);
            case "home" -> homeCommand(sender, args);
            case "delhome" -> deleteHomeCommand(sender, args);
            case "spawn" -> spawnCommand(sender);
            case "rtp" -> rtpCommand(sender);
            case "tpa" -> tpaCommand(sender, args);
            case "tpaccept" -> tpAcceptCommand(sender);
            case "tpdeny" -> tpDenyCommand(sender);
            case "friend" -> friendCommand(sender, args);
            case "settings" -> settingsCommand(sender);
            case "msg" -> messageCommand(sender, args);
            case "reply" -> replyCommand(sender, args);
            case "ignore" -> ignoreCommand(sender, args);
            case "msgtoggle" -> messageToggleCommand(sender);
            case "breezygive" -> breezyGiveCommand(sender, args);
            default -> false;
        };
    }





    private boolean announcementCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("breezycore.announcement")) {
            sender.sendMessage("§cYou do not have permission to announce.");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage("§eUsage: /announcement <message>");
            return true;
        }
        String message = String.join(" ", args).trim();
        if (message.isEmpty() || message.length() > 500) {
            sender.sendMessage("§cAnnouncement must be between 1 and 500 characters.");
            return true;
        }
        String formatted = "§c§lBREEZY SMP §8» §f" + message;
        Bukkit.broadcastMessage(formatted);
        getLogger().info("Announcement by " + sender.getName() + ": " + message);
        return true;
    }

    // Daily rewards are opt-in until the final reward schedule is approved.
    private boolean dailyCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Players only."); return true; }
        if (args.length > 0) {
            if (args.length != 1 || !args[0].equalsIgnoreCase("status")) {
                player.sendMessage("§eUsage: /daily [status]"); return true;
            }
            File file = new File(getDataFolder(), "daily.yml");
            YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
            String key = "players." + player.getUniqueId();
            long today = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toEpochDay();
            long last = data.getLong(key + ".day", Long.MIN_VALUE);
            int streak = Math.max(0, data.getInt(key + ".streak"));
            boolean enabled = getConfig().getBoolean("daily.enabled", false);
            player.sendMessage("§6§lDaily rewards §7| " + (enabled ? "§aEnabled" : "§cDisabled"));
            player.sendMessage("§7Current streak: §f" + (last >= today - 1 ? streak : 0));
            player.sendMessage("§7Claim: " + (!enabled ? "§cUnavailable" : last >= today ? "§eAlready claimed today" : "§aAvailable"));
            player.sendMessage("§7Daily reset: §f00:00 UTC");
            return true;
        }
        if (!getConfig().getBoolean("daily.enabled", false)) {
            player.sendMessage("§cDaily rewards are not available yet."); return true;
        }
        List<?> schedule = getConfig().getList("daily.rewards", List.of());
        if (schedule.isEmpty()) { player.sendMessage("§cDaily rewards are not configured yet."); return true; }
        UUID id = player.getUniqueId();
        File file = new File(getDataFolder(), "daily.yml");
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        String key = "players." + id;
        long today = java.time.LocalDate.now(java.time.ZoneOffset.UTC).toEpochDay();
        long last = data.getLong(key + ".day", Long.MIN_VALUE);
        if (last >= today) { player.sendMessage("§cYou already claimed today's reward. Come back after 00:00 UTC."); return true; }
        int streak = last == today - 1 ? Math.max(0, data.getInt(key + ".streak")) + 1 : 1;
        int index = (streak - 1) % schedule.size();
        // Reward entries use a YAML list of maps, validated before changing player state.
        Object entry = schedule.get(index);
        if (!(entry instanceof Map<?, ?> reward)) { player.sendMessage("§cDaily reward is misconfigured. Contact staff."); return true; }
        BigDecimal amount;
        try {
            Object raw = reward.get("money");
            amount = new BigDecimal(raw == null ? "0" : raw.toString()).setScale(2, RoundingMode.UNNECESSARY);
            if (amount.signum() < 0 || amount.compareTo(new BigDecimal("1000000000")) > 0) throw new IllegalArgumentException();
        } catch (RuntimeException ex) { player.sendMessage("§cDaily reward is misconfigured. Contact staff."); return true; }
        List<ItemStack> items = new ArrayList<>();
        Object rawItems = reward.get("items");
        if (rawItems != null && !(rawItems instanceof List<?>)) { player.sendMessage("§cDaily reward is misconfigured. Contact staff."); return true; }
        if (rawItems instanceof List<?> list) for (Object raw : list) {
            if (!(raw instanceof String spec)) { player.sendMessage("§cDaily reward is misconfigured. Contact staff."); return true; }
            String[] parts = spec.split(":");
            try {
                if (parts.length != 2) throw new IllegalArgumentException();
                Material material = Material.matchMaterial(parts[0]);
                int count = Integer.parseInt(parts[1]);
                if (material == null || !material.isItem() || count < 1 || count > material.getMaxStackSize()) throw new IllegalArgumentException();
                items.add(new ItemStack(material, count));
            } catch (RuntimeException ex) { player.sendMessage("§cDaily reward is misconfigured. Contact staff."); return true; }
        }
        // Reserve the claim before granting, so a restart cannot repeat the same claim.
        data.set(key + ".day", today); data.set(key + ".streak", streak);
        try { data.save(file); } catch (IOException ex) {
            getLogger().warning("Could not save daily claim: " + ex.getMessage());
            player.sendMessage("§cCould not save your claim. Try again later."); return true;
        }
        if (amount.signum() > 0) {
            balances.put(id, balances.getOrDefault(id, startingBalance).add(amount));
            earnedMoney.add(id); saveBalances();
        }
        // Queue overflow for the existing pending-items claim path instead of dropping rewards.
        List<ItemStack> pending = new ArrayList<>();
        for (Object value : orders.getList("pending-items." + id, List.of()))
            if (value instanceof ItemStack item) pending.add(item);
        for (ItemStack item : items) {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
            pending.addAll(overflow.values());
        }
        if (!pending.isEmpty()) {
            orders.set("pending-items." + id, pending);
            saveOrders();
            player.sendMessage("§eExtra items are queued until you have inventory space.");
        }
        if (grantCrateKeys(id, "combat", 1)) player.sendMessage("§6+1 Combat Key §7(daily reward)");
        else player.sendMessage("§cDaily key could not be saved; contact staff.");
        player.sendMessage("§aDaily reward claimed! §7Streak: §f" + streak + " §7| Money: §a$" + amount);
        return true;
    }

    private boolean breezyGiveCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof org.bukkit.command.ConsoleCommandSender) && !sender.hasPermission("breezycore.admin")) {
            sender.sendMessage("You do not have permission to give Breezy tools.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /breezygive <online-player> <mangopickaxe|mangoshovel|mangoaxe|mangohoe|breezesword|breezespear|breezetotem>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage("That player must be online.");
            return true;
        }
        ItemStack tool = createBreezyTool(args[1]);
        if (tool == null) { sender.sendMessage("Unknown Breezy tool."); return true; }
        ItemMeta meta = tool.getItemMeta();
        Map<Integer, ItemStack> leftovers = target.getInventory().addItem(tool);
        for (ItemStack leftover : leftovers.values()) target.getWorld().dropItemNaturally(target.getLocation(), leftover);
        String displayName = meta.getDisplayName();
        sender.sendMessage("Gave " + displayName + " to " + target.getName() + ".");
        target.sendMessage("§6You received " + displayName + "§6.");
        return true;
    }

    private ItemStack createBreezyTool(String name) {
        String toolName = name.toLowerCase(Locale.ROOT);
        ItemStack tool;
        ItemMeta meta;
        if (toolName.equals("mangopickaxe")) {
            tool = new ItemStack(Material.NETHERITE_PICKAXE);
            meta = tool.getItemMeta();
            meta.setDisplayName("§6§lMango Pickaxe");
            meta.setLore(List.of("§7Efficiency V", "§7Fortune III", "§7Unbreaking III", "§e3x3 Mining", "§8Expires 24 hours after issue"));
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("efficiency")), 5, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("fortune")), 3, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 3, true);
            meta.getPersistentDataContainer().set(toolIdKey, PersistentDataType.STRING, "mango_pickaxe");
        } else if (toolName.equals("breezesword")) {
            tool = new ItemStack(Material.NETHERITE_SWORD);
            meta = tool.getItemMeta();
            meta.setDisplayName("§b§lBreeze Sword");
            meta.setLore(List.of("§7Sharpness V", "§7Unbreaking III", "§eF: Frost Trap", "§7Freeze 3s + Slowness 5s", "§8Cooldown: " + Math.max(0, getConfig().getInt("abilities.frost-trap-cooldown-seconds", 45)) + " seconds", "§8Expires 24 hours after issue"));
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("sharpness")), 5, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 3, true);
            meta.getPersistentDataContainer().set(toolIdKey, PersistentDataType.STRING, "breeze_sword");
        } else if (toolName.equals("breezetotem")) {
            tool = new ItemStack(Material.TOTEM_OF_UNDYING);
            meta = tool.getItemMeta();
            meta.setDisplayName("§b§lBreeze Totem");
            meta.setLore(List.of("§7Unbreaking III", "§7Curse of Vanishing", "§eWind Warden: push nearby players away", "§7On totem activation", "§8Expires 24 hours after issue"));
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 3, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("vanishing_curse")), 1, true);
            meta.getPersistentDataContainer().set(toolIdKey, PersistentDataType.STRING, "breeze_totem");
        } else if (toolName.equals("breezespear")) {
            Material spearType = Material.matchMaterial("NETHERITE_SPEAR");
            tool = new ItemStack(spearType == null ? Material.TRIDENT : spearType);
            meta = tool.getItemMeta();
            meta.setDisplayName("§b§lBreeze Spear");
            meta.setLore(List.of("§7Sharpness V", "§7Unbreaking III", "§eF: Wind Surge", "§7Knock back nearby players", "§7Gain Speed II for 5s", "§8Cooldown: " + Math.max(0, getConfig().getInt("abilities.wind-surge-cooldown-seconds", 30)) + " seconds", "§8Expires 24 hours after issue"));
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("sharpness")), 5, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 3, true);
            meta.getPersistentDataContainer().set(toolIdKey, PersistentDataType.STRING, "breeze_spear");
        } else if (toolName.equals("mangohoe")) {
            tool = new ItemStack(Material.NETHERITE_HOE);
            meta = tool.getItemMeta();
            meta.setDisplayName("§6§lMango Hoe");
            meta.setLore(List.of("§7Efficiency V", "§7Unbreaking III", "§7Fortune III", "§eRight-click: 3x3 Advanced Farming", "§8Expires 24 hours after issue"));
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("efficiency")), 5, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 3, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("fortune")), 3, true);
            meta.getPersistentDataContainer().set(toolIdKey, PersistentDataType.STRING, "mango_hoe");
        } else if (toolName.equals("mangoshovel")) {
            tool = new ItemStack(Material.NETHERITE_SHOVEL);
            meta = tool.getItemMeta();
            meta.setDisplayName("§6§lMango Shovel");
            meta.setLore(List.of("§7Efficiency V", "§7Unbreaking III", "§7Fortune III", "§eTreasure Finder: automatic while digging", "§7Natural terrain only", "§8Cooldown: 30 seconds", "§8Expires 24 hours after issue"));
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("efficiency")), 5, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 3, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("fortune")), 3, true);
            meta.getPersistentDataContainer().set(toolIdKey, PersistentDataType.STRING, "mango_shovel");
        } else if (toolName.equals("mangoaxe")) {
            tool = new ItemStack(Material.NETHERITE_AXE);
            meta = tool.getItemMeta();
            meta.setDisplayName("§6§lMango Axe");
            meta.setLore(List.of("§7Efficiency V", "§7Unbreaking III", "§7Silk Touch", "§eVein Mine: connected tree logs", "§8Expires 24 hours after issue"));
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("efficiency")), 5, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("unbreaking")), 3, true);
            meta.addEnchant(Enchantment.getByKey(NamespacedKey.minecraft("silk_touch")), 1, true);
            meta.getPersistentDataContainer().set(toolIdKey, PersistentDataType.STRING, "mango_axe");
        } else {
            return null;
        }
        meta.getPersistentDataContainer().set(toolExpiryKey, PersistentDataType.LONG, System.currentTimeMillis() + 86_400_000L);
        tool.setItemMeta(meta);
        return tool;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawnerSilkTouchBreak(BlockBreakEvent event) {
        if (event.getBlock().getType() != Material.SPAWNER) return;
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        Enchantment silkTouch = Enchantment.getByKey(NamespacedKey.minecraft("silk_touch"));
        if (silkTouch == null || !tool.containsEnchantment(silkTouch)) return;
        if (!(event.getBlock().getState() instanceof CreatureSpawner spawner)) return;

        ItemStack drop = new ItemStack(Material.SPAWNER);
        if (drop.getItemMeta() instanceof BlockStateMeta meta) {
            meta.setBlockState(spawner);
            drop.setItemMeta(meta);
        }
        event.setDropItems(false);
        event.setExpToDrop(0);
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(drop);
        for (ItemStack leftover : leftovers.values())
            player.getWorld().dropItemNaturally(event.getBlock().getLocation(), leftover);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawnerPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.SPAWNER) return;
        ItemStack item = event.getItemInHand();
        if (!(item.getItemMeta() instanceof BlockStateMeta meta)) return;
        org.bukkit.block.BlockState stored = meta.getBlockState();
        if (!(stored instanceof CreatureSpawner source)
                || !(event.getBlockPlaced().getState() instanceof CreatureSpawner placed)) return;
        placed.setSpawnedType(source.getSpawnedType());
        placed.setDelay(source.getDelay());
        placed.update(true, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrackPlacedTreasureTerrain(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!isTreasureTerrain(block.getType())) return;
        org.bukkit.persistence.PersistentDataContainer data = block.getChunk().getPersistentDataContainer();
        int bitCount = (block.getWorld().getMaxHeight() - block.getWorld().getMinHeight()) * 256;
        int index = placedTerrainIndex(block);
        if (index < 0 || bitCount <= 0) return;
        int byteCount = (bitCount + 7) / 8;
        byte[] markers = data.get(placedTerrainChunkKey, PersistentDataType.BYTE_ARRAY);
        if (markers == null || markers.length != byteCount) markers = new byte[byteCount];
        markers[index >>> 3] = (byte) (markers[index >>> 3] | (1 << (index & 7)));
        data.set(placedTerrainChunkKey, PersistentDataType.BYTE_ARRAY, markers);
    }

    private int placedTerrainIndex(Block block) {
        int yOffset = block.getY() - block.getWorld().getMinHeight();
        int height = block.getWorld().getMaxHeight() - block.getWorld().getMinHeight();
        if (yOffset < 0 || yOffset >= height) return -1;
        return yOffset * 256 + ((block.getZ() & 15) * 16) + (block.getX() & 15);
    }

    private boolean removeChunkPlacedTerrain(Block block) {
        org.bukkit.persistence.PersistentDataContainer data = block.getChunk().getPersistentDataContainer();
        byte[] markers = data.get(placedTerrainChunkKey, PersistentDataType.BYTE_ARRAY);
        int index = placedTerrainIndex(block);
        if (markers == null || index < 0 || (index >>> 3) >= markers.length) return false;
        int mask = 1 << (index & 7);
        if (((markers[index >>> 3] & 0xFF) & mask) == 0) return false;
        markers[index >>> 3] = (byte) (markers[index >>> 3] & ~mask);
        boolean empty = true;
        for (byte marker : markers) {
            if (marker != 0) { empty = false; break; }
        }
        if (empty) data.remove(placedTerrainChunkKey);
        else data.set(placedTerrainChunkKey, PersistentDataType.BYTE_ARRAY, markers);
        return true;
    }

    private boolean isTreasureTerrain(Material material) {
        List<String> configured = getConfig().getStringList("treasure-finder.natural-blocks");
        if (configured.isEmpty()) configured = List.of("DIRT", "GRAVEL", "SAND", "STONE");
        return configured.contains(material.name());
    }

    private String treasureBlockKey(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private void savePlacedBlocks() {
        if (placedBlocks == null || placedBlocksFile == null) return;
        try { placedBlocks.save(placedBlocksFile); }
        catch (IOException exception) { getLogger().severe("Could not save placed terrain tracking: " + exception.getMessage()); }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMangoShovelTreasure(BlockBreakEvent event) {
        if (event.isCancelled() || !getConfig().getBoolean("treasure-finder.enabled", true)) return;
        Block block = event.getBlock();
        String key = treasureBlockKey(block);
        if (placedBlocks.contains(key)) {
            placedBlocks.set(key, null);
            savePlacedBlocks(); // Legacy markers from earlier plugin builds.
            return;
        }
        if (removeChunkPlacedTerrain(block)) return;
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() != Material.NETHERITE_SHOVEL || !tool.hasItemMeta()
                || !"mango_shovel".equals(tool.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING))
                || !isTreasureTerrain(block.getType())) return;
        if (isToolExpired(tool)) {
            player.getInventory().setItemInMainHand(null);
            player.sendMessage("§cYour Mango Shovel has expired.");
            event.setCancelled(true);
            return;
        }
        if (isSpawnSafe(block.getLocation())) return;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        boolean diamonds = rollTreasureChance(random, "diamonds", 2);
        boolean gold = rollTreasureChance(random, "gold", 5);
        boolean emeralds = rollTreasureChance(random, "emeralds", 3);
        boolean chest = rollTreasureChance(random, "chest", 1);
        if (!diamonds && !gold && !emeralds && !chest) return;
        if (diamonds) giveTreasureItem(player, new ItemStack(Material.DIAMOND));
        if (gold) giveTreasureItem(player, new ItemStack(Material.GOLD_INGOT));
        if (emeralds) giveTreasureItem(player, new ItemStack(Material.EMERALD));
        if (chest) {
            org.bukkit.Location location = block.getLocation();
            UUID owner = player.getUniqueId();
            Bukkit.getScheduler().runTask(this, () -> createHiddenTreasureChest(location, owner));
            player.sendMessage("§6✦ A hidden treasure chest was uncovered!");
        }
    }

    private boolean rollTreasureChance(ThreadLocalRandom random, String reward, int fallback) {
        int chance = Math.max(0, Math.min(100, getConfig().getInt("treasure-finder.chances." + reward, fallback)));
        return random.nextInt(100) < chance;
    }

    private void giveTreasureItem(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
        for (ItemStack leftover : leftovers.values()) player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        player.sendMessage("§6Treasure Finder §7found §e" + item.getAmount() + " " + item.getType().name().replace('_', ' ') + "§7!");
    }

    private void createHiddenTreasureChest(org.bukkit.Location location, UUID owner) {
        Block block = location.getBlock();
        if (!block.getType().isAir() || isSpawnSafe(location)) return;
        block.setType(Material.CHEST);
        org.bukkit.block.BlockState state = block.getState();
        if (!(state instanceof Chest chest)) return;
        chest.setCustomName("§6Hidden Treasure");
        chest.getPersistentDataContainer().set(treasureOwnerKey, PersistentDataType.STRING, owner.toString());
        List<String> lootTable = getConfig().getStringList("treasure-finder.chest-loot");
        if (!lootTable.isEmpty()) {
            int rewardCount = ThreadLocalRandom.current().nextInt(3, 6);
            for (int i = 0; i < rewardCount; i++) {
                String entry = lootTable.get(ThreadLocalRandom.current().nextInt(lootTable.size()));
                String[] parts = entry.split(":");
                if (parts.length != 3) continue;
                Material reward = Material.matchMaterial(parts[0].trim());
                if (reward == null || !reward.isItem()) continue;
                try {
                    int minimum = Integer.parseInt(parts[1].trim());
                    int maximum = Integer.parseInt(parts[2].trim());
                    if (minimum < 1 || maximum < minimum) continue;
                    int amount = ThreadLocalRandom.current().nextInt(minimum, maximum + 1);
                    chest.getBlockInventory().addItem(new ItemStack(reward, amount));
                } catch (NumberFormatException ignored) {}
            }
        }
        chest.update(true, false);
    }

    private boolean isOwnedTreasureChest(Block block) {
        if (!(block.getState() instanceof Chest chest)) return false;
        return chest.getPersistentDataContainer().has(treasureOwnerKey, PersistentDataType.STRING);
    }

    private String hiddenTreasureOwner(org.bukkit.inventory.Inventory inventory) {
        org.bukkit.inventory.InventoryHolder holder = inventory.getHolder();
        if (holder instanceof Chest chest) {
            return chest.getPersistentDataContainer().get(treasureOwnerKey, PersistentDataType.STRING);
        }
        if (holder instanceof org.bukkit.block.DoubleChest doubleChest) {
            if (doubleChest.getLeftSide() instanceof Chest left) {
                String owner = left.getPersistentDataContainer().get(treasureOwnerKey, PersistentDataType.STRING);
                if (owner != null) return owner;
            }
            if (doubleChest.getRightSide() instanceof Chest right) {
                return right.getPersistentDataContainer().get(treasureOwnerKey, PersistentDataType.STRING);
            }
        }
        return null;
    }

    @EventHandler
    public void onHiddenTreasureOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        String owner = hiddenTreasureOwner(event.getInventory());
        if (owner != null && !owner.equals(player.getUniqueId().toString())) {
            event.setCancelled(true);
            player.sendMessage("§cThis hidden treasure belongs to another player.");
        }
    }

    @EventHandler
    public void onHiddenTreasureHopperMove(InventoryMoveItemEvent event) {
        if (hiddenTreasureOwner(event.getSource()) != null || hiddenTreasureOwner(event.getDestination()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHiddenTreasureBreak(BlockBreakEvent event) {
        if (!(event.getBlock().getState() instanceof Chest chest)) return;
        String owner = chest.getPersistentDataContainer().get(treasureOwnerKey, PersistentDataType.STRING);
        if (owner != null && !owner.equals(event.getPlayer().getUniqueId().toString())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cThis hidden treasure belongs to another player.");
        }
    }

    @EventHandler
    public void onMangoPickaxeMine(BlockBreakEvent event) {
        if (event.isCancelled()) return;
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() != Material.NETHERITE_PICKAXE || !tool.hasItemMeta()
                || !tool.getItemMeta().getPersistentDataContainer().has(toolIdKey, PersistentDataType.STRING)
                || !"mango_pickaxe".equals(tool.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING))) return;
        if (isToolExpired(tool)) {
            player.getInventory().setItemInMainHand(null);
            player.sendMessage("§cYour Mango Pickaxe has expired.");
            event.setCancelled(true);
            return;
        }

        Vector direction = player.getLocation().getDirection();
        double ax = Math.abs(direction.getX()), ay = Math.abs(direction.getY()), az = Math.abs(direction.getZ());
        int[][] offsets = new int[8][2];
        int index = 0;
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) continue;
                offsets[index++] = new int[]{a, b};
            }
        }
        for (int[] offset : offsets) {
            int dx = 0, dy = 0, dz = 0;
            if (ay >= ax && ay >= az) { dx = offset[0]; dz = offset[1]; }
            else if (ax >= az) { dy = offset[0]; dz = offset[1]; }
            else { dx = offset[0]; dy = offset[1]; }

            Block extra = event.getBlock().getRelative(dx, dy, dz);
            if (extra.getType().isAir() || extra.getState() instanceof TileState || isProtectedToolBlock(extra.getType()) || isSpawnSafe(extra.getLocation())) continue;
            extra.breakNaturally(tool);
            if (!damageExtraToolUse(player, tool)) break;
            tool = player.getInventory().getItemInMainHand();
            if (tool == null || tool.getType().isAir()) break;
        }
    }






    @EventHandler
    public void onBreezeTotemPop(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.isCancelled() || event.getHand() == null) return;
        ItemStack used = player.getInventory().getItem(event.getHand());
        if (used == null || !used.hasItemMeta()
                || !"breeze_totem".equals(used.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING))) return;
        if (isToolExpired(used)) {
            player.sendMessage("§cYour Breeze Totem has expired.");
            return;
        }
        if (isSpawnSafe(player.getLocation())) return;
        double range = getConfig().getDouble("abilities.wind-warden-range", 8.0);
        int pushed = 0;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.equals(player) || !target.getWorld().equals(player.getWorld())
                    || isSpawnSafe(target.getLocation())
                    || target.getLocation().distanceSquared(player.getLocation()) > range * range) continue;
            Vector away = target.getLocation().toVector().subtract(player.getLocation().toVector());
            if (away.lengthSquared() < 0.001) away = player.getLocation().getDirection();
            away.normalize().multiply(getConfig().getDouble("abilities.wind-warden-strength", 2.5));
            away.setY(getConfig().getDouble("abilities.wind-warden-lift", 0.8));
            target.setVelocity(away);
            pushed++;
        }
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1, 0), 70, 1.2, 0.8, 1.2, 0.15);
        player.sendMessage("§bWind Warden activated. Pushed back " + pushed + " nearby player(s).");
    }

    @EventHandler
    public void onBreezeAbility(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || !held.hasItemMeta()) return;
        String id = held.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING);
        if (!"breeze_sword".equals(id) && !"breeze_spear".equals(id)) return;
        event.setCancelled(true);
        if (isToolExpired(held)) {
            player.getInventory().setItemInMainHand(null);
            player.sendMessage("§cThat Breeze tool has expired.");
            return;
        }
        if (isSpawnSafe(player.getLocation())) {
            player.sendMessage("§cBreeze abilities cannot be used inside the spawn safe zone.");
            return;
        }
        if ("breeze_sword".equals(id)) {
            Player target = getAimedPlayer(player, getConfig().getDouble("abilities.frost-trap-range", 10.0));
            if (target == null || isSpawnSafe(target.getLocation())) {
                player.sendMessage("§7Aim at a player outside spawn to use Frost Trap.");
                return;
            }
            long cooldown = Math.max(0L, getConfig().getLong("abilities.frost-trap-cooldown-seconds", 45L));
            if (cooldown > 0L && !useAbilityCooldown(player, "frost-trap", cooldown * 1000L)) return;
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 255, false, true, true));
            target.getWorld().spawnParticle(Particle.BLOCK, target.getLocation().add(0, 1, 0),
                    45, 0.45, 0.75, 0.45, Material.ICE.createBlockData());
            target.sendMessage("§bFrost Trap: you are frozen!");
            player.sendMessage("§bFrost Trap activated on " + target.getName() + ".");
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (target.isOnline()) {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 1, false, true, true));
                    target.sendMessage("§bFrost Trap released. Slowness remains briefly.");
                }
            }, 60L);
        } else {
            long cooldown = Math.max(0L, getConfig().getLong("abilities.wind-surge-cooldown-seconds", 30L));
            if (cooldown > 0L && !useAbilityCooldown(player, "wind-surge", cooldown * 1000L)) return;
            double range = getConfig().getDouble("abilities.wind-surge-range", 8.0);
            int hit = 0;
            for (Player target : Bukkit.getOnlinePlayers()) {
                if (target.equals(player) || isSpawnSafe(target.getLocation())) continue;
                if (target.getWorld().equals(player.getWorld()) && target.getLocation().distanceSquared(player.getLocation()) <= range * range) {
                    Vector push = target.getLocation().toVector().subtract(player.getLocation().toVector());
                    if (push.lengthSquared() < 0.001) push = player.getLocation().getDirection();
                    push.normalize().multiply(getConfig().getDouble("abilities.wind-surge-strength", 2.0));
                    push.setY(getConfig().getDouble("abilities.wind-surge-lift", 0.7));
                    target.setVelocity(push);
                    hit++;
                }
            }
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 1, false, true, true));
            player.sendMessage("§bWind Surge hit " + hit + " nearby player(s). Speed II granted for 5 seconds.");
        }
    }

    private boolean useAbilityCooldown(Player player, String ability, long durationMillis) {
        String key = player.getUniqueId() + ":" + ability;
        String path = "cooldowns." + player.getUniqueId() + "." + ability;
        long now = System.currentTimeMillis();
        long readyAt = abilityCooldowns.getOrDefault(key, mangcoinsConfig.getLong(path, 0L));
        if (readyAt > now) {
            long seconds = Math.max(1, (readyAt - now + 999) / 1000);
            player.sendActionBar(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize("§c" + ability.replace('-', ' ') + " ready in " + seconds + "s"));
            return false;
        }
        long previousReadyAt = mangcoinsConfig.getLong(path, 0L);
        long nextReadyAt = now + durationMillis;
        abilityCooldowns.put(key, nextReadyAt);
        mangcoinsConfig.set(path, nextReadyAt);
        if (!saveMangcoins()) {
            abilityCooldowns.remove(key);
            mangcoinsConfig.set(path, previousReadyAt > 0 ? previousReadyAt : null);
            player.sendActionBar(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                    .deserialize("§cCould not save your ability cooldown. Try again."));
            return false;
        }
        return true;
    }

    private Player getAimedPlayer(Player player, double range) {
        Vector direction = player.getEyeLocation().getDirection().normalize();
        Player closest = null;
        double closestDistance = range + 1.0;
        for (Player candidate : Bukkit.getOnlinePlayers()) {
            if (candidate.equals(player) || !candidate.getWorld().equals(player.getWorld())) continue;
            Vector to = candidate.getEyeLocation().toVector().subtract(player.getEyeLocation().toVector());
            double distance = to.length();
            if (distance > range || distance < 0.01) continue;
            double alignment = direction.dot(to.normalize());
            if (alignment < 0.94) continue;
            if (distance < closestDistance) {
                closest = candidate;
                closestDistance = distance;
            }
        }
        return closest;
    }

    @EventHandler
    public void onMangoHoeUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null) return;
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() != Material.NETHERITE_HOE || !tool.hasItemMeta()
                || !"mango_hoe".equals(tool.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING))) return;
        Block center = event.getClickedBlock();
        if (isSpawnSafe(center.getLocation())) {
            event.setCancelled(true);
            player.sendMessage("§cMango Hoe abilities are disabled inside the spawn safe zone.");
            return;
        }
        if (center.getType() == Material.FARMLAND && isFarmCrop(center.getRelative(0, 1, 0).getType())) {
            center = center.getRelative(0, 1, 0);
        }
        if (!isFarmCrop(center.getType()) && !isTillable(center.getType())) return;
        event.setCancelled(true);
        if (isToolExpired(tool)) {
            player.getInventory().setItemInMainHand(null);
            player.sendMessage("§cYour Mango Hoe has expired.");
            return;
        }
        int changed = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block target = center.getRelative(dx, 0, dz);
                if (isSpawnSafe(target.getLocation())) continue;
                boolean processed = false;
                if (isFarmCrop(target.getType()) && target.getBlockData() instanceof Ageable ageable
                        && ageable.getAge() >= ageable.getMaximumAge()) {
                    Collection<ItemStack> drops = target.getDrops(tool, player);
                    for (ItemStack drop : drops) {
                        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(drop);
                        for (ItemStack leftover : leftovers.values()) target.getWorld().dropItemNaturally(target.getLocation(), leftover);
                    }
                    Material seed = farmSeed(target.getType());
                    if (seed != null && player.getInventory().contains(seed)) {
                        player.getInventory().removeItem(new ItemStack(seed, 1));
                        ageable.setAge(0);
                        target.setBlockData(ageable);
                    } else {
                        target.setType(Material.AIR);
                    }
                    changed++;
                    processed = true;
                } else if (isTillable(target.getType()) && target.getRelative(0, 1, 0).getType().isAir()) {
                    target.setType(Material.FARMLAND);
                    changed++;
                    processed = true;
                }
                if (processed) {
                    if (!damageExtraToolUse(player, tool)) return;
                    tool = player.getInventory().getItemInMainHand();
                    if (tool == null || tool.getType().isAir()) return;
                }
            }
        }
        if (changed > 0) player.sendMessage("§6Mango Hoe §7processed " + changed + " farm blocks.");
    }

    private boolean isFarmCrop(Material material) {
        return material == Material.WHEAT || material == Material.CARROTS
                || material == Material.POTATOES || material == Material.BEETROOTS
                || material == Material.NETHER_WART;
    }

    private Material farmSeed(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }

    private boolean isTillable(Material material) {
        return material == Material.DIRT || material == Material.GRASS_BLOCK || material == Material.COARSE_DIRT;
    }

    @EventHandler
    public void onMangoAxeMine(BlockBreakEvent event) {
        if (event.isCancelled()) return;
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType() != Material.NETHERITE_AXE || !tool.hasItemMeta()
                || !"mango_axe".equals(tool.getItemMeta().getPersistentDataContainer().get(toolIdKey, PersistentDataType.STRING))) return;
        if (isToolExpired(tool)) {
            player.getInventory().setItemInMainHand(null);
            player.sendMessage("§cYour Mango Axe has expired.");
            event.setCancelled(true);
            return;
        }
        Block start = event.getBlock();
        if (isSpawnSafe(start.getLocation()) || !isTreeLog(start.getType())) return;

        ArrayDeque<Block> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        List<Block> connectedLogs = new ArrayList<>();
        queue.add(start);
        while (!queue.isEmpty() && connectedLogs.size() < 256) {
            Block current = queue.removeFirst();
            String key = current.getX() + ":" + current.getY() + ":" + current.getZ();
            if (!visited.add(key) || !isTreeLog(current.getType())) continue;
            if (Math.abs(current.getX() - start.getX()) > 16
                    || Math.abs(current.getY() - start.getY()) > 16
                    || Math.abs(current.getZ() - start.getZ()) > 16) continue;
            connectedLogs.add(current);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dy == 0 && dz == 0) continue;
                Block neighbor = current.getRelative(dx, dy, dz);
                if (!visited.contains(neighbor.getX() + ":" + neighbor.getY() + ":" + neighbor.getZ())
                        && isTreeLog(neighbor.getType()) && !isSpawnSafe(neighbor.getLocation())) queue.addLast(neighbor);
            }
        }
        for (Block log : connectedLogs) {
            if (log.equals(start) || log.getType().isAir()) continue;
            log.breakNaturally(tool);
            if (!damageExtraToolUse(player, tool)) break;
            tool = player.getInventory().getItemInMainHand();
            if (tool == null || tool.getType().isAir()) break;
        }
    }

    private boolean isTreeLog(Material material) {
        String name = material.name();
        return name.endsWith("_LOG") || name.endsWith("_WOOD")
                || name.endsWith("_STEM") || name.endsWith("_HYPHAE");
    }

    private boolean isToolExpired(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return false;
        Long expiry = stack.getItemMeta().getPersistentDataContainer().get(toolExpiryKey, PersistentDataType.LONG);
        return expiry != null && expiry <= System.currentTimeMillis();
    }

    private void expireTools() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack[] contents = player.getInventory().getContents();
            boolean changed = false;
            for (int i = 0; i < contents.length; i++) {
                ItemStack stack = contents[i];
                if (stack == null || !stack.hasItemMeta()) continue;
                Long expiry = stack.getItemMeta().getPersistentDataContainer().get(toolExpiryKey, PersistentDataType.LONG);
                if (expiry != null && expiry <= now) {
                    contents[i] = null;
                    changed = true;
                }
            }
            if (changed) {
                player.getInventory().setContents(contents);
                player.sendMessage("§cAn expired Breezy tool was removed from your inventory.");
            }
        }
        for (World world : Bukkit.getWorlds()) {
            for (Item dropped : world.getEntitiesByClass(Item.class)) {
                if (isToolExpired(dropped.getItemStack())) dropped.remove();
            }
        }
    }

    private boolean isProtectedToolBlock(Material material) {
        return switch (material) {
            case BEDROCK, BARRIER, END_PORTAL_FRAME, END_PORTAL, END_GATEWAY,
                    COMMAND_BLOCK, CHAIN_COMMAND_BLOCK, REPEATING_COMMAND_BLOCK,
                    STRUCTURE_BLOCK, JIGSAW, MOVING_PISTON -> true;
            default -> false;
        };
    }

    private boolean damageExtraToolUse(Player player, ItemStack tool) {
        ItemMeta meta = tool.getItemMeta();
        if (!(meta instanceof Damageable damageable)) return true;
        Enchantment unbreaking = Enchantment.getByKey(NamespacedKey.minecraft("unbreaking"));
        int level = unbreaking == null ? 0 : meta.getEnchantLevel(unbreaking);
        if (ThreadLocalRandom.current().nextInt(level + 1) != 0) return true;
        int nextDamage = damageable.getDamage() + 1;
        if (nextDamage >= tool.getType().getMaxDurability()) {
            player.getInventory().setItemInMainHand(null);
            player.sendMessage("§cYour Mango Pickaxe broke.");
            return false;
        }
        damageable.setDamage(nextDamage);
        tool.setItemMeta(meta);
        player.getInventory().setItemInMainHand(tool);
        return true;
    }

    private void applyWorldRules() {
        for (World world : Bukkit.getWorlds()) {
            world.setDifficulty(Difficulty.HARD);
            // Border sizes are diameters in blocks, centered on the world origin.
            double borderSize = switch (world.getEnvironment()) {
                case NORMAL -> 450_000.0;
                case NETHER -> 56_250.0;
                case THE_END -> 350_000.0;
                default -> 50_000.0;
            };
            world.getWorldBorder().setCenter(0.0, 0.0);
            world.getWorldBorder().setSize(borderSize);
            world.setGameRule(GameRule.KEEP_INVENTORY, false);
            world.setGameRule(GameRule.DO_INSOMNIA, true);
            world.setGameRule(GameRule.NATURAL_REGENERATION, true);
            world.setGameRule(GameRule.PLAYERS_SLEEPING_PERCENTAGE, 101);
        }
    }

    private void createScoreboard(Player player) {
        var manager = Bukkit.getScoreboardManager();
        if (manager == null) return;
        Scoreboard board = manager.getNewScoreboard();
        Objective objective = board.registerNewObjective("breezy", "dummy", "§b§l☁ BREEZY SMP ☁");
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        playerBoards.put(player.getUniqueId(), board);
        playerObjectives.put(player.getUniqueId(), objective);
        scoreboardLines.put(player.getUniqueId(), new ArrayList<>());
        player.setScoreboard(board);
        updateScoreboard(player);
    }

    private void refreshScoreboards() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!playerObjectives.containsKey(player.getUniqueId())) createScoreboard(player);
            else updateScoreboard(player);
        }
    }

    private void updateScoreboard(Player player) {
        UUID uuid = player.getUniqueId();
        Objective objective = playerObjectives.get(uuid);
        Scoreboard board = playerBoards.get(uuid);
        if (objective == null || board == null) return;
        for (String old : scoreboardLines.getOrDefault(uuid, List.of())) board.resetScores(old);
        List<String> lines = new ArrayList<>();
        if (social.getBoolean("settings." + uuid + ".show-money", true)) lines.add("§7Money: §a" + format(balance(uuid)));
        if (social.getBoolean("settings." + uuid + ".show-mangcoins", true)) lines.add("§7Mangcoins: §6" + mangcoins.getOrDefault(uuid, 0));
        if (social.getBoolean("settings." + uuid + ".show-players", true)) lines.add("§7Players: §f" + Bukkit.getOnlinePlayers().size());
        if (social.getBoolean("settings." + uuid + ".show-ping", true)) lines.add("§7Ping: §f" + Math.max(0, player.getPing()) + "ms");
        if (!social.getBoolean("settings." + uuid + ".scoreboard-enabled", true)) lines.clear();
        int score = lines.size();
        for (String line : lines) objective.getScore(line).setScore(score--);
        scoreboardLines.put(uuid, lines);
    }


    @EventHandler
    public void onGlobalChat(AsyncPlayerChatEvent event) {
        long now = System.currentTimeMillis();
        UUID uuid = event.getPlayer().getUniqueId();
        if (!social.getBoolean("settings." + uuid + ".public-chat", true)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cPublic chat is disabled in your settings.");
            return;
        }
        Long previous = lastChatMessage.putIfAbsent(uuid, now);
        if (previous != null && now - previous < 5_000L) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cPlease wait before sending another chat message.");
            return;
        }
        lastChatMessage.put(uuid, now);
    }


    @EventHandler(priority = EventPriority.LOWEST)
    public void onSpawnProtectionBlockBreak(BlockBreakEvent event) {
        if (!event.getPlayer().isOp() && isSpawnSafe(event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cBlock breaking is disabled inside the spawn safe zone.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSpawnProtectionBlockPlace(BlockPlaceEvent event) {
        if (!event.getPlayer().isOp() && isSpawnSafe(event.getBlockPlaced().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cBlock placing is disabled inside the spawn safe zone.");
        }
    }

    @EventHandler
    public void onSpawnEntityExplosion(EntityExplodeEvent event) {
        if (isSpawnSafe(event.getEntity().getLocation())) {
            event.setCancelled(true);
            return;
        }
        // Explosions outside spawn must not destroy blocks inside the protected radius.
        event.blockList().removeIf(block -> isSpawnSafe(block.getLocation()) || isOwnedTreasureChest(block));
    }

    @EventHandler
    public void onSpawnBlockExplosion(BlockExplodeEvent event) {
        if (isSpawnSafe(event.getBlock().getLocation())) {
            event.setCancelled(true);
            return;
        }
        // Filter the affected blocks as well as checking the explosion origin.
        event.blockList().removeIf(block -> isSpawnSafe(block.getLocation()) || isOwnedTreasureChest(block));
    }

    @EventHandler
    public void onCombatDamage(EntityDamageByEntityEvent event) {
        if (event.isCancelled() || !(event.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (event.getDamager() instanceof Player direct) attacker = direct;
        else if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) attacker = shooter;
        if (attacker == null || attacker.equals(victim)) return;
        if (isSpawnSafe(victim.getLocation()) || isSpawnSafe(attacker.getLocation())) { event.setCancelled(true); return; }
        long until = System.currentTimeMillis() + 20_000L;
        combatUntil.put(attacker.getUniqueId(), until);
        combatUntil.put(victim.getUniqueId(), until);
    }

    private boolean inCombat(Player player) {
        return combatUntil.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    private void saveHomes() {
        if (homes == null || homesFile == null) return;
        try { homes.save(homesFile); }
        catch (IOException exception) { getLogger().severe("Could not save homes: " + exception.getMessage()); }
    }

    private boolean isSpawnSafe(Location location) {
        if (location.getWorld() == null || !location.getWorld().getName().equals(getConfig().getString("spawn-world", "world"))) return false;
        Location spawn = location.getWorld().getSpawnLocation();
        double dx = location.getX() - spawn.getX();
        double dz = location.getZ() - spawn.getZ();
        return dx * dx + dz * dz <= 200.0 * 200.0;
    }

    private int storeHomeLimit(UUID uuid) {
        int limit = 3;
        long now = System.currentTimeMillis();
        for (String tier : List.of("breeze", "gust", "storm")) {
            long expiry = mangcoinsConfig.getLong("store-ranks." + uuid + "." + tier, 0L);
            if (expiry == -1L || expiry > now)
                limit = Math.max(limit, Math.min(100, getConfig().getInt("rank-home-limits." + tier, 3)));
        }
        return limit;
    }

    private boolean setHomeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length > 1) { player.sendMessage("Usage: /sethome [name]"); return true; }
        if (isSpawnSafe(player.getLocation())) { player.sendMessage("You cannot set a home inside the spawn safe zone."); return true; }
        String name = args.length == 0 ? "home" : args[0].toLowerCase();
        if (!name.matches("[a-z0-9_-]{1,16}")) { player.sendMessage("Home names can use letters, numbers, _ and - (max 16)."); return true; }
        String root = player.getUniqueId() + ".homes";
        ConfigurationSection section = homes.getConfigurationSection(root);
        if (section == null || !section.contains(name)) {
            int count = section == null ? 0 : section.getKeys(false).size();
            int limit = storeHomeLimit(player.getUniqueId());
            if (count >= limit) { player.sendMessage("You have reached your limit of " + limit + " homes."); return true; }
        }
        Location loc = player.getLocation();
        String home = root + "." + name;
        homes.set(home + ".world", loc.getWorld().getName());
        homes.set(home + ".x", loc.getX());
        homes.set(home + ".y", loc.getY());
        homes.set(home + ".z", loc.getZ());
        homes.set(home + ".yaw", loc.getYaw());
        homes.set(home + ".pitch", loc.getPitch());
        saveHomes();
        player.sendMessage("Saved home '" + name + "'.");
        return true;
    }

    private boolean homeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (inCombat(player)) { player.sendMessage("You cannot teleport while combat-tagged."); return true; }
        if (args.length > 1) { player.sendMessage("Usage: /home [name]"); return true; }
        String name = args.length == 0 ? "home" : args[0].toLowerCase();
        String root = player.getUniqueId() + ".homes." + name;
        if (!homes.contains(root + ".world")) { player.sendMessage("That home does not exist."); return true; }
        World world = Bukkit.getWorld(homes.getString(root + ".world", ""));
        if (world == null) { player.sendMessage("That home's world is unavailable."); return true; }
        Location destination = new Location(world, homes.getDouble(root + ".x"), homes.getDouble(root + ".y"),
                homes.getDouble(root + ".z"), (float) homes.getDouble(root + ".yaw"), (float) homes.getDouble(root + ".pitch"));
        player.sendMessage("Teleporting in 3 seconds. Don't enter combat.");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) return;
            if (inCombat(player)) { player.sendMessage("Teleport cancelled: you are combat-tagged."); return; }
            player.teleport(destination);
            player.sendMessage("Teleported to home '" + name + "'.");
        }, 60L);
        return true;
    }

    private boolean deleteHomeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length != 1) { player.sendMessage("Usage: /delhome <name>"); return true; }
        String root = player.getUniqueId() + ".homes." + args[0].toLowerCase();
        if (!homes.contains(root)) { player.sendMessage("That home does not exist."); return true; }
        homes.set(root, null);
        saveHomes();
        player.sendMessage("Deleted home '" + args[0] + "'.");
        return true;
    }

    // Random teleport is available only from the protected spawn zone.
    private final Set<UUID> pendingRtp = new HashSet<>();

    private boolean rtpCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (!isSpawnSafe(player.getLocation())) { player.sendMessage("§cYou must be at spawn to use /rtp!"); return true; }
        UUID id = player.getUniqueId();
        if (!pendingRtp.add(id)) { player.sendMessage("§cA random teleport is already being prepared."); return true; }
        World world = player.getWorld();
        player.sendMessage("§7Finding a random safe location...");
        findRtp(player, world, 12);
        return true;
    }

    private void findRtp(Player player, World world, int attempts) {
        if (!player.isOnline() || !isSpawnSafe(player.getLocation())) { pendingRtp.remove(player.getUniqueId()); return; }
        if (attempts <= 0) { pendingRtp.remove(player.getUniqueId()); player.sendMessage("§cCould not find a safe location. Try again."); return; }
        Location spawn = world.getSpawnLocation();
        int x = spawn.getBlockX() + java.util.concurrent.ThreadLocalRandom.current().nextInt(-2000, 2001);
        int z = spawn.getBlockZ() + java.util.concurrent.ThreadLocalRandom.current().nextInt(-2000, 2001);
        if (Math.hypot(x - spawn.getX(), z - spawn.getZ()) < 500
                || !world.getWorldBorder().isInside(new Location(world, x + 0.5, 64, z + 0.5))) {
            findRtp(player, world, attempts - 1); return;
        }
        world.getChunkAtAsync(x >> 4, z >> 4).whenComplete((chunk, error) ->
            Bukkit.getScheduler().runTask(this, () -> {
                if (!player.isOnline() || !isSpawnSafe(player.getLocation())) { pendingRtp.remove(player.getUniqueId()); return; }
                if (error != null || chunk == null) { findRtp(player, world, attempts - 1); return; }
                int y = world.getHighestBlockYAt(x, z, org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES);
                org.bukkit.block.Block ground = world.getBlockAt(x, y, z);
                Material type = ground.getType();
                if (!(type == Material.GRASS_BLOCK || type == Material.STONE || type == Material.SAND
                        || type == Material.SNOW_BLOCK || type == Material.DIRT || type == Material.GRAVEL)
                        || !world.getBlockAt(x, y + 1, z).isPassable()
                        || !world.getBlockAt(x, y + 2, z).isPassable()
                        || world.getBlockAt(x, y + 1, z).isLiquid()
                        || world.getBlockAt(x, y + 2, z).isLiquid()
                        || world.getBlockAt(x, y + 1, z).getType() == Material.FIRE
                        || world.getBlockAt(x, y + 2, z).getType() == Material.FIRE) {
                    findRtp(player, world, attempts - 1); return;
                }
                Location destination = new Location(world, x + 0.5, y + 1, z + 0.5);
                pendingRtp.remove(player.getUniqueId());
                if (player.teleport(destination)) player.sendMessage("§aRandom teleport complete!");
                else player.sendMessage("§cRandom teleport was cancelled.");
            }));
    }

    private boolean spawnCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (inCombat(player)) { player.sendMessage("You cannot teleport while combat-tagged."); return true; }
        World spawnWorld = Bukkit.getWorld(getConfig().getString("spawn-world", "world"));
        if (spawnWorld == null && !Bukkit.getWorlds().isEmpty()) spawnWorld = Bukkit.getWorlds().get(0);
        if (spawnWorld == null) { player.sendMessage("The server spawn world is unavailable."); return true; }
        Location destination = spawnWorld.getSpawnLocation();
        player.sendMessage("Teleporting to spawn in 3 seconds. Don't enter combat.");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) return;
            if (inCombat(player)) { player.sendMessage("Teleport cancelled: you are combat-tagged."); return; }
            player.teleport(destination);
            player.sendMessage("Teleported to spawn.");
        }, 60L);
        return true;
    }

    private boolean tpaCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player requester)) { sender.sendMessage("In-game only."); return true; }
        if (inCombat(requester)) { requester.sendMessage("You cannot use teleport commands while combat-tagged."); return true; }
        if (args.length != 1) { requester.sendMessage("Usage: /tpa <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || target.equals(requester)) { requester.sendMessage("That player is unavailable."); return true; }
        if (!social.getBoolean("settings." + target.getUniqueId() + ".allow-tpa", true)) { requester.sendMessage("That player is not accepting teleport requests."); return true; }
        if (inCombat(target)) { requester.sendMessage("That player is combat-tagged."); return true; }
        tpaRequests.put(target.getUniqueId(), new TpaRequest(requester.getUniqueId(), System.currentTimeMillis() + 60_000L));
        requester.sendMessage("Teleport request sent to " + target.getName() + ".");
        if (social.getBoolean("settings." + target.getUniqueId() + ".tpa-alerts", true))
            target.sendMessage(requester.getName() + " wants to teleport to you. Use /tpaccept or /tpdeny within 60 seconds.");
        return true;
    }

    private boolean tpAcceptCommand(CommandSender sender) {
        if (!(sender instanceof Player target)) { sender.sendMessage("In-game only."); return true; }
        if (inCombat(target)) { target.sendMessage("You cannot use teleport commands while combat-tagged."); return true; }
        TpaRequest request = tpaRequests.remove(target.getUniqueId());
        if (request == null || request.expiresAt() < System.currentTimeMillis()) { target.sendMessage("You have no active teleport requests."); return true; }
        Player requester = Bukkit.getPlayer(request.requester());
        if (requester == null || inCombat(requester)) { target.sendMessage("The requester is unavailable or combat-tagged."); return true; }
        target.sendMessage("Teleporting " + requester.getName() + " in 3 seconds.");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!target.isOnline() || !requester.isOnline() || inCombat(target) || inCombat(requester)) {
                if (target.isOnline()) target.sendMessage("Teleport cancelled.");
                return;
            }
            requester.teleport(target.getLocation());
            requester.sendMessage("Teleport request accepted.");
        }, 60L);
        return true;
    }

    private boolean tpDenyCommand(CommandSender sender) {
        if (!(sender instanceof Player target)) { sender.sendMessage("In-game only."); return true; }
        TpaRequest request = tpaRequests.remove(target.getUniqueId());
        if (request == null) { target.sendMessage("You have no active teleport requests."); return true; }
        Player requester = Bukkit.getPlayer(request.requester());
        if (requester != null) requester.sendMessage(target.getName() + " denied your teleport request.");
        target.sendMessage("Teleport request denied.");
        return true;
    }


    private void saveSocial() {
        if (social == null || socialFile == null) return;
        try { social.save(socialFile); }
        catch (IOException exception) { getLogger().severe("Could not save social settings: " + exception.getMessage()); }
    }

    private List<String> stringList(String path) {
        return new ArrayList<>(social.getStringList(path));
    }

    private void notifyFriends(Player player, boolean joined) {
        List<String> friends = social.getStringList("friends." + player.getUniqueId());
        for (String id : friends) {
            try {
                Player friend = Bukkit.getPlayer(UUID.fromString(id));
                if (friend != null && social.getBoolean("settings." + friend.getUniqueId() + ".friend-alerts", true)) {
                    friend.sendMessage("§7[Friends] §f" + player.getName() + (joined ? " joined." : " left."));
                }
            } catch (IllegalArgumentException ignored) {}
        }
    }

    private ItemStack socialMenuItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) { meta.setDisplayName(name); meta.setLore(lore); item.setItemMeta(meta); }
        return item;
    }

    private ItemStack playerHead(OfflinePlayer owner, String name, List<String> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        org.bukkit.inventory.meta.SkullMeta meta = (org.bukkit.inventory.meta.SkullMeta) item.getItemMeta();
        if (meta != null) { meta.setOwningPlayer(owner); meta.setDisplayName(name); meta.setLore(lore); item.setItemMeta(meta); }
        return item;
    }

    private void openFriendsGui(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 54, "§8Breezy Friends");
        Map<Integer, String> entries = new HashMap<>();
        UUID viewer = player.getUniqueId();
        List<String> friends = social.getStringList("friends." + viewer);
        List<String> requests = social.getStringList("requests." + viewer);
        for (int slot = 45; slot < 54; slot++)
            inventory.setItem(slot, socialMenuItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of()));

        int onlineSlot = 0;
        for (Player candidate : Bukkit.getOnlinePlayers()) {
            if (candidate.equals(player) || friends.contains(candidate.getUniqueId().toString())) continue;
            if (onlineSlot >= 18) break;
            inventory.setItem(onlineSlot, playerHead(candidate, "§a" + candidate.getName(),
                    List.of("§7Online player", "§eClick to send a friend request")));
            entries.put(onlineSlot++, "add:" + candidate.getUniqueId());
        }
        if (onlineSlot == 0) inventory.setItem(8, socialMenuItem(Material.GRAY_STAINED_GLASS_PANE,
                "§7No new online players", List.of("§8No one else is online right now.")));

        int requestSlot = 18;
        for (String id : requests) {
            if (requestSlot >= 27) break;
            try {
                UUID requestId = UUID.fromString(id);
                OfflinePlayer requester = Bukkit.getOfflinePlayer(requestId);
                String name = requester.getName() == null ? "Unknown player" : requester.getName();
                inventory.setItem(requestSlot, playerHead(requester, "§e" + name,
                        List.of("§7Incoming friend request", "§aClick to accept")));
                entries.put(requestSlot++, "accept:" + id);
            } catch (IllegalArgumentException ignored) {}
        }
        if (requestSlot == 18) inventory.setItem(22, socialMenuItem(Material.PAPER,
                "§7No pending requests", List.of("§8Friend requests will appear here.")));

        int friendSlot = 27;
        for (String id : friends) {
            if (friendSlot >= 45) break;
            try {
                UUID friendId = UUID.fromString(id);
                OfflinePlayer friend = Bukkit.getOfflinePlayer(friendId);
                String name = friend.getName() == null ? "Unknown player" : friend.getName();
                boolean online = friend.isOnline();
                inventory.setItem(friendSlot, playerHead(friend, (online ? "§a" : "§7") + name,
                        List.of(online ? "§aOnline" : "§7Offline", "§cClick to remove friend")));
                entries.put(friendSlot++, "remove:" + id);
            } catch (IllegalArgumentException ignored) {}
        }
        if (friendSlot == 27) inventory.setItem(31, socialMenuItem(Material.BARRIER,
                "§7No friends yet", List.of("§8Click an online player above to add them.")));

        inventory.setItem(45, socialMenuItem(Material.COMPARATOR, "§eBreezy Settings", List.of("§7Open your player settings")));
        inventory.setItem(49, socialMenuItem(Material.BOOK, "§bFriends Menu",
                List.of("§7Online players: §f" + onlineSlot, "§7Pending requests: §f" + requests.size(),
                        "§7Friends: §f" + friends.size(), "§8Use /friend add <player> for requests.")));
        inventory.setItem(53, socialMenuItem(Material.CLOCK, "§eRefresh", List.of("§7Update online players and requests")));
        friendsGuiEntries.put(viewer, entries);
        player.openInventory(inventory);
    }

    private void openFriendRemovalConfirm(Player player, UUID friendId) {
        OfflinePlayer friend = Bukkit.getOfflinePlayer(friendId);
        String name = friend.getName() == null ? "this player" : friend.getName();
        Inventory inventory = Bukkit.createInventory(null, 27, "§8Remove Friend?");
        inventory.setItem(11, socialMenuItem(Material.LIME_CONCRETE, "§aYes, remove " + name, List.of("§7Confirm friend removal")));
        inventory.setItem(15, socialMenuItem(Material.RED_CONCRETE, "§cCancel", List.of("§7Keep this player as a friend")));
        inventory.setItem(13, playerHead(friend, "§e" + name, List.of("§7Friend")));
        pendingFriendRemovals.put(player.getUniqueId(), friendId);
        player.openInventory(inventory);
    }

    private void acceptFriendRequest(Player player, UUID friendId) {
        UUID ownId = player.getUniqueId();
        List<String> pending = stringList("requests." + ownId);
        if (!pending.remove(friendId.toString())) {
            player.sendMessage("§cThat friend request is no longer available.");
            openFriendsGui(player);
            return;
        }
        List<String> mine = stringList("friends." + ownId);
        List<String> theirs = stringList("friends." + friendId);
        if (!mine.contains(friendId.toString())) mine.add(friendId.toString());
        if (!theirs.contains(ownId.toString())) theirs.add(ownId.toString());
        social.set("requests." + ownId, pending);
        social.set("friends." + ownId, mine);
        social.set("friends." + friendId, theirs);
        saveSocial();
        String friendName = Bukkit.getOfflinePlayer(friendId).getName();
        player.sendMessage("§aYou are now friends with " + (friendName == null ? "that player" : friendName) + ".");
        Player onlineFriend = Bukkit.getPlayer(friendId);
        if (onlineFriend != null) onlineFriend.sendMessage("§aYou are now friends with " + player.getName() + ".");
        openFriendsGui(player);
    }

    private void removeFriend(Player player, UUID friendId) {
        UUID ownId = player.getUniqueId();
        List<String> mine = stringList("friends." + ownId);
        List<String> theirs = stringList("friends." + friendId);
        if (!mine.remove(friendId.toString())) player.sendMessage("§cThat player is no longer on your friends list.");
        else {
            theirs.remove(ownId.toString());
            social.set("friends." + ownId, mine);
            social.set("friends." + friendId, theirs);
            saveSocial();
            String name = Bukkit.getOfflinePlayer(friendId).getName();
            player.sendMessage("§eRemoved " + (name == null ? "that player" : name) + " from your friends.");
            Player onlineFriend = Bukkit.getPlayer(friendId);
            if (onlineFriend != null) onlineFriend.sendMessage("§e" + player.getName() + " removed you from their friends list.");
        }
        pendingFriendRemovals.remove(ownId);
        openFriendsGui(player);
    }

    private boolean friendCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("list") || args[0].equalsIgnoreCase("browse")) {
            openFriendsGui(player); return true;
        }
        if (args.length != 2) { player.sendMessage("Usage: /friend [list|add|accept|remove] [player]"); return true; }
        Player target = Bukkit.getPlayerExact(args[1]);
        switch (args[0].toLowerCase()) {
            case "add" -> {
                if (target == null || target.equals(player)) { player.sendMessage("That player must be online and cannot be yourself."); return true; }
                if (social.getStringList("friends." + player.getUniqueId()).contains(target.getUniqueId().toString())) {
                    player.sendMessage("You are already friends."); return true;
                }
                List<String> pending = stringList("requests." + target.getUniqueId());
                if (pending.contains(player.getUniqueId().toString())) { player.sendMessage("You already sent that player a request."); return true; }
                pending.add(player.getUniqueId().toString());
                social.set("requests." + target.getUniqueId(), pending);
                saveSocial();
                player.sendMessage("Friend request sent to " + target.getName() + ".");
                if (social.getBoolean("settings." + target.getUniqueId() + ".request-alerts", true))
                    target.sendMessage("§a" + player.getName() + " sent you a friend request. Open §f/friends §ato accept.");
                return true;
            }
            case "accept" -> {
                if (target == null) { player.sendMessage("That player must be online by name. Open /friends to accept saved requests."); return true; }
                acceptFriendRequest(player, target.getUniqueId()); return true;
            }
            case "remove" -> {
                if (target == null) { player.sendMessage("That player must be online by name. Use /friends for your saved list."); return true; }
                openFriendRemovalConfirm(player, target.getUniqueId()); return true;
            }
            default -> { player.sendMessage("Usage: /friend [list|add|accept|remove] [player]"); return true; }
        }
    }

    private ItemStack settingItem(Material material, String name, String state) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) { meta.setDisplayName("§e" + name); meta.setLore(List.of("§7Status: " + state, "§8Click to toggle")); item.setItemMeta(meta); }
        return item;
    }

    private boolean settingsCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        openSettingsPage(player, 0);
        return true;
    }

    private void openSettingsPage(Player player, int page) {
        page = Math.max(0, Math.min(3, page));
        settingsPages.put(player.getUniqueId(), page);
        String[] names = {"Chat", "Notifications", "Privacy", "Scoreboard"};
        Material[] icons = {Material.WRITABLE_BOOK, Material.BELL, Material.ENDER_EYE, Material.PAINTING};
        Inventory inventory = Bukkit.createInventory(null, 54, "§8Breezy Settings §7| §f" + names[page]);
        for (int slot = 0; slot < 54; slot++) {
            if (slot < 9 || slot > 44 || slot % 9 == 0 || slot % 9 == 8)
                inventory.setItem(slot, socialMenuItem(Material.BLACK_STAINED_GLASS_PANE, " ", List.of()));
        }
        String base = "settings." + player.getUniqueId() + ".";
        for (int i = 0; i < 4; i++) {
            boolean selected = i == page;
            inventory.setItem(45 + i, socialMenuItem(selected ? Material.LIME_STAINED_GLASS_PANE : icons[i],
                    (selected ? "§a§l" : "§e") + names[i], List.of(selected ? "§7Currently viewing" : "§7Open " + names[i] + " settings")));
        }
        inventory.setItem(49, socialMenuItem(Material.PLAYER_HEAD, "§bFriends", List.of("§7Manage friends and requests", "§eClick to open")));
        inventory.setItem(53, socialMenuItem(Material.BARRIER, "§cClose", List.of("§7Close settings")));
        String[] keys;
        String[] labels;
        Material[] materials;
        if (page == 0) {
            keys = new String[]{"public-chat", "pm-enabled"};
            labels = new String[]{"Public Chat", "Private Messages"};
            materials = new Material[]{Material.OAK_SIGN, Material.WRITABLE_BOOK};
        } else if (page == 1) {
            keys = new String[]{"friend-alerts", "request-alerts", "payment-alerts", "auction-alerts", "tpa-alerts", "order-alerts"};
            labels = new String[]{"Friend Join Alerts", "Friend Request Alerts", "Payment Alerts", "Auction Sold Alerts", "TPA Request Alerts", "Buy Order Alerts"};
            materials = new Material[]{Material.PLAYER_HEAD, Material.PAPER, Material.GOLD_INGOT, Material.CHEST, Material.ENDER_PEARL, Material.BARREL};
        } else if (page == 2) {
            keys = new String[]{"allow-tpa", "allow-pay"};
            labels = new String[]{"Accept TPA Requests", "Accept Payments"};
            materials = new Material[]{Material.ENDER_PEARL, Material.EMERALD};
        } else {
            keys = new String[]{"scoreboard-enabled", "show-money", "show-mangcoins", "show-players", "show-ping"};
            labels = new String[]{"Scoreboard", "Show Money", "Show Mangcoins", "Show Players", "Show Ping"};
            materials = new Material[]{Material.PAINTING, Material.GOLD_INGOT, Material.SUNFLOWER, Material.PLAYER_HEAD, Material.CLOCK};
        }
        int[] slots = {20, 22, 24, 29, 31, 33};
        for (int i = 0; i < keys.length; i++) {
            boolean enabled = social.getBoolean(base + keys[i], true);
            inventory.setItem(slots[i], settingItem(enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                    labels[i], enabled ? "§aON" : "§cOFF"));
        }
        player.openInventory(inventory);
    }

    @EventHandler
    public void onSocialGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        boolean friendsMenu = "§8Breezy Friends".equals(title);
        boolean settingsMenu = title.startsWith("§8Breezy Settings §7| §f");
        boolean removeConfirm = "§8Remove Friend?".equals(title);
        if (!friendsMenu && !settingsMenu && !removeConfirm) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        UUID ownId = player.getUniqueId();
        if (removeConfirm) {
            UUID friendId = pendingFriendRemovals.get(ownId);
            if (friendId == null) { player.closeInventory(); return; }
            if (slot == 11) removeFriend(player, friendId);
            else if (slot == 15) { pendingFriendRemovals.remove(ownId); openFriendsGui(player); }
            return;
        }
        if (settingsMenu) {
            int page = settingsPages.getOrDefault(ownId, 0);
            if (slot >= 45 && slot <= 48) { openSettingsPage(player, slot - 45); return; }
            if (slot == 49) { openFriendsGui(player); return; }
            if (slot == 53) { player.closeInventory(); return; }
            String[][] pageKeys = {
                {"public-chat", "pm-enabled"},
                {"friend-alerts", "request-alerts", "payment-alerts", "auction-alerts", "tpa-alerts", "order-alerts"},
                {"allow-tpa", "allow-pay"},
                {"scoreboard-enabled", "show-money", "show-mangcoins", "show-players", "show-ping"}
            };
            int[][] toggleSlots = {
                {20, 22},
                {20, 22, 24, 29, 31, 33},
                {20, 22},
                {20, 22, 24, 29, 31}
            };
            for (int i = 0; i < pageKeys[page].length; i++) {
                if (slot == toggleSlots[page][i]) {
                    String path = "settings." + ownId + "." + pageKeys[page][i];
                    social.set(path, !social.getBoolean(path, true));
                    saveSocial();
                    if (page == 3) updateScoreboard(player);
                    openSettingsPage(player, page);
                    return;
                }
            }
            return;
        }
        if (slot == 45) { settingsCommand(player); return; }
        if (slot == 53) { openFriendsGui(player); return; }
        String action = friendsGuiEntries.getOrDefault(ownId, Map.of()).get(slot);
        if (action == null) return;
        String[] parts = action.split(":", 2);
        if (parts.length != 2) return;
        try {
            UUID targetId = UUID.fromString(parts[1]);
            switch (parts[0]) {
                case "add" -> {
                    Player target = Bukkit.getPlayer(targetId);
                    if (target == null || target.equals(player)) { openFriendsGui(player); return; }
                    List<String> pending = stringList("requests." + targetId);
                    if (social.getStringList("friends." + ownId).contains(parts[1])) player.sendMessage("§eYou are already friends.");
                    else if (!pending.contains(ownId.toString())) {
                        pending.add(ownId.toString()); social.set("requests." + targetId, pending); saveSocial();
                        player.sendMessage("§aFriend request sent to " + target.getName() + ".");
                        if (social.getBoolean("settings." + targetId + ".request-alerts", true))
                            target.sendMessage("§a" + player.getName() + " sent you a friend request. Open §f/friends §ato accept.");
                    }
                    openFriendsGui(player);
                }
                case "accept" -> acceptFriendRequest(player, targetId);
                case "remove" -> openFriendRemovalConfirm(player, targetId);
                default -> { }
            }
        } catch (IllegalArgumentException ignored) { player.sendMessage("§cThat friend entry is invalid."); }
    }

    private boolean messageCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length < 2) { player.sendMessage("Usage: /msg <player> <message>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || target.equals(player)) { player.sendMessage("That player is unavailable."); return true; }
        if (!social.getBoolean("settings." + target.getUniqueId() + ".pm-enabled", true)) {
            player.sendMessage("That player is not accepting private messages."); return true;
        }
        if (social.getStringList("ignored." + target.getUniqueId()).contains(player.getUniqueId().toString())
                || social.getStringList("ignored." + player.getUniqueId()).contains(target.getUniqueId().toString())) {
            player.sendMessage("A private message could not be delivered."); return true;
        }
        String message = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        player.sendMessage("§d[To " + target.getName() + "] §f" + message);
        target.sendMessage("§d[From " + player.getName() + "] §f" + message);
        lastMessaged.put(player.getUniqueId(), target.getUniqueId());
        lastMessaged.put(target.getUniqueId(), player.getUniqueId());
        return true;
    }

    private boolean replyCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        UUID targetId = lastMessaged.get(player.getUniqueId());
        Player target = targetId == null ? null : Bukkit.getPlayer(targetId);
        if (target == null) { player.sendMessage("No recent player to reply to."); return true; }
        String[] forwarded = new String[args.length + 1];
        forwarded[0] = target.getName();
        System.arraycopy(args, 0, forwarded, 1, args.length);
        return messageCommand(sender, forwarded);
    }

    private boolean ignoreCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length != 1) { player.sendMessage("Usage: /ignore <player>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (target.getUniqueId().equals(player.getUniqueId())) { player.sendMessage("You cannot ignore yourself."); return true; }
        List<String> ignored = stringList("ignored." + player.getUniqueId());
        if (ignored.remove(target.getUniqueId().toString())) player.sendMessage("You are no longer ignoring " + args[0] + ".");
        else { ignored.add(target.getUniqueId().toString()); player.sendMessage("You are now ignoring " + args[0] + "."); }
        social.set("ignored." + player.getUniqueId(), ignored);
        saveSocial();
        return true;
    }

    private boolean messageToggleCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        String path = "settings." + player.getUniqueId() + ".pm-enabled";
        boolean enabled = !social.getBoolean(path, true);
        social.set(path, enabled);
        saveSocial();
        player.sendMessage("Private messages are now " + (enabled ? "enabled." : "disabled."));
        return true;
    }



    private void queuePlayerDataSync() {
        String token = getConfig().getString("website.store-token", "").trim();
        String base = getConfig().getString("website.api-base-url", "https://breezy-smp.pages.dev").replaceAll("/+$", "");
        if (token.isBlank() || base.isBlank()) return;
        Map<UUID, String> names = new LinkedHashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) names.put(player.getUniqueId(), player.getName());
        Set<UUID> known = new HashSet<>(balances.keySet());
        known.addAll(mangcoins.keySet());
        for (UUID uuid : known) {
            if (names.containsKey(uuid)) continue;
            String name = Bukkit.getOfflinePlayer(uuid).getName();
            if (name != null && !name.isBlank()) names.put(uuid, name);
        }
        List<Map.Entry<UUID, String>> entries = new ArrayList<>(names.entrySet());
        for (int start = 0; start < entries.size(); start += 200) {
            JsonArray batch = new JsonArray();
            for (int i = start; i < Math.min(start + 200, entries.size()); i++) {
                Map.Entry<UUID, String> entry = entries.get(i);
                JsonObject record = new JsonObject();
                record.addProperty("uuid", entry.getKey().toString().replace("-", ""));
                record.addProperty("username", entry.getValue());
                record.addProperty("money", balances.getOrDefault(entry.getKey(), startingBalance).toPlainString());
                record.addProperty("mangcoins", mangcoins.getOrDefault(entry.getKey(), 0));
                batch.add(record);
            }
            JsonObject payload = new JsonObject();
            payload.add("players", batch);
            CompletableFuture.runAsync(() -> sendPlayerDataBatch(token, base, payload));
        }
    }

    private void sendPlayerDataBatch(String token, String base, JsonObject payload) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/server/player-data"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();
            HttpResponse<String> response = storeHttp.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) getLogger().warning("Website player-data sync returned HTTP " + response.statusCode() + ".");
        } catch (Exception exception) {
            getLogger().warning("Could not sync player balances to the website: " + exception.getClass().getSimpleName());
        }
    }

    private void pollStoreOrders() {
        String base = getConfig().getString("website.api-base-url", "https://breezy-smp.pages.dev").replaceAll("/+$", "");
        String token = getConfig().getString("website.store-token", "").trim();
        if (base.isBlank() || token.isBlank()) return;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/store/deliveries?limit=20"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> response = storeHttp.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                getLogger().warning("Store delivery queue returned HTTP " + response.statusCode() + ".");
                return;
            }
            JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
            JsonArray pending = root.has("deliveries") && root.get("deliveries").isJsonArray()
                    ? root.getAsJsonArray("deliveries") : new JsonArray();
            for (JsonElement element : pending) {
                if (!element.isJsonObject()) continue;
                JsonObject delivery = element.getAsJsonObject();
                CompletableFuture<String> processed = new CompletableFuture<>();
                Bukkit.getScheduler().runTask(this, () -> {
                    try { processed.complete(processStoreDelivery(delivery)); }
                    catch (Exception exception) { processed.complete("NEEDS_MANUAL_REVIEW"); }
                });
                String status;
                try { status = processed.get(20, TimeUnit.SECONDS); }
                catch (Exception exception) {
                    getLogger().warning("Timed out processing a store delivery.");
                    continue;
                }
                acknowledgeStoreDelivery(token, base, delivery, status);
            }
        } catch (Exception exception) {
            getLogger().warning("Could not poll the Breezy SMP store queue: " + exception.getClass().getSimpleName());
        }
    }

    private String processStoreDelivery(JsonObject delivery) {
        // Reject malformed queue entries before touching the ledger or balances.
        if (!delivery.has("delivery_id") || !delivery.has("minecraft_uuid")
                || !delivery.has("product_id") || !delivery.has("quantity")
                || !delivery.get("delivery_id").isJsonPrimitive()
                || !delivery.get("minecraft_uuid").isJsonPrimitive()
                || !delivery.get("product_id").isJsonPrimitive()
                || !delivery.get("quantity").isJsonPrimitive()) {
            return "NEEDS_MANUAL_REVIEW";
        }

        String deliveryId = delivery.get("delivery_id").getAsString();
        // Bukkit YAML uses dots as path separators. Keep IDs in a single ledger key.
        if (!deliveryId.matches("[A-Za-z0-9_-]{1,128}")) return "NEEDS_MANUAL_REVIEW";
        String deliveredPath = "store-delivered." + deliveryId;
        // Legacy ledger entries are booleans; new entries bind the ID to its payload.
        // Check the payload before acknowledging a repeated delivery.
        String fingerprint = delivery.get("minecraft_uuid").getAsString().replace("-", "").toLowerCase(Locale.ROOT)
                + "|" + delivery.get("product_id").getAsString() + "|" + delivery.get("quantity").getAsString();
        Object recorded = mangcoinsConfig.get(deliveredPath);
        if (Boolean.TRUE.equals(recorded)) return "DELIVERED";
        if (recorded != null) return fingerprint.equals(recorded) ? "DELIVERED" : "NEEDS_MANUAL_REVIEW";

        UUID uuid;
        try {
            String rawUuid = delivery.get("minecraft_uuid").getAsString().replace("-", "").toLowerCase(Locale.ROOT);
            if (!rawUuid.matches("[0-9a-f]{32}")) return "NEEDS_MANUAL_REVIEW";
            String canonicalUuid = rawUuid.substring(0, 8) + "-"
                    + rawUuid.substring(8, 12) + "-"
                    + rawUuid.substring(12, 16) + "-"
                    + rawUuid.substring(16, 20) + "-"
                    + rawUuid.substring(20, 32);
            uuid = UUID.fromString(canonicalUuid);
        } catch (IllegalArgumentException exception) {
            return "NEEDS_MANUAL_REVIEW";
        }

        String productId = delivery.get("product_id").getAsString();
        // Do not silently truncate fractional quantities or accept oversized values.
        String quantityText = delivery.get("quantity").getAsString();
        if (!quantityText.matches("[1-9]|10")) return "NEEDS_MANUAL_REVIEW";
        int quantity = Integer.parseInt(quantityText);

        // Explicit catalog mapping; unknown products stay in manual review.
        // Store catalog IDs map to virtual keys; bundles grant all keys in one save.
        List<String> keyGrants = getConfig().getStringList("crates.store-products." + productId);
        if (!keyGrants.isEmpty()) {
            Map<String, Integer> previousKeys = new HashMap<>();
            Map<String, Integer> newKeys = new HashMap<>();
            try {
                for (String grant : keyGrants) {
                    String[] parts = grant.split(":");
                    if (parts.length != 2 || !crateId(parts[0])) return "NEEDS_MANUAL_REVIEW";
                    int count = Integer.parseInt(parts[1]);
                    if (count < 1 || count > 1000) return "NEEDS_MANUAL_REVIEW";
                    int old = crateKeys(uuid, parts[0]);
                    previousKeys.putIfAbsent(parts[0], old);
                    int current = newKeys.getOrDefault(parts[0], old);
                    newKeys.put(parts[0], Math.addExact(current, Math.multiplyExact(count, quantity)));
                }
            } catch (NumberFormatException | ArithmeticException ex) { return "NEEDS_MANUAL_REVIEW"; }
            for (Map.Entry<String, Integer> entry : newKeys.entrySet())
                mangcoinsConfig.set("crate-keys." + uuid + "." + entry.getKey(), entry.getValue());
            mangcoinsConfig.set(deliveredPath, fingerprint);
            if (!saveMangcoins()) {
                for (Map.Entry<String, Integer> entry : previousKeys.entrySet())
                    mangcoinsConfig.set("crate-keys." + uuid + "." + entry.getKey(), entry.getValue());
                mangcoinsConfig.set(deliveredPath, null);
                return "NEEDS_MANUAL_REVIEW";
            }
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) online.sendMessage("§6Store keys delivered! Use /crate to view your keys.");
            getLogger().info("Delivered store keys " + deliveryId + " to " + uuid);
            return "DELIVERED";
        }

        // Paid rank entitlements are independent of staff permissions.
        if (productId.startsWith("rank-")) {
            String[] parts = productId.split("-");
            if (parts.length != 3 || !List.of("breeze", "gust", "storm").contains(parts[1])
                    || !List.of("month", "perm").contains(parts[2])) return "NEEDS_MANUAL_REVIEW";
            String rankPath = "store-ranks." + uuid + "." + parts[1];
            Object previous = mangcoinsConfig.get(rankPath);
            long oldExpiry = mangcoinsConfig.getLong(rankPath, 0L);
            long expiry = oldExpiry;
            if (oldExpiry != -1L) {
                if (parts[2].equals("perm")) expiry = -1L;
                else {
                    try {
                        long duration = Math.multiplyExact(30L * 24 * 60 * 60 * 1000, quantity);
                        expiry = Math.addExact(Math.max(System.currentTimeMillis(), oldExpiry), duration);
                    } catch (ArithmeticException ex) { return "NEEDS_MANUAL_REVIEW"; }
                }
            }
            mangcoinsConfig.set(rankPath, expiry);
            mangcoinsConfig.set(deliveredPath, fingerprint);
            if (!saveMangcoins()) {
                mangcoinsConfig.set(rankPath, previous);
                mangcoinsConfig.set(deliveredPath, null);
                return "NEEDS_MANUAL_REVIEW";
            }
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) {
                refreshStoreRank(online);
                online.sendMessage("§6Store rank delivered: " + parts[1] + ". Use /rank to view.");
            }
            getLogger().info("Delivered rank " + productId + " for " + uuid);
            return "DELIVERED";
        }

        // Only Mangcoin products are mapped to automatic grants at this stage.
        // Unrecognized products stay queued for manual review. Rank perks are
        // configured separately; paid ranks never grant staff permissions.
        int perPack = switch (productId) {
            case "mc-starter" -> 500;
            case "mc-silver" -> 1200;
            case "mc-gold" -> 2800;
            case "mc-diamond" -> 6000;
            case "mc-mega" -> 13000;
            default -> 0;
        };
        if (perPack == 0) return "NEEDS_MANUAL_REVIEW";

        int totalCoins;
        try {
            totalCoins = Math.multiplyExact(perPack, quantity);
        } catch (ArithmeticException exception) {
            return "NEEDS_MANUAL_REVIEW";
        }
        if (totalCoins <= 0) return "NEEDS_MANUAL_REVIEW";

        int previous = mangcoins.getOrDefault(uuid, 0);
        int updated;
        try {
            updated = Math.addExact(previous, totalCoins);
        } catch (ArithmeticException exception) {
            return "NEEDS_MANUAL_REVIEW";
        }

        mangcoins.put(uuid, updated);
        mangcoinsConfig.set("balances." + uuid, updated);
        mangcoinsConfig.set(deliveredPath, fingerprint);
        if (!saveMangcoins()) {
            mangcoins.put(uuid, previous);
            mangcoinsConfig.set("balances." + uuid, previous);
            mangcoinsConfig.set(deliveredPath, null);
            return "NEEDS_MANUAL_REVIEW";
        }

        Player online = Bukkit.getPlayer(uuid);
        if (online != null) online.sendMessage("§6Store purchase delivered: +" + totalCoins + " Mangcoins.");
        getLogger().info("Delivered store delivery " + deliveryId + " to linked player " + uuid + ".");
        return "DELIVERED";
    }

    private void acknowledgeStoreDelivery(String token, String base, JsonObject delivery, String status) {
        try {
            JsonObject payload = new JsonObject();
            payload.addProperty("deliveryId", delivery.get("delivery_id").getAsString());
            payload.addProperty("status", status);
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/store/deliveries/ack"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build();
            HttpResponse<String> response = storeHttp.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                getLogger().warning("Store delivery acknowledgement returned HTTP " + response.statusCode() + ".");
            }
        } catch (Exception exception) {
            getLogger().warning("Could not acknowledge a store delivery; the local Mangcoin ledger prevents duplicate grants.");
        }
    }

    // Only explicitly configured permissions are granted. Never grant staff or wildcard permissions.
    private void refreshStoreRank(Player player) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        StringBuilder active = new StringBuilder();
        for (String tier : List.of("breeze", "gust", "storm")) {
            long expiry = mangcoinsConfig.getLong("store-ranks." + uuid + "." + tier, 0L);
            if (expiry == -1L || expiry > now) active.append(tier).append(",");
        }
        String signature = active.toString();
        if (signature.equals(appliedRankTiers.get(uuid))) return;
        org.bukkit.permissions.PermissionAttachment old = rankAttachments.remove(uuid);
        if (old != null) player.removeAttachment(old);
        appliedRankTiers.put(uuid, signature);
        if (signature.isEmpty()) return;
        org.bukkit.permissions.PermissionAttachment attachment = player.addAttachment(this);
        for (String tier : List.of("breeze", "gust", "storm")) {
            if (!signature.contains(tier + ",")) continue;
            for (String permission : getConfig().getStringList("rank-permissions." + tier)) {
                String node = permission.trim().toLowerCase(Locale.ROOT);
                if (node.startsWith("breezy.rankperk.") && !node.contains("*"))
                    attachment.setPermission(node, true);
            }
        }
        rankAttachments.put(uuid, attachment);
    }

    private boolean rankCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        long now = System.currentTimeMillis();
        boolean hasRank = false;
        sender.sendMessage("§6§lStore ranks");
        for (String tier : List.of("storm", "gust", "breeze")) {
            long expiry = mangcoinsConfig.getLong("store-ranks." + player.getUniqueId() + "." + tier, 0L);
            if (expiry != -1L && expiry <= now) continue;
            hasRank = true;
            String name = tier.substring(0, 1).toUpperCase(Locale.ROOT) + tier.substring(1);
            String duration = expiry == -1L ? "Permanent" : "Expires " + Instant.ofEpochMilli(expiry) + " (UTC)";
            sender.sendMessage("§e" + name + " §7- " + duration);
        }
        if (!hasRank) sender.sendMessage("§7Member (no active store rank)");
        sender.sendMessage("§7Home limit: §f" + storeHomeLimit(player.getUniqueId()));
        return true;
    }

    private static final List<String> MANGSHOP_TOOLS = List.of(
            "mangohoe", "mangoshovel", "mangoaxe", "mangopickaxe", "breezetotem", "breezesword", "breezespear");

    private boolean mangshopCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        openMangshop(player);
        return true;
    }

    private void openMangshop(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, "§8Mangshop");
        for (int i = 0; i < MANGSHOP_TOOLS.size(); i++) {
            String id = MANGSHOP_TOOLS.get(i);
            ItemStack item = createBreezyTool(id);
            if (item == null) continue;
            ItemMeta meta = item.getItemMeta();
            List<String> lore = new ArrayList<>(meta.getLore() == null ? List.of() : meta.getLore());
            int price = getConfig().getInt("mangshop.prices." + id, 0);
            lore.add(price > 0 ? "§6Price: " + price + " Mangcoins" : "§cNot for sale yet");
            meta.setLore(lore);
            item.setItemMeta(meta);
            inv.setItem(10 + i, item);
        }
        player.openInventory(inv);
    }

    @EventHandler
    public void onMangshopClick(InventoryClickEvent event) {
        if (!"§8Mangshop".equals(event.getView().getTitle())) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) ||
                event.getClickedInventory() != event.getView().getTopInventory() ||
                !event.isLeftClick()) return;
        int index = event.getRawSlot() - 10;
        if (index < 0 || index >= MANGSHOP_TOOLS.size()) return;
        String id = MANGSHOP_TOOLS.get(index);
        Inventory original = event.getView().getTopInventory();
        Bukkit.getScheduler().runTask(this, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory() != original) return;
            int price = getConfig().getInt("mangshop.prices." + id, 0);
            if (price <= 0) { player.sendMessage("§cThis item is not for sale yet."); return; }
            UUID uuid = player.getUniqueId();
            int balance = mangcoins.getOrDefault(uuid, 0);
            if (balance < price) { player.sendMessage("§cNot enough Mangcoins."); return; }
            if (player.getInventory().firstEmpty() < 0) { player.sendMessage("§cFree an inventory slot first."); return; }
            ItemStack item = createBreezyTool(id);
            if (item == null) return;
            mangcoins.put(uuid, balance - price);
            if (!saveMangcoins()) {
                mangcoins.put(uuid, balance);
                player.sendMessage("§cPurchase failed. Try again later.");
                return;
            }
            player.getInventory().addItem(item);
            player.sendMessage("§aPurchased for " + price + " Mangcoins.");
        });
    }

    @EventHandler
    public void onMangshopDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if ("§8Mangshop".equals(event.getView().getTitle())) event.setCancelled(true);
    }

    private boolean mangcoinsCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        int balance = mangcoins.getOrDefault(player.getUniqueId(), 0);
        sender.sendMessage("§6Your Mangcoins: §e" + balance);
        return true;
    }

    private boolean moneyCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        sender.sendMessage("Your balance: " + format(balance(player.getUniqueId())));
        return true;
    }

    private boolean payCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player payer)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /pay <player> <amount>");
            return true;
        }
        Player recipient = Bukkit.getPlayerExact(args[0]);
        if (recipient == null) {
            sender.sendMessage("That player must be online to receive payment right now.");
            return true;
        }
        if (recipient.getUniqueId().equals(payer.getUniqueId())) {
            sender.sendMessage("You cannot pay yourself.");
            return true;
        }
        if (!social.getBoolean("settings." + recipient.getUniqueId() + ".allow-pay", true)) {
            sender.sendMessage("That player is not accepting payments right now.");
            return true;
        }
        if (!earnedMoney.contains(payer.getUniqueId())) {
            sender.sendMessage("You must earn Money before you can pay players.");
            return true;
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(args[1]).setScale(2, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException exception) {
            sender.sendMessage("Enter a valid amount with up to two decimal places.");
            return true;
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            sender.sendMessage("The amount must be greater than zero.");
            return true;
        }
        BigDecimal maximum = money(getConfig().getString("economy.max-pay-amount", "0"));
        if (maximum.signum() > 0 && amount.compareTo(maximum) > 0) {
            sender.sendMessage("That payment exceeds the configured limit.");
            return true;
        }

        BigDecimal payerBalance = balance(payer.getUniqueId());
        if (payerBalance.compareTo(amount) < 0) {
            sender.sendMessage("You do not have enough Money.");
            return true;
        }

        balances.put(payer.getUniqueId(), payerBalance.subtract(amount));
        balances.put(recipient.getUniqueId(), balance(recipient.getUniqueId()).add(amount));
        saveBalances();
        recordTransaction("PAY", payer.getUniqueId(), recipient.getUniqueId(), amount, "Player payment");
        payer.sendMessage("You paid " + recipient.getName() + " " + format(amount) + ".");
        if (social.getBoolean("settings." + recipient.getUniqueId() + ".payment-alerts", true))
            recipient.sendMessage("You received " + format(amount) + " from " + payer.getName() + ".");
        return true;
    }


    private void recordTransaction(String type, UUID from, UUID to, BigDecimal amount, String details) {
        if (transactions == null) return;
        ConfigurationSection existing = transactions.getConfigurationSection("entries");
        int index = existing == null ? 0 : existing.getKeys(false).size();
        String root = "entries." + index;
        transactions.set(root + ".time", Instant.now().toString());
        transactions.set(root + ".type", type);
        transactions.set(root + ".from", from.toString());
        transactions.set(root + ".to", to == null ? null : to.toString());
        transactions.set(root + ".amount", amount.toPlainString());
        transactions.set(root + ".details", details);
        saveTransactions();
    }

    private void saveTransactions() {
        if (transactions == null || transactionsFile == null) return;
        try {
            transactions.save(transactionsFile);
        } catch (IOException exception) {
            getLogger().severe("Could not save transaction history: " + exception.getMessage());
        }
    }

    // Virtual crate keys are stored with the delivery ledger, not as tradable items.
    private final String[] crateIds = {"combat", "elite", "breeze"};

    private boolean crateId(String id) {
        return java.util.Arrays.asList(crateIds).contains(id);
    }

    private int crateKeys(UUID id, String type) {
        return Math.max(0, mangcoinsConfig.getInt("crate-keys." + id + "." + type, 0));
    }

    private boolean grantCrateKeys(UUID id, String type, int amount) {
        if (!crateId(type) || amount < 1 || amount > 1000) return false;
        String path = "crate-keys." + id + "." + type;
        int old = crateKeys(id, type);
        int updated;
        try { updated = Math.addExact(old, amount); } catch (ArithmeticException ex) { return false; }
        mangcoinsConfig.set(path, updated);
        if (!saveMangcoins()) { mangcoinsConfig.set(path, old); return false; }
        return true;
    }

    private NamespacedKey crateBlockKey() { return new NamespacedKey(this, "crate_type"); }

    private ItemStack crateBlockItem(String type) {
        ItemStack item = new ItemStack(Material.ENDER_CHEST);
        ItemMeta meta = item.getItemMeta();
        String name = type.substring(0, 1).toUpperCase(Locale.ROOT) + type.substring(1);
        meta.setDisplayName("§6§l" + name + " Crate");
        meta.setLore(List.of("§7Place to create a " + name + " Crate.", "§eRight-click to view rewards."));
        meta.getPersistentDataContainer().set(crateBlockKey(), PersistentDataType.STRING, type);
        item.setItemMeta(meta);
        return item;
    }

    // Crates use vanilla ender chests. Remove only our old tagged display entities.
    private void removeLegacyCrateVisual(org.bukkit.entity.Entity entity) {
        if (entity instanceof org.bukkit.entity.ItemDisplay
                && entity.getScoreboardTags().contains("breezy_crate_visual")) entity.remove();
    }

    @EventHandler
    public void onLegacyCrateEntitiesLoad(org.bukkit.event.world.EntitiesLoadEvent event) {
        for (org.bukkit.entity.Entity entity : event.getEntities()) removeLegacyCrateVisual(entity);
    }

    private void removeLoadedLegacyCrateVisuals() {
        for (org.bukkit.World world : Bukkit.getWorlds()) {
            for (org.bukkit.entity.ItemDisplay display : world.getEntitiesByClass(org.bukkit.entity.ItemDisplay.class))
                removeLegacyCrateVisual(display);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCratePlace(BlockPlaceEvent event) {
        ItemStack item = event.getItemInHand();
        if (item.getType() != Material.ENDER_CHEST || !item.hasItemMeta()) return;
        String type = item.getItemMeta().getPersistentDataContainer().get(crateBlockKey(), PersistentDataType.STRING);
        if (type == null || !crateId(type)) return;
        if (event.getBlockPlaced().getState() instanceof TileState state) {
            state.getPersistentDataContainer().set(crateBlockKey(), PersistentDataType.STRING, type);
            state.update(true, false);
            event.getPlayer().sendMessage("§aPlaced " + type + " crate.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCrateInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.ENDER_CHEST) return;
        if (!(event.getClickedBlock().getState() instanceof TileState state)) return;
        String type = state.getPersistentDataContainer().get(crateBlockKey(), PersistentDataType.STRING);
        if (type == null || !crateId(type)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> openCratePreview(player, type));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCrateBreak(BlockBreakEvent event) {
        if (event.getBlock().getType() != Material.ENDER_CHEST
                || !(event.getBlock().getState() instanceof TileState state)) return;
        String type = state.getPersistentDataContainer().get(crateBlockKey(), PersistentDataType.STRING);
        if (type == null || !crateId(type)) return;
        if (!event.getPlayer().isOp()) {
            event.setCancelled(true);
            return;
        }
        event.setDropItems(false);
        event.setExpToDrop(0);
        event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation(), crateBlockItem(type));
    }

    private boolean crateCommand(CommandSender sender, String[] args) {
        if (args.length == 2 && args[0].equalsIgnoreCase("item")) {
            if (!(sender instanceof Player op) || !op.isOp()) { sender.sendMessage("§cOnly OPs can create crate blocks."); return true; }
            if (!(sender instanceof Player player)) { sender.sendMessage("Players only."); return true; }
            String type = args[1].toLowerCase(Locale.ROOT);
            if (!crateId(type)) { player.sendMessage("§cUse combat, elite or breeze."); return true; }
            Map<Integer, ItemStack> left = player.getInventory().addItem(crateBlockItem(type));
            for (ItemStack item : left.values()) player.getWorld().dropItemNaturally(player.getLocation(), item);
            player.sendMessage("§aReceived " + type + " crate block.");
            return true;
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            if (!sender.hasPermission("breezycore.admin")) return true;
            Player target = Bukkit.getPlayerExact(args[1]);
            String type = args[2].toLowerCase(Locale.ROOT);
            int amount;
            try { amount = Integer.parseInt(args[3]); } catch (NumberFormatException ex) { sender.sendMessage("Invalid amount."); return true; }
            if (target == null || !grantCrateKeys(target.getUniqueId(), type, amount)) {
                sender.sendMessage("Could not grant keys. Use an online player, valid crate and amount 1-1000."); return true;
            }
            sender.sendMessage("Granted " + amount + " " + type + " keys to " + target.getName());
            return true;
        }
        if (!(sender instanceof Player player)) return true;
        if (args.length != 0) { player.sendMessage("Use /crate"); return true; }
        Inventory inv = Bukkit.createInventory(null, 27, "§8Breezy Crates");
        for (int i = 0; i < crateIds.length; i++) {
            String type = crateIds[i];
            inv.setItem(11 + i * 2, marketButton(Material.TRIPWIRE_HOOK, "§e" + type + " crate",
                "§7Keys: §f" + crateKeys(player.getUniqueId(), type), "§eClick to view rewards"));
        }
        player.openInventory(inv);
        return true;
    }

    private void openCratePreview(Player player, String type) {
        Inventory inv = Bukkit.createInventory(null, 54, "§8Crate: " + type);
        List<String> rewards = getConfig().getStringList("crates." + type + ".rewards");
        int totalWeight = 0;
        for (String reward : rewards) {
            String[] parts = reward.split(":");
            if (parts.length != 3) continue;
            try {
                Material material = Material.matchMaterial(parts[0]);
                int amount = Integer.parseInt(parts[1]), weight = Integer.parseInt(parts[2]);
                if (material != null && material.isItem() && !material.isAir() && amount > 0
                    && amount <= material.getMaxStackSize() && weight > 0 && weight <= 10000) totalWeight += weight;
            } catch (NumberFormatException ignored) {}
        }
        int slot = 0;
        for (String reward : rewards) {
            if (slot >= 45) break;
            String[] parts = reward.split(":");
            if (parts.length != 3) continue;
            try {
                Material material = Material.matchMaterial(parts[0]);
                int weight = Integer.parseInt(parts[2]);
                int amount = Integer.parseInt(parts[1]);
                if (material == null || !material.isItem() || material.isAir() || amount < 1
                    || amount > material.getMaxStackSize() || weight < 1 || weight > 10000 || totalWeight <= 0) continue;
                inv.setItem(slot++, marketButton(material, "§f" + parts[0] + " x" + parts[1],
                    "§7Chance: §f" + String.format(Locale.ROOT, "%.2f%%", 100.0 * weight / totalWeight)));
            } catch (NumberFormatException ignored) {}
        }
        inv.setItem(49, marketButton(Material.TRIPWIRE_HOOK, "§aOpen crate",
            "§7Keys: §f" + crateKeys(player.getUniqueId(), type), "§7Click to use one key"));
        inv.setItem(45, marketButton(Material.ARROW, "§eBack"));
        player.openInventory(inv);
    }

    @EventHandler
    public void onCrateClick(InventoryClickEvent event) {
        String title = event.getView().getTitle();
        if (!title.equals("§8Breezy Crates") && !title.startsWith("§8Crate: ")) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        if (title.equals("§8Breezy Crates")) {
            if (slot == 11 || slot == 13 || slot == 15) {
                String type = crateIds[(slot - 11) / 2];
                Bukkit.getScheduler().runTask(this, () -> openCratePreview(player, type));
            }
            return;
        }
        String type = title.substring("§8Crate: ".length());
        if (!crateId(type)) return;
        if (slot == 45) { Bukkit.getScheduler().runTask(this, () -> crateCommand(player, new String[0])); return; }
        if (slot != 49) return;
        UUID id = player.getUniqueId();
        int keys = crateKeys(id, type);
        if (keys < 1) { player.sendMessage("§cYou have no keys for this crate."); return; }
        List<String> rewards = getConfig().getStringList("crates." + type + ".rewards");
        List<ItemStack> items = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        int total = 0;
        for (String reward : rewards) {
            String[] parts = reward.split(":");
            if (parts.length != 3) continue;
            try {
                Material material = Material.matchMaterial(parts[0]);
                int amount = Integer.parseInt(parts[1]), weight = Integer.parseInt(parts[2]);
                if (material == null || material.isAir() || !material.isItem() || amount < 1
                    || amount > material.getMaxStackSize() || weight < 1 || weight > 10000) continue;
                items.add(new ItemStack(material, amount)); weights.add(weight); total += weight;
            } catch (NumberFormatException ignored) {}
        }
        if (total <= 0) { player.sendMessage("§cThis crate has no valid rewards configured."); return; }
        int roll = ThreadLocalRandom.current().nextInt(total);
        ItemStack reward = null;
        for (int i = 0; i < items.size(); i++) {
            roll -= weights.get(i);
            if (roll < 0) { reward = items.get(i); break; }
        }
        if (reward == null) return;
        String path = "crate-keys." + id + "." + type;
        mangcoinsConfig.set(path, keys - 1);
        if (!saveMangcoins()) { mangcoinsConfig.set(path, keys); player.sendMessage("§cCould not save your key. Try again later."); return; }
        if (!giveItemSafely(player, reward)) {
            List<ItemStack> pending = new ArrayList<>(orders.getList("pending-items." + id, List.of()).stream()
                    .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
            pending.add(reward.clone());
            orders.set("pending-items." + id, pending);
            saveOrders();
            player.sendMessage("§eInventory full. Open /orders and click the deliveries icon to claim your crate reward.");
        }
        player.sendMessage("§aCrate reward: " + reward.getAmount() + "x " + reward.getType().name());
        Bukkit.getScheduler().runTask(this, () -> openCratePreview(player, type));
    }

    @EventHandler
    public void onCrateDrag(InventoryDragEvent event) {
        String title = event.getView().getTitle();
        if (title.equals("§8Breezy Crates") || title.startsWith("§8Crate: ")) event.setCancelled(true);
    }

    private static final String SELL_TITLE = "§8Breezy Sell";

    private BigDecimal sellValue(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.getType() == Material.SPAWNER || stack.hasItemMeta())
            return BigDecimal.ZERO;
        ConfigurationSection prices = getConfig().getConfigurationSection("sell-prices");
        if (prices == null || !prices.contains(stack.getType().name())) return BigDecimal.ZERO;
        BigDecimal unit = money(String.valueOf(prices.get(stack.getType().name())));
        return unit.signum() > 0 ? unit.multiply(BigDecimal.valueOf(stack.getAmount())) : BigDecimal.ZERO;
    }

    private void refreshSell(org.bukkit.inventory.Inventory inv) {
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < 45; i++) total = total.add(sellValue(inv.getItem(i)));
        for (int i = 45; i < 54; i++) inv.setItem(i, marketButton(Material.GRAY_STAINED_GLASS_PANE, " "));
        inv.setItem(49, marketButton(Material.EMERALD, "§a§lSell items", "§7Total: §a" + format(total), "§7Click to confirm sale"));
    }

    private boolean sellCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        if (args.length != 0) {
            player.sendMessage("Use /sell to open the sell menu.");
            return true;
        }
        org.bukkit.inventory.Inventory inv = Bukkit.createInventory(null, 54, SELL_TITLE);
        refreshSell(inv);
        player.openInventory(inv);
        return true;
    }

    @EventHandler
    public void onSellClick(InventoryClickEvent event) {
        if (!SELL_TITLE.equals(event.getView().getTitle()) || !(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        // Block shift-click, hotbar swaps, double-click collection and outside clicks.
        if (event.isShiftClick() || event.getClick() == org.bukkit.event.inventory.ClickType.NUMBER_KEY
                || event.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
                || event.getClick() == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK || slot < 0) {
            event.setCancelled(true);
            return;
        }
        if (slot >= 45 && slot < 54) {
            event.setCancelled(true);
            if (slot != 49) return;
            org.bukkit.inventory.Inventory inv = event.getView().getTopInventory();
            BigDecimal total = BigDecimal.ZERO;
            for (int i = 0; i < 45; i++) total = total.add(sellValue(inv.getItem(i)));
            if (total.signum() <= 0) {
                player.sendMessage("§cNo eligible items to sell.");
                return;
            }
            for (int i = 0; i < 45; i++) if (sellValue(inv.getItem(i)).signum() > 0) inv.setItem(i, null);
            balances.put(player.getUniqueId(), balance(player.getUniqueId()).add(total));
            earnedMoney.add(player.getUniqueId());
            saveBalances();
            recordTransaction("SELL", player.getUniqueId(), null, total, "Sell GUI");
            player.sendMessage("§aSold items for " + format(total) + ".");
            refreshSell(inv);
            return;
        }
        org.bukkit.inventory.Inventory inv = event.getView().getTopInventory();
        Bukkit.getScheduler().runTask(this, () -> {
            if (SELL_TITLE.equals(player.getOpenInventory().getTitle())) refreshSell(inv);
        });
    }

    @EventHandler
    public void onSellDrag(InventoryDragEvent event) {
        if (!SELL_TITLE.equals(event.getView().getTitle())) return;
        if (event.getRawSlots().stream().anyMatch(slot -> slot >= 45 && slot < 54)) {
            event.setCancelled(true);
            return;
        }
        org.bukkit.inventory.Inventory inv = event.getView().getTopInventory();
        Bukkit.getScheduler().runTask(this, () -> refreshSell(inv));
    }

    @EventHandler
    public void onSellClose(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if (!SELL_TITLE.equals(event.getView().getTitle()) || !(event.getPlayer() instanceof Player player)) return;
        org.bukkit.inventory.Inventory inv = event.getView().getTopInventory();
        for (int i = 0; i < 45; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || stack.getType().isAir()) continue;
            inv.setItem(i, null);
            for (ItemStack leftover : player.getInventory().addItem(stack).values())
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }

    private boolean transactionsCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        ConfigurationSection entries = transactions == null ? null : transactions.getConfigurationSection("entries");
        sender.sendMessage("§6§lYour recent transactions");
        int shown = 0;
        if (entries != null) {
            List<String> keys = new ArrayList<>(entries.getKeys(false));
            keys.sort((left, right) -> Integer.compare(Integer.parseInt(right), Integer.parseInt(left)));
            for (String key : keys) {
                if (shown >= 10) break;
                String root = "entries." + key;
                String from = transactions.getString(root + ".from", "");
                String to = transactions.getString(root + ".to", "");
                if (!player.getUniqueId().toString().equals(from) && !player.getUniqueId().toString().equals(to)) continue;
                sender.sendMessage("§7" + transactions.getString(root + ".type", "UNKNOWN") + " §f" + format(money(transactions.getString(root + ".amount", "0"))) + " §8(" + transactions.getString(root + ".time", "unknown") + ")");
                shown++;
            }
        }
        if (shown == 0) sender.sendMessage("§7No transactions recorded yet.");
        return true;
    }


    private void saveAuctions() {
        if (auctions == null || auctionFile == null) return;
        try {
            auctions.save(auctionFile);
        } catch (IOException exception) {
            getLogger().severe("Could not save auction listings: " + exception.getMessage());
        }
    }

    private ConfigurationSection auctionListings() {
        ConfigurationSection section = auctions.getConfigurationSection("listings");
        if (section == null) section = auctions.createSection("listings");
        return section;
    }

    private ItemStack marketButton(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(List.of(lore));
            item.setItemMeta(meta);
        }
        return item;
    }

    private void openAuctionGui(Player player, int page, String filter) {
        expireAuctions();
        Inventory gui = Bukkit.createInventory(null, 54, "§8Breezy Auction House");
        Map<Integer, String> slots = new HashMap<>();
        ConfigurationSection listings = auctionListings();
        List<String> ids = new ArrayList<>(listings.getKeys(false));
        ids.removeIf(id -> {
            ItemStack item = auctions.getItemStack("listings." + id + ".item");
            return item == null || item.getType() == Material.SPAWNER || (!filter.isBlank() && !item.getType().name().toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)));
        });
        ids.sort((a, b) -> Long.compare(auctions.getLong("listings." + b + ".created"), auctions.getLong("listings." + a + ".created")));
        int maxPage = Math.max(0, (ids.size() - 1) / 45);
        page = Math.max(0, Math.min(page, maxPage));
        auctionGuiPages.put(player.getUniqueId(), page);
        auctionGuiFilters.put(player.getUniqueId(), filter);
        int start = page * 45;
        for (int i = start; i < Math.min(start + 45, ids.size()); i++) {
            String id = ids.get(i), root = "listings." + id;
            ItemStack display = auctions.getItemStack(root + ".item").clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add("§7Price: §a" + format(money(auctions.getString(root + ".price", "0"))));
                lore.add("§7Seller: §f" + auctions.getString(root + ".seller-name", "Unknown"));
                lore.add("§7Expires in: §f" + Math.max(0, (auctions.getLong(root + ".expires") - System.currentTimeMillis()) / 3600000L) + "h");
                lore.add("§eClick to view purchase options");
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
            int slot = i - start;
            gui.setItem(slot, display);
            slots.put(slot, id);
        }
        gui.setItem(45, marketButton(Material.ARROW, "§ePrevious page"));
        gui.setItem(48, marketButton(Material.CLOCK, "§bRefresh"));
        gui.setItem(49, marketButton(Material.COMPASS, "§eSearch auctions", "§7Use /ah search <item>", "§7Filter: " + (filter.isBlank() ? "None" : filter)));
        gui.setItem(50, marketButton(Material.BARRIER, "§cClear search"));
        gui.setItem(52, marketButton(Material.PAPER, "§fPage " + (page + 1) + "/" + (maxPage + 1), "§7" + ids.size() + " active listings"));
        gui.setItem(53, marketButton(Material.ARROW, "§eNext page"));
        if (ids.isEmpty()) gui.setItem(22, marketButton(Material.GRAY_STAINED_GLASS_PANE, "§7No listings found"));
        auctionGuiEntries.put(player.getUniqueId(), slots);
        player.openInventory(gui);
    }

    private void openOrdersGui(Player player, int page, String filter) {
        expireOrders();
        Inventory gui = Bukkit.createInventory(null, 54, "§8Breezy Buy Orders");
        Map<Integer, String> slots = new HashMap<>();
        ConfigurationSection entries = orders.getConfigurationSection("entries");
        List<String> ids = entries == null ? new ArrayList<>() : new ArrayList<>(entries.getKeys(false));
        ids.removeIf(id -> "SPAWNER".equalsIgnoreCase(orders.getString("entries." + id + ".material", ""))
                || (!filter.isBlank() && !orders.getString("entries." + id + ".material", "").toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT))));
        ids.sort((a, b) -> Long.compare(orders.getLong("entries." + b + ".created"), orders.getLong("entries." + a + ".created")));
        int maxPage = Math.max(0, (ids.size() - 1) / 45);
        page = Math.max(0, Math.min(page, maxPage));
        ordersGuiPages.put(player.getUniqueId(), page);
        ordersGuiFilters.put(player.getUniqueId(), filter);
        int start = page * 45;
        for (int i = start; i < Math.min(start + 45, ids.size()); i++) {
            String id = ids.get(i), root = "entries." + id;
            Material material = Material.matchMaterial(orders.getString(root + ".material", ""));
            if (material == null || !material.isItem()) continue;
            ItemStack display = new ItemStack(material, Math.min(64, Math.max(1, orders.getInt(root + ".amount", 1))));
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                meta.setDisplayName("§e" + orders.getString(root + ".material", "Item").replace('_', ' '));
                meta.setLore(List.of("§7Requested: §f" + orders.getInt(root + ".amount") + "x",
                        "§7Total payment: §a" + format(money(orders.getString(root + ".price", "0"))),
                        "§7Buyer: §f" + orders.getString(root + ".buyer-name", "Unknown"),
                        "§7Expires in: §f" + Math.max(0, (orders.getLong(root + ".expires") - System.currentTimeMillis()) / 3600000L) + "h",
                        "§eClick to view fulfillment options"));
                display.setItemMeta(meta);
            }
            int slot = i - start;
            gui.setItem(slot, display);
            slots.put(slot, id);
        }
        gui.setItem(46, marketButton(Material.WRITABLE_BOOK, "§aCreate order", "§7Choose an item to request."));
        gui.setItem(47, marketButton(Material.CHEST, "§eMy orders", "§7View and cancel your orders."));
        gui.setItem(51, marketButton(Material.HOPPER, "§aClaim deliveries", "§7Collect fulfilled orders."));
        gui.setItem(45, marketButton(Material.ARROW, "§ePrevious page"));
        gui.setItem(48, marketButton(Material.CLOCK, "§bRefresh"));
        gui.setItem(49, marketButton(Material.COMPASS, "§eFilter by item", "§7Click to choose an item."));
        gui.setItem(50, marketButton(Material.BARRIER, "§cClear search"));
        gui.setItem(52, marketButton(Material.PAPER, "§fPage " + (page + 1) + "/" + (maxPage + 1), "§7" + ids.size() + " open orders"));
        gui.setItem(53, marketButton(Material.ARROW, "§eNext page"));
        if (ids.isEmpty()) gui.setItem(22, marketButton(Material.GRAY_STAINED_GLASS_PANE, "§7No orders found"));
        ordersGuiEntries.put(player.getUniqueId(), slots);
        player.openInventory(gui);
    }

    @EventHandler
    public void onCustomMenuDrag(InventoryDragEvent event) {
        String title = event.getView().getTitle();
        if ("§8Breezy Auction House".equals(title)
                || "§8Breezy Buy Orders".equals(title)
                || "§8Confirm Auction Purchase".equals(title)
                || "§8Confirm Order Fulfillment".equals(title)
                || title.equals("§8Configure Order")
                || title.startsWith("§8Filter Orders")
                || title.startsWith("§8Order Deliveries")
                || title.startsWith("§8Order Manager")
                || title.startsWith("§8Choose Order Item")
                || title.startsWith("§8Manage Order")
                || "§8Breezy Friends".equals(title)
                || "§8Remove Friend?".equals(title)
                || title.startsWith("§8Breezy Settings §7| §f")) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMarketGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        boolean market = "§8Breezy Auction House".equals(title) || "§8Breezy Buy Orders".equals(title)
                || "§8Confirm Auction Purchase".equals(title) || "§8Confirm Order Fulfillment".equals(title)
                || title.startsWith("§8Filter Orders") || title.equals("§8Configure Order")
                || title.startsWith("§8Order Deliveries") || title.startsWith("§8Order Manager")
                || title.startsWith("§8Choose Order Item") || title.startsWith("§8Manage Order");
        if (!market) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        Inventory original = event.getView().getTopInventory();
        // Inventory transitions must happen after the click event has completed.
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory() == original)
                handleMarketClick(player, title, slot);
        });
    }

    private void handleMarketClick(Player player, String title, int slot) {
        boolean ah = "§8Breezy Auction House".equals(title);
        boolean orderMenu = "§8Breezy Buy Orders".equals(title);
        boolean ahConfirm = "§8Confirm Auction Purchase".equals(title);
        boolean orderConfirm = "§8Confirm Order Fulfillment".equals(title);
        if (title.startsWith("§8Filter Orders")) {
            
            
            
            int page = orderPickerPages.getOrDefault(player.getUniqueId(), 0);
            if (slot == 45) { openOrderFilter(player, page - 1); return; }
            if (slot == 53) { openOrderFilter(player, page + 1); return; }
            if (slot == 49) { openOrdersGui(player, 0, ""); return; }
            List<Material> items = orderMaterials();
            int index = page * 45 + slot;
            if (slot >= 0 && slot < 45 && index < items.size())
                openOrdersGui(player, 0, items.get(index).name());
            return;
        }
        if (title.equals("§8Configure Order")) {
            
            
            UUID uuid = player.getUniqueId();
            String draft = orderDrafts.get(uuid);
            if (draft == null) { openOrdersGui(player, 0, ""); return; }
            String[] parts = draft.split("\\|", -1);
            if (parts.length != 3) { orderDrafts.remove(uuid); openOrdersGui(player, 0, ""); return; }
            
            if (slot == 22) {
                orderDrafts.remove(uuid);
                openOrderPicker(player, 0);
                return;
            }
            if (slot == 26) {
                orderDrafts.remove(uuid);
                player.closeInventory();
                ordersCommand(player, new String[]{"create", parts[0], parts[1], parts[2]});
                openOrdersGui(player, 0, "");
                return;
            }
            int quantity = Integer.parseInt(parts[1]);
            BigDecimal price = new BigDecimal(parts[2]);
            int[] steps = {1, 16, 64, 256};
            if (slot >= 9 && slot <= 12) quantity = Math.max(1, quantity - steps[slot - 9]);
            else if (slot >= 14 && slot <= 17) quantity = Math.min(2304, quantity + steps[slot - 14]);
            else if (slot >= 27 && slot <= 30) price = price.subtract(BigDecimal.valueOf(steps[slot - 27])).max(new BigDecimal("0.01"));
            else if (slot >= 32 && slot <= 35) price = price.add(BigDecimal.valueOf(steps[slot - 32])).min(new BigDecimal("1000000000000"));
            else if (slot == 31) price = price.subtract(new BigDecimal("0.01")).max(new BigDecimal("0.01"));
            else if (slot == 40) price = price.add(new BigDecimal("0.01")).min(new BigDecimal("1000000000000"));
            else return;
            orderDrafts.put(uuid, parts[0] + "|" + quantity + "|" + price.toPlainString());
            openOrderDraftGui(player);
            return;
        }
        if (title.startsWith("§8Order Deliveries")) {
            
            
            
            int page = orderPickerPages.getOrDefault(player.getUniqueId(), 0);
            if (slot == 45) openOrderDeliveries(player, page - 1);
            else if (slot == 53) openOrderDeliveries(player, page + 1);
            else if (slot == 49) openOrdersGui(player, 0, "");
            else if (slot == 51) {
                ordersCommand(player, new String[]{"claim"});
                openOrderDeliveries(player, page);
            } else if (slot >= 0 && slot < 45) {
                UUID uuid = player.getUniqueId();
                List<ItemStack> pending = new ArrayList<>(orders.getList("pending-items." + uuid, List.of()).stream()
                        .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
                int index = page * 45 + slot;
                if (index < pending.size()) {
                    if (giveItemSafely(player, pending.get(index))) {
                        pending.remove(index);
                        orders.set("pending-items." + uuid, pending.isEmpty() ? null : pending);
                        saveOrders();
                        player.sendMessage("§aDelivery claimed.");
                    } else player.sendMessage("§cNot enough inventory space.");
                    openOrderDeliveries(player, page);
                }
            }
            return;
        }
        if (title.startsWith("§8Order Manager") || title.startsWith("§8Choose Order Item") || title.startsWith("§8Manage Order")) {
            
            
            handleOrderManager(player, title, slot);
            return;
        }
        if (!ah && !orderMenu && !ahConfirm && !orderConfirm) return;
        
        
        
        if (ahConfirm || orderConfirm) {
            String id = ahConfirm ? pendingAuctionConfirmations.get(player.getUniqueId()) : pendingOrderConfirmations.get(player.getUniqueId());
            if (id == null) { player.closeInventory(); return; }
            if (slot == 15) {
                if (ahConfirm) {
                    pendingAuctionConfirmations.remove(player.getUniqueId());
                    openAuctionGui(player, auctionGuiPages.getOrDefault(player.getUniqueId(), 0), auctionGuiFilters.getOrDefault(player.getUniqueId(), ""));
                } else {
                    pendingOrderConfirmations.remove(player.getUniqueId());
                    openOrdersGui(player, ordersGuiPages.getOrDefault(player.getUniqueId(), 0), ordersGuiFilters.getOrDefault(player.getUniqueId(), ""));
                }
            } else if (slot == 11) {
                player.closeInventory();
                if (ahConfirm) player.performCommand("ah confirm " + id);
                else {
                    pendingOrderConfirmations.remove(player.getUniqueId());
                    ordersCommand(player, new String[]{"fulfill", id});
                }
            }
            return;
        }
        int page = ah ? auctionGuiPages.getOrDefault(player.getUniqueId(), 0) : ordersGuiPages.getOrDefault(player.getUniqueId(), 0);
        String filter = ah ? auctionGuiFilters.getOrDefault(player.getUniqueId(), "") : ordersGuiFilters.getOrDefault(player.getUniqueId(), "");
        if (!ah && slot == 46) { openOrderPicker(player, 0); return; }
        if (!ah && slot == 47) { openMyOrders(player, 0); return; }
        if (!ah && slot == 51) { openOrderDeliveries(player, 0); return; }
        if (slot == 45) { if (ah) openAuctionGui(player, page - 1, filter); else openOrdersGui(player, page - 1, filter); return; }
        if (slot == 48) { if (ah) openAuctionGui(player, page, filter); else openOrdersGui(player, page, filter); return; }
        if (slot == 49 && !ah) { openOrderFilter(player, 0); return; }
        if (slot == 49) { player.closeInventory(); player.sendMessage("§eSearch with §f/ah search <item>§e."); return; }
        if (slot == 50) { if (ah) openAuctionGui(player, 0, ""); else openOrdersGui(player, 0, ""); return; }
        if (slot == 53) { if (ah) openAuctionGui(player, page + 1, filter); else openOrdersGui(player, page + 1, filter); return; }
        String id = (ah ? auctionGuiEntries : ordersGuiEntries).getOrDefault(player.getUniqueId(), Map.of()).get(slot);
        if (id == null) return;
        if (ah) {
            String root = "listings." + id;
            ItemStack item = auctions.getItemStack(root + ".item");
            if (item == null) { openAuctionGui(player, page, filter); return; }
            Inventory confirm = Bukkit.createInventory(null, 27, "§8Confirm Auction Purchase");
            confirm.setItem(11, marketButton(Material.LIME_CONCRETE, "§aConfirm purchase"));
            confirm.setItem(15, marketButton(Material.RED_CONCRETE, "§cGo back"));
            confirm.setItem(13, item.clone());
            ItemMeta meta = confirm.getItem(13).getItemMeta();
            if (meta != null) { meta.setLore(List.of("§7Price: §a" + format(money(auctions.getString(root + ".price", "0"))), "§7Seller: §f" + auctions.getString(root + ".seller-name", "Unknown"), "§8Listing #" + id)); confirm.getItem(13).setItemMeta(meta); }
            pendingAuctionConfirmations.put(player.getUniqueId(), id);
            player.openInventory(confirm);
        } else {
            String root = "entries." + id;
            Material material = Material.matchMaterial(orders.getString(root + ".material", ""));
            if (!orders.contains(root + ".buyer") || material == null) { openOrdersGui(player, page, filter); return; }
            Inventory confirm = Bukkit.createInventory(null, 27, "§8Confirm Order Fulfillment");
            confirm.setItem(11, marketButton(Material.LIME_CONCRETE, "§aConfirm fulfillment"));
            confirm.setItem(15, marketButton(Material.RED_CONCRETE, "§cGo back"));
            confirm.setItem(13, new ItemStack(material, Math.min(64, Math.max(1, orders.getInt(root + ".amount", 1)))));
            ItemMeta meta = confirm.getItem(13).getItemMeta();
            if (meta != null) { meta.setLore(List.of("§7Quantity: §f" + orders.getInt(root + ".amount"), "§7Payment: §a" + format(money(orders.getString(root + ".price", "0"))), "§7Buyer: §f" + orders.getString(root + ".buyer-name", "Unknown"), "§8Order #" + id)); confirm.getItem(13).setItemMeta(meta); }
            pendingOrderConfirmations.put(player.getUniqueId(), id);
            player.openInventory(confirm);
        }
    }

    private boolean auctionCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        expireAuctions();
        if (args.length == 0 || args[0].equalsIgnoreCase("browse")) {
            String filter = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "";
            openAuctionGui(player, 0, filter);
            return true;
        }
        if (args[0].equalsIgnoreCase("search")) {
            String filter = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "";
            openAuctionGui(player, 0, filter);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "list" -> {
                if (args.length != 2) {
                    player.sendMessage("Usage: /ah list <price>");
                    return true;
                }
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) {
                    player.sendMessage("Hold the item you want to list.");
                    return true;
                }
                if (hand.getType() == Material.SPAWNER) {
                    player.sendMessage("Spawner blocks cannot be listed on the Auction House.");
                    return true;
                }
                BigDecimal price;
                try {
                    price = new BigDecimal(args[1]).setScale(2, RoundingMode.UNNECESSARY);
                } catch (NumberFormatException | ArithmeticException exception) {
                    player.sendMessage("Enter a valid price with up to two decimal places.");
                    return true;
                }
                if (price.signum() <= 0) {
                    player.sendMessage("The listing price must be greater than zero.");
                    return true;
                }
                String id = String.valueOf(auctions.getInt("next-id", 1));
                String root = "listings." + id;
                auctions.set(root + ".seller", player.getUniqueId().toString());
                auctions.set(root + ".seller-name", player.getName());
                auctions.set(root + ".price", price.toPlainString());
                auctions.set(root + ".created", Instant.now().toEpochMilli());
                auctions.set(root + ".expires", Instant.now().plusSeconds(86400).toEpochMilli());
                auctions.set(root + ".item", hand.clone());
                auctions.set("next-id", Integer.parseInt(id) + 1);
                saveAuctions();
                player.getInventory().setItemInMainHand(null);
                player.sendMessage("Listed " + hand.getAmount() + "x " + hand.getType().name() + " as auction #" + id + " for " + format(price) + ".");
                return true;
            }
            case "buy" -> {
                if (args.length != 2) {
                    player.sendMessage("Usage: /ah buy <listing-id>");
                    return true;
                }
                String id = args[1];
                String root = "listings." + id;
                if (!auctionListings().contains(id) || auctions.getItemStack(root + ".item") == null) {
                    player.sendMessage("That listing is no longer available.");
                    return true;
                }
                pendingAuctionConfirmations.put(player.getUniqueId(), id);
                player.sendMessage("§eConfirm purchase of " + auctions.getItemStack(root + ".item").getType().name() + " for " + format(money(auctions.getString(root + ".price", "0"))) + " with §a/ah confirm " + id + "§e.");
                return true;
            }
            case "confirm" -> {
                if (args.length != 2 || !args[1].equals(pendingAuctionConfirmations.get(player.getUniqueId()))) {
                    player.sendMessage("No matching purchase confirmation. Use /ah buy <listing-id> first.");
                    return true;
                }
                pendingAuctionConfirmations.remove(player.getUniqueId());
                String id = args[1];
                String root = "listings." + id;
                ItemStack item = auctions.getItemStack(root + ".item");
                if (item == null || !auctionListings().contains(id)) {
                    player.sendMessage("That listing is no longer available.");
                    return true;
                }
                if (item.getType() == Material.SPAWNER) {
                    player.sendMessage("Spawner blocks cannot be purchased through the Auction House.");
                    return true;
                }
                UUID seller;
                try {
                    seller = UUID.fromString(auctions.getString(root + ".seller", ""));
                } catch (IllegalArgumentException exception) {
                    player.sendMessage("This listing has invalid seller data. Contact staff.");
                    return true;
                }
                if (seller.equals(player.getUniqueId())) {
                    player.sendMessage("You cannot buy your own listing.");
                    return true;
                }
                BigDecimal price = money(auctions.getString(root + ".price", "0"));
                if (!earnedMoney.contains(player.getUniqueId())) {
                    player.sendMessage("You must earn Money before buying items.");
                    return true;
                }
                if (balance(player.getUniqueId()).compareTo(price) < 0) {
                    player.sendMessage("You do not have enough Money.");
                    return true;
                }
                if (!giveItemSafely(player, item)) {
                    player.sendMessage("Make room in your inventory before buying.");
                    return true;
                }
                balances.put(player.getUniqueId(), balance(player.getUniqueId()).subtract(price));
                balances.put(seller, balance(seller).add(price));
                earnedMoney.add(seller);
                auctions.set(root, null);
                saveBalances();
                saveAuctions();
                recordTransaction("AH_BUY", player.getUniqueId(), seller, price, "Auction #" + id);
                player.sendMessage("Purchase complete. You bought " + item.getType().name() + " for " + format(price) + ".");
                Player sellerOnline = Bukkit.getPlayer(seller);
                if (sellerOnline != null && social.getBoolean("settings." + seller + ".auction-alerts", true))
                    sellerOnline.sendMessage("Your auction #" + id + " sold for " + format(price) + ".");
                return true;
            }
            case "cancel" -> {
                if (args.length != 2) {
                    player.sendMessage("Usage: /ah cancel <listing-id>");
                    return true;
                }
                String id = args[1];
                String root = "listings." + id;
                if (!auctionListings().contains(id) || !player.getUniqueId().toString().equals(auctions.getString(root + ".seller"))) {
                    player.sendMessage("You do not own that active listing.");
                    return true;
                }
                ItemStack item = auctions.getItemStack(root + ".item");
                if (item != null && !giveItemSafely(player, item)) {
                    player.sendMessage("Make room in your inventory before cancelling.");
                    return true;
                }
                auctions.set(root, null);
                saveAuctions();
                player.sendMessage("Auction #" + id + " cancelled; your item was returned.");
                return true;
            }
            default -> {
                player.sendMessage("Usage: /ah [browse [item]|list <price>|buy <id>|confirm <id>|cancel <id>]");
                return true;
            }
        }
    }

    private boolean giveItemSafely(Player player, ItemStack item) {
        org.bukkit.inventory.Inventory simulated = Bukkit.createInventory(null, 36);
        simulated.setStorageContents(player.getInventory().getStorageContents());
        if (!simulated.addItem(item.clone()).isEmpty()) return false;
        player.getInventory().setStorageContents(simulated.getStorageContents());
        return true;
    }

    private void expireAuctions() {
        if (auctions == null) return;
        ConfigurationSection listings = auctionListings();
        long now = Instant.now().toEpochMilli();
        for (String id : new ArrayList<>(listings.getKeys(false))) {
            String root = "listings." + id;
            if (auctions.getLong(root + ".expires", Long.MAX_VALUE) > now) continue;
            String seller = auctions.getString(root + ".seller", "");
            ItemStack item = auctions.getItemStack(root + ".item");
            if (item != null && !seller.isBlank()) {
                List<ItemStack> pending = new ArrayList<>(auctions.getList("pending-returns." + seller, List.of()).stream()
                        .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
                pending.add(item);
                auctions.set("pending-returns." + seller, pending);
            }
            auctions.set(root, null);
        }
        saveAuctions();
    }

    private void claimPendingReturns(Player player) {
        List<?> pending = auctions.getList("pending-returns." + player.getUniqueId(), List.of());
        if (pending.isEmpty()) return;
        List<ItemStack> stillPending = new ArrayList<>();
        for (Object value : pending) {
            if (!(value instanceof ItemStack item) || !giveItemSafely(player, item)) {
                if (value instanceof ItemStack item) stillPending.add(item);
            }
        }
        auctions.set("pending-returns." + player.getUniqueId(), stillPending.isEmpty() ? null : stillPending);
        saveAuctions();
        player.sendMessage("§aYour expired auction items have been returned where inventory space allowed.");
    }


    private void saveOrders() {
        if (orders == null || ordersFile == null) return;
        try { orders.save(ordersFile); }
        catch (IOException exception) { getLogger().severe("Could not save buy orders: " + exception.getMessage()); }
    }

    private void expireOrders() {
        if (orders == null) return;
        ConfigurationSection entries = orders.getConfigurationSection("entries");
        if (entries == null) return;
        long now = Instant.now().toEpochMilli();
        for (String id : new ArrayList<>(entries.getKeys(false))) {
            if (orders.getLong("entries." + id + ".expires", Long.MAX_VALUE) <= now) {
                orders.set("entries." + id, null);
            }
        }
        saveOrders();
    }

    private List<Material> orderMaterials() {
        return java.util.Arrays.stream(Material.values()).filter(m -> m.isItem() && !m.isAir() && !m.isLegacy() && m != Material.SPAWNER)
                .sorted(Comparator.comparing(Material::name)).toList();
    }

    private void openOrderPicker(Player player, int page) {
        List<Material> items = orderMaterials();
        int max = Math.max(0, (items.size() - 1) / 45);
        page = Math.max(0, Math.min(page, max));
        orderPickerPages.put(player.getUniqueId(), page);
        Inventory gui = Bukkit.createInventory(null, 54, "§8Choose Order Item");
        for (int i = page * 45; i < Math.min(items.size(), (page + 1) * 45); i++) {
            Material m = items.get(i);
            gui.setItem(i % 45, marketButton(m, "§e" + m.name().replace('_', ' '), "§7Click to request this item."));
        }
        gui.setItem(45, marketButton(Material.ARROW, "§ePrevious"));
        gui.setItem(49, marketButton(Material.BARRIER, "§cBack"));
        gui.setItem(53, marketButton(Material.ARROW, "§eNext"));
        player.openInventory(gui);
    }

    private void openOrderFilter(Player player, int page) {
        List<Material> items = orderMaterials();
        page = Math.max(0, Math.min(page, Math.max(0, (items.size() - 1) / 45)));
        orderPickerPages.put(player.getUniqueId(), page);
        Inventory gui = Bukkit.createInventory(null, 54, "§8Filter Orders");
        for (int i = page * 45; i < Math.min(items.size(), (page + 1) * 45); i++) {
            Material m = items.get(i);
            gui.setItem(i % 45, marketButton(m, "§e" + m.name().replace('_', ' '), "§7Click to filter orders."));
        }
        gui.setItem(45, marketButton(Material.ARROW, "§ePrevious page"));
        gui.setItem(49, marketButton(Material.BARRIER, "§cBack to all orders"));
        gui.setItem(53, marketButton(Material.ARROW, "§eNext page"));
        player.openInventory(gui);
    }

    private void openOrderDraftGui(Player player) {
        String draft = orderDrafts.get(player.getUniqueId());
        if (draft == null) return;
        String[] parts = draft.split("\\|", -1);
        if (parts.length != 3) return;
        Material material = Material.matchMaterial(parts[0]);
        if (material == null) return;
        Inventory gui = Bukkit.createInventory(null, 45, "§8Configure Order");
        gui.setItem(4, marketButton(material, "§e" + parts[0].replace('_', ' '),
                "§7Quantity: §f" + parts[1], "§7Total price: §a" + format(new BigDecimal(parts[2]))));
        int[] steps = {1, 16, 64, 256};
        for (int i = 0; i < steps.length; i++) {
            gui.setItem(9 + i, marketButton(Material.RED_STAINED_GLASS_PANE, "§cQuantity -" + steps[i]));
            gui.setItem(14 + i, marketButton(Material.LIME_STAINED_GLASS_PANE, "§aQuantity +" + steps[i]));
            gui.setItem(27 + i, marketButton(Material.RED_STAINED_GLASS_PANE, "§cPrice -" + steps[i]));
            gui.setItem(32 + i, marketButton(Material.LIME_STAINED_GLASS_PANE, "§aPrice +" + steps[i]));
        }
        gui.setItem(31, marketButton(Material.RED_STAINED_GLASS_PANE, "§cPrice -0.01"));
        gui.setItem(40, marketButton(Material.LIME_STAINED_GLASS_PANE, "§aPrice +0.01"));
        gui.setItem(22, marketButton(Material.ARROW, "§eBack to item selection"));
        gui.setItem(26, marketButton(Material.EMERALD_BLOCK, "§aConfirm order", "§7Total price: §a" + format(new BigDecimal(parts[2])), "§7Funds are charged only when fulfilled."));
        player.openInventory(gui);
    }

    private void openOrderDeliveries(Player player, int page) {
        List<ItemStack> pending = orders.getList("pending-items." + player.getUniqueId(), List.of()).stream()
                .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList();
        int maxPage = Math.max(0, (pending.size() - 1) / 45);
        page = Math.max(0, Math.min(page, maxPage));
        orderPickerPages.put(player.getUniqueId(), page);
        Inventory gui = Bukkit.createInventory(null, 54, "§8Order Deliveries");
        for (int i = page * 45; i < Math.min(pending.size(), (page + 1) * 45); i++) {
            ItemStack display = pending.get(i).clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add("§aClick to claim this delivery.");
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
            gui.setItem(i % 45, display);
        }
        if (pending.isEmpty()) gui.setItem(22, marketButton(Material.GRAY_STAINED_GLASS_PANE, "§7No pending deliveries"));
        gui.setItem(45, marketButton(Material.ARROW, "§ePrevious page"));
        gui.setItem(49, marketButton(Material.BARRIER, "§cBack to orders"));
        gui.setItem(51, marketButton(Material.HOPPER, "§aClaim all deliveries", "§7Collect pending items into your inventory."));
        gui.setItem(53, marketButton(Material.ARROW, "§eNext page"));
        player.openInventory(gui);
    }

    private void openMyOrders(Player player, int page) {
        ConfigurationSection entries = orders.getConfigurationSection("entries");
        List<String> ids = entries == null ? new ArrayList<>() : new ArrayList<>(entries.getKeys(false));
        ids.removeIf(id -> !player.getUniqueId().toString().equals(orders.getString("entries." + id + ".buyer")));
        ids.sort((a,b) -> Long.compare(orders.getLong("entries." + b + ".created"), orders.getLong("entries." + a + ".created")));
        page = Math.max(0, Math.min(page, Math.max(0, (ids.size() - 1) / 45)));
        orderPickerPages.put(player.getUniqueId(), page);
        Inventory gui = Bukkit.createInventory(null, 54, "§8Order Manager");
        Map<Integer, String> slots = new HashMap<>();
        for (int i = page * 45; i < Math.min(ids.size(), (page + 1) * 45); i++) {
            String id = ids.get(i), root = "entries." + id;
            Material m = Material.matchMaterial(orders.getString(root + ".material", ""));
            if (m == null) continue;
            gui.setItem(i % 45, marketButton(m, "§eOrder #" + id, "§7Quantity: " + orders.getInt(root + ".amount"),
                    "§7Total: " + format(money(orders.getString(root + ".price", "0"))), "§eClick to manage."));
            slots.put(i % 45, id);
        }
        ordersGuiEntries.put(player.getUniqueId(), slots);
        gui.setItem(45, marketButton(Material.ARROW, "§ePrevious"));
        gui.setItem(49, marketButton(Material.BARRIER, "§cBack"));
        gui.setItem(53, marketButton(Material.ARROW, "§eNext"));
        player.openInventory(gui);
    }

    private void handleOrderManager(Player player, String title, int slot) {
        UUID uuid = player.getUniqueId();
        int page = orderPickerPages.getOrDefault(uuid, 0);
        if (title.startsWith("§8Choose Order Item")) {
            if (slot == 45) { openOrderPicker(player, page - 1); return; }
            if (slot == 53) { openOrderPicker(player, page + 1); return; }
            if (slot == 49) { openOrdersGui(player, 0, ""); return; }
            List<Material> items = orderMaterials();
            int index = page * 45 + slot;
            if (slot < 0 || slot >= 45 || index >= items.size()) return;
            if (!earnedMoney.contains(uuid)) { player.sendMessage("§cEarn Money before creating orders."); return; }
            String material = items.get(index).name();
            orderDrafts.put(uuid, material + "|1|1");
            openOrderDraftGui(player);
            return;
        }
        if (title.startsWith("§8Manage Order Cancel ")) {
            String id = title.substring("§8Manage Order Cancel ".length());
            if (slot == 11) { ordersCommand(player, new String[]{"cancel", id}); openMyOrders(player, page); }
            else if (slot == 15) openMyOrders(player, page);
            return;
        }
        if (title.startsWith("§8Manage Order ")) {
            String id = title.substring("§8Manage Order ".length());
            if (slot == 11) {
                Inventory confirm = Bukkit.createInventory(null, 27, "§8Manage Order Cancel " + id);
                confirm.setItem(11, marketButton(Material.LIME_CONCRETE, "§aConfirm cancellation", "§7Cancel this buy order."));
                confirm.setItem(15, marketButton(Material.RED_CONCRETE, "§cKeep order"));
                player.openInventory(confirm);
            } else if (slot == 15) openMyOrders(player, page);
            return;
        }
        if (slot == 45) { openMyOrders(player, page - 1); return; }
        if (slot == 53) { openMyOrders(player, page + 1); return; }
        if (slot == 49) { openOrdersGui(player, 0, ""); return; }
        String id = ordersGuiEntries.getOrDefault(uuid, Map.of()).get(slot);
        if (id == null || !uuid.toString().equals(orders.getString("entries." + id + ".buyer"))) return;
        Inventory gui = Bukkit.createInventory(null, 27, "§8Manage Order " + id);
        gui.setItem(11, marketButton(Material.RED_CONCRETE, "§cCancel order"));
        gui.setItem(15, marketButton(Material.ARROW, "§eGo back"));
        player.openInventory(gui);
    }

    private boolean ordersCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game."); return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("browse")) {
            String filter = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "";
            openOrdersGui(player, 0, filter);
            return true;
        }
        if (args[0].equalsIgnoreCase("search")) {
            String filter = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "";
            openOrdersGui(player, 0, filter);
            return true;
        }
        if (args[0].equalsIgnoreCase("pending")) {
            List<?> pending = orders.getList("pending-items." + player.getUniqueId(), List.of());
            player.sendMessage("§7Pending deliveries: §f" + pending.size());
            if (!pending.isEmpty()) player.sendMessage("§7Open /orders and use the deliveries button to collect items.");
            return true;
        }
        if (args[0].equalsIgnoreCase("claim")) {
            UUID uuid = player.getUniqueId();
            List<ItemStack> pending = new ArrayList<>(orders.getList("pending-items." + uuid, List.of()).stream()
                    .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
            if (pending.isEmpty()) {
                player.sendMessage("§7You have no pending order deliveries.");
                return true;
            }
            List<ItemStack> remaining = new ArrayList<>();
            int claimed = 0;
            for (ItemStack item : pending) {
                if (giveItemSafely(player, item)) claimed++;
                else remaining.add(item);
            }
            orders.set("pending-items." + uuid, remaining.isEmpty() ? null : remaining);
            saveOrders();
            player.sendMessage("§aClaimed " + claimed + " order deliveries. §7Pending: " + remaining.size());
            if (!remaining.isEmpty()) player.sendMessage("§7Free up inventory space and claim the remaining deliveries in /orders.");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "create" -> {
                if (!earnedMoney.contains(player.getUniqueId())) {
                    player.sendMessage("You must earn Money before creating buy orders.");
                    return true;
                }
                if (args.length != 4) {
                    player.sendMessage("Usage: /orders create <material> <quantity> <total-price>");
                    return true;
                }
                Material material = Material.matchMaterial(args[1]);
                if (material == null || !material.isItem() || material.isAir() || material == Material.SPAWNER) {
                    player.sendMessage("Enter a valid item material (spawners cannot be ordered).");
                    return true;
                }
                int quantity;
                BigDecimal price;
                try {
                    quantity = Integer.parseInt(args[2]);
                    price = new BigDecimal(args[3]).setScale(2, RoundingMode.UNNECESSARY);
                } catch (NumberFormatException | ArithmeticException exception) {
                    player.sendMessage("Enter a whole-number quantity and a price with up to two decimals.");
                    return true;
                }
                if (quantity < 1 || quantity > 2304 || price.signum() <= 0 || price.compareTo(new BigDecimal("1000000000000")) > 0) {
                    player.sendMessage("Quantity must be 1–2304 and total price must be positive and at most 1 trillion.");
                    return true;
                }
                int id = orders.getInt("next-id", 1);
                String root = "entries." + id;
                orders.set(root + ".buyer", player.getUniqueId().toString());
                orders.set(root + ".buyer-name", player.getName());
                orders.set(root + ".material", material.name());
                orders.set(root + ".amount", quantity);
                orders.set(root + ".price", price.toPlainString());
                orders.set(root + ".created", Instant.now().toEpochMilli());
                orders.set(root + ".expires", Instant.now().plusSeconds(86400).toEpochMilli());
                orders.set("next-id", id + 1);
                saveOrders();
                player.sendMessage("Created buy order #" + id + " for " + quantity + "x " + material.name()
                        + " at a total price of " + format(price) + ". Funds are only checked when fulfilled.");
                return true;
            }
            case "fulfill" -> {
                if (args.length != 2) { player.sendMessage("Usage: /orders fulfill <id>"); return true; }
                expireOrders();
                String id = args[1];
                String root = "entries." + id;
                if (!orders.contains(root + ".buyer")) { player.sendMessage("That order is no longer available."); return true; }
                UUID buyer;
                try { buyer = UUID.fromString(orders.getString(root + ".buyer", "")); }
                catch (IllegalArgumentException exception) { player.sendMessage("This order has invalid buyer data."); return true; }
                if (buyer.equals(player.getUniqueId())) { player.sendMessage("You cannot fulfill your own order."); return true; }
                Material material = Material.matchMaterial(orders.getString(root + ".material", ""));
                int quantity = orders.getInt(root + ".amount", 0);
                BigDecimal price = money(orders.getString(root + ".price", "0"));
                if (material == null || material == Material.SPAWNER || quantity < 1 || price.signum() <= 0) {
                    player.sendMessage("This order has invalid data. Contact staff."); return true;
                }
                if (!earnedMoney.contains(buyer)) {
                    player.sendMessage("The buyer must earn Money before a buy order can be fulfilled."); return true;
                }
                if (balance(buyer).compareTo(price) < 0) {
                    player.sendMessage("The buyer does not currently have enough Money. The order remains open."); return true;
                }
                ItemStack paymentItem = new ItemStack(material, quantity);
                org.bukkit.inventory.Inventory simulated = Bukkit.createInventory(null, 36);
                simulated.setStorageContents(player.getInventory().getStorageContents());
                if (!simulated.removeItem(paymentItem.clone()).isEmpty()) {
                    player.sendMessage("You do not have the required " + quantity + "x " + material.name() + "."); return true;
                }
                Player onlineBuyer = Bukkit.getPlayer(buyer);
                // Queue every delivery, whether the buyer is online or offline.
                // The buyer claims it through the orders GUI when ready.
                List<ItemStack> pending = new ArrayList<>(orders.getList("pending-items." + buyer, List.of()).stream()
                        .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
                pending.add(paymentItem);
                player.getInventory().setStorageContents(simulated.getStorageContents());
                orders.set("pending-items." + buyer, pending);
                balances.put(buyer, balance(buyer).subtract(price));
                balances.put(player.getUniqueId(), balance(player.getUniqueId()).add(price));
                earnedMoney.add(player.getUniqueId());
                orders.set(root, null);
                saveBalances();
                saveOrders();
                recordTransaction("ORDER_FULFILL", buyer, player.getUniqueId(), price, "Buy order #" + id);
                player.sendMessage("Fulfilled order #" + id + " and received " + format(price) + ".");
                if (onlineBuyer != null && social.getBoolean("settings." + buyer + ".order-alerts", true))
                    onlineBuyer.sendMessage("Your buy order #" + id + " was fulfilled. Claim your delivery in /orders.");
                return true;
            }
            case "cancel" -> {
                if (args.length != 2) { player.sendMessage("Usage: /orders cancel <id>"); return true; }
                String root = "entries." + args[1];
                if (!player.getUniqueId().toString().equals(orders.getString(root + ".buyer"))) {
                    player.sendMessage("You do not own that open order."); return true;
                }
                orders.set(root, null);
                saveOrders();
                player.sendMessage("Cancelled buy order #" + args[1] + ".");
                return true;
            }
            default -> {
                player.sendMessage("Usage: /orders [pending|claim|browse [material]|create <material> <quantity> <total-price>|fulfill <id>|cancel <id>]");
                return true;
            }
        }
    }

    private boolean baltopCommand(CommandSender sender) {
        int limit = Math.max(1, getConfig().getInt("economy.baltop-size", 10));
        var ranked = balances.entrySet().stream()
                .filter(entry -> entry.getValue().signum() > 0)
                .sorted(Map.Entry.<UUID, BigDecimal>comparingByValue(Comparator.reverseOrder()))
                .limit(limit)
                .collect(Collectors.toList());

        sender.sendMessage("§6§lBreezy SMP — Richest Players");
        if (ranked.isEmpty()) {
            sender.sendMessage("§7No balances have been recorded yet.");
            return true;
        }
        int position = 1;
        for (Map.Entry<UUID, BigDecimal> entry : ranked) {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(entry.getKey());
            String name = offline.getName() == null ? "Unknown" : offline.getName();
            sender.sendMessage("§e#" + position++ + " §f" + name + " §7— §a" + format(entry.getValue()));
        }
        return true;
    }
}
