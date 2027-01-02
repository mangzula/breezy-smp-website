package net.breezysmp.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.entity.Monster;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.Material;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Team;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import io.papermc.paper.chat.ChatRenderer;
import net.kyori.adventure.text.Component;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.block.sign.Side;
import io.papermc.paper.event.packet.UncheckedSignChangeEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.util.Vector;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.Particle;
import org.bukkit.block.TileState;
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
import java.util.Collections;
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
    private final SettingsDialogService settingsDialogs = new SettingsDialogService();
    private final TeleportConfirmationGuiService teleportConfirmationGuis = new TeleportConfirmationGuiService();
    private ChamberService chamberService;
    private FakePlayerNpcService fakePlayerNpcs;
    // Hide redundant namespaced command entries from the client command list.
    // The normal commands and their aliases remain available.
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> choices = new ArrayList<>();
        Runnable players = () -> Bukkit.getOnlinePlayers().stream()
                .filter(p -> !p.hasMetadata("breezystaff-supervanish"))
                .forEach(p -> choices.add(p.getName()));
        if (args.length == 1) {
            switch (cmd) {
                case "bounties" -> { choices.add("list"); players.run(); }
                case "pay", "msg", "tpa", "tpahere", "ignore", "breezygive" -> players.run();
                case "ah" -> choices.addAll(List.of("browse", "history", "list", "buy", "cancel"));
                case "orders" -> choices.addAll(List.of("browse", "create", "fulfill", "cancel"));
                case "friend" -> choices.addAll(List.of("add", "accept", "deny", "remove", "block", "unblock", "list"));
                case "follow" -> players.run();
                case "mangcoins" -> {
                    if (sender.hasPermission("breezycore.admin"))
                        choices.addAll(List.of("give", "giveaway", "game", "panel"));
                }
                case "rank" -> {
                    if (sender.hasPermission("breezycore.admin")) choices.add("reset");
                }
                case "home" -> {
                    choices.add("rename");
                    if (sender instanceof Player player) {
                        ConfigurationSection section = homes.getConfigurationSection(player.getUniqueId() + ".homes");
                        if (section != null) choices.addAll(section.getKeys(false));
                    }
                }
                case "delhome" -> {
                    if (sender instanceof Player player) {
                        ConfigurationSection section = homes.getConfigurationSection(player.getUniqueId() + ".homes");
                        if (section != null) choices.addAll(section.getKeys(false));
                    }
                }
                case "crate" -> choices.addAll(List.of("list", "item", "odds", "open", "place", "remove", "give", "reload"));
                case "spawn" -> { if (sender.hasPermission("breezycore.bait.admin")) choices.addAll(List.of("player", "base", "spawner", "diamonds", "vault", "netherite", "supply")); }
                case "bait" -> { if (sender.hasPermission("breezycore.bait.admin")) choices.addAll(List.of("logs", "clear", "spawn")); }
                case "chamber" -> { if (sender.hasPermission("breezycore.chamber")) choices.addAll(List.of("start", "visit", "status", "release", "appeals")); else choices.add("appeal"); }
                case "sell" -> { }
                default -> { }
            }
        } else if (args.length == 2) {
            switch (cmd) {
                case "pay", "msg", "tpa", "ignore" -> { }
                case "friend" -> {
                    if (Set.of("add", "accept", "deny", "remove", "block", "unblock").contains(args[0].toLowerCase(Locale.ROOT))) players.run();
                }
                case "bounties" -> {
                    if (!args[0].equalsIgnoreCase("list")) players.run();
                }
                case "ah" -> {
                    if (Set.of("buy", "cancel").contains(args[0].toLowerCase(Locale.ROOT))) {
                        ConfigurationSection listings = auctions.getConfigurationSection("listings");
                        if (listings != null) choices.addAll(listings.getKeys(false));
                    }
                }
                case "orders" -> {
                    if (args[0].equalsIgnoreCase("fulfill") || args[0].equalsIgnoreCase("cancel")) {
                        ConfigurationSection entries = orders.getConfigurationSection("entries");
                        if (entries != null) choices.addAll(entries.getKeys(false));
                    } else if (args[0].equalsIgnoreCase("create")) {
                        for (Material material : Material.values()) if (material.isItem() && !material.isAir()) choices.add(material.name().toLowerCase(Locale.ROOT));
                    }
                }
                case "mangcoins" -> {
                    if (sender.hasPermission("breezycore.admin") && args[0].equalsIgnoreCase("give")) players.run();
                    if (sender.hasPermission("breezycore.admin") && args[0].equalsIgnoreCase("game"))
                        choices.addAll(List.of("steak", "math", "mango"));
                }
                case "rank" -> {
                    if (sender.hasPermission("breezycore.admin") && args[0].equalsIgnoreCase("reset")) players.run();
                }
                case "home" -> {
                    if (args[0].equalsIgnoreCase("rename") && sender instanceof Player player) {
                        ConfigurationSection section = homes.getConfigurationSection(player.getUniqueId() + ".homes");
                        if (section != null) choices.addAll(section.getKeys(false));
                    }
                }
                case "breezygive" -> choices.addAll(List.of("mangopickaxe", "mangoaxe", "mangoshovel", "mangohoe", "breezesword", "breezespear", "breezetotem"));
                case "spawn" -> { if (sender.hasPermission("breezycore.bait.admin") && Set.of("player", "base", "spawner", "diamonds", "vault", "netherite", "supply").contains(args[0].toLowerCase(Locale.ROOT))) players.run(); }
                case "chamber" -> { if (sender.hasPermission("breezycore.chamber") && Set.of("start", "visit", "status", "release").contains(args[0].toLowerCase(Locale.ROOT))) players.run(); }
                case "bait" -> {
                    if (sender.hasPermission("breezycore.bait.admin")) {
                        if (args[0].equalsIgnoreCase("spawn"))
                            choices.addAll(List.of("player", "base", "spawner", "diamonds", "vault", "netherite", "chamber", "supply"));
                        else if (Set.of("clear", "logs").contains(args[0].toLowerCase(Locale.ROOT))) players.run();
                    }
                }
                case "crate" -> {
                    if (args[0].equalsIgnoreCase("give")) players.run();
                    if (Set.of("item", "odds", "open", "place", "remove").contains(args[0].toLowerCase(Locale.ROOT)))
                        choices.addAll(List.of("combat", "elite", "breeze"));
                }
                default -> { }
            }
        } else if (args.length == 3) {
            if (cmd.equals("mangcoins") && sender.hasPermission("breezycore.admin") && args[0].equalsIgnoreCase("game"))
                choices.addAll(List.of("1", "5", "10", "25", "50"));
            if (cmd.equals("crate") && args[0].equalsIgnoreCase("give")) choices.addAll(List.of("combat", "elite", "breeze"));
            if (cmd.equals("bait") && args[0].equalsIgnoreCase("spawn") && args[1].equalsIgnoreCase("diamonds"))
                choices.addAll(List.of("16", "24", "32", "48", "64"));
        }
        return choices.stream().filter(v -> v.toLowerCase(Locale.ROOT).startsWith(prefix))
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    @EventHandler
    public void onArmorStandSpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof ArmorStand armorStand) {
            armorStand.setArms(true);
        }
    }

    @EventHandler
    public void onCommandList(org.bukkit.event.player.PlayerCommandSendEvent event) {
        event.getCommands().removeIf(command -> command.toLowerCase(Locale.ROOT).startsWith("breezycore:")
                || command.equalsIgnoreCase("godmode")
                || command.equalsIgnoreCase("god"));
    }

    private final Map<UUID, BigDecimal> balances = new LinkedHashMap<>();
    private final Set<UUID> earnedMoney = new HashSet<>();
    private final Map<UUID, Long> lastMovement = new HashMap<>();
    private final Map<UUID, Integer> activeMinutes = new HashMap<>();
    private final Map<UUID, Integer> mangcoins = new HashMap<>();
    private final Map<String, ChatGameSession> activeChatGames = new HashMap<>();
    private static final String BREEZY_ANNOUNCEMENT_PREFIX = "§8[§6§lBREEZY§8] §e";
    private static final class ChatGameSession {
        final int reward;
        final String answer;
        int timeoutTaskId = -1;
        int pollTaskId = -1;
        ChatGameSession(int reward, String answer) {
            this.reward = reward;
            this.answer = answer;
        }
    }
    private File mangcoinsFile;
    private YamlConfiguration mangcoinsConfig;
    private final Map<UUID, org.bukkit.permissions.PermissionAttachment> storeRankAttachments = new HashMap<>();

    private String storeRank(UUID id) {
        String saved = mangcoinsConfig.getString("store-ranks." + id, "");
        if (saved == null) return "";
        return switch (saved.trim().toLowerCase(Locale.ROOT)) {
            case "breeze", "gust", "storm" -> saved.trim().toLowerCase(Locale.ROOT);
            default -> "";
        };
    }

    private int storeRankTier(UUID id) {
        return switch (storeRank(id)) {
            case "breeze" -> 1;
            case "gust" -> 2;
            case "storm" -> 3;
            default -> 0;
        };
    }

    private void applyStoreRank(Player player) {
        UUID id = player.getUniqueId();
        var old = storeRankAttachments.remove(id);
        if (old != null) player.removeAttachment(old);
        int tier = storeRankTier(id);
        if (tier > 0) {
            var attachment = player.addAttachment(this);
            storeRankAttachments.put(id, attachment);
            for (String name : List.of("breeze", "gust", "storm")) {
                int level = switch (name) { case "breeze" -> 1; case "gust" -> 2; default -> 3; };
                if (level <= tier) attachment.setPermission("breezy.rank." + name, true);
            }
        }
        if (player.isOnline()) updateScoreboard(player);
    }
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
    private static final class GuiCreationDraft {
        final String type;
        int stage;
        String material;
        int quantity;
        BigDecimal price;
        ItemStack item;
        String priceInput = "";
        String homeName;
        GuiCreationDraft(String type) { this.type = type; }
    }
    private final Map<UUID, GuiCreationDraft> pendingGuiCreations = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, String> pendingSignInputs = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Location> pendingSignLocations = new java.util.concurrent.ConcurrentHashMap<>();
    private File ordersFile;
    private YamlConfiguration orders;
    private File marketFile;
    private YamlConfiguration market;
    private File homesFile;
    private File socialFile;
    private YamlConfiguration social;
    private final Map<UUID, UUID> lastMessaged = new HashMap<>();
    private final Map<UUID, UUID> staffComposeTargets = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, String> staffComposeNames = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, UUID> staffCommandTargets = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, java.util.ArrayDeque<String>> staffRecentPublicChatHistory = new java.util.concurrent.ConcurrentHashMap<>();
    private static final class StaffMessagesHolder implements InventoryHolder {
        final List<UUID> players;
        final UUID target;
        final int page;
        StaffMessagesHolder(List<UUID> players, UUID target, int page) { this.players = players; this.target = target; this.page = page; }
        @Override public Inventory getInventory() { return null; }
    }
    private final Map<UUID, Long> lastChatMessage = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, String> chatModes = new java.util.concurrent.ConcurrentHashMap<>();
    private final HttpClient storeHttp = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private YamlConfiguration homes;
    private YamlConfiguration staffPunishmentsCache;
    private long staffPunishmentsCacheAt;
    private final Map<UUID, Long> combatUntil = new HashMap<>();
    private final Map<UUID, TpaRequest> tpaRequests = new HashMap<>();
    private record TpaRequest(UUID requester, long expiresAt, boolean requesterTeleports) {}
    private NamespacedKey toolIdKey;
    private NamespacedKey toolExpiryKey;
    private NamespacedKey baitTypeKey;
    private File baitEventsFile;
    private YamlConfiguration baitEvents;
    private final Map<UUID, Long> abilityCooldowns = new HashMap<>();
    private final Set<UUID> godmodePlayers = new HashSet<>();

    private CrateService crates;
    private EnderChestService inventoryService;
    private ProgressService progress;
    private TeamService teams;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        for (String commandName : getDescription().getCommands().keySet()) {
            org.bukkit.command.PluginCommand registered = getCommand(commandName);
            if (registered != null) registered.setTabCompleter(this::onTabComplete);
        }
        // The secret command remains executable; PlayerCommandSendEvent hides it from suggestions.
        crates = new CrateService(this);
        crates.enable();
        toolIdKey = new NamespacedKey(this, "breezy_tool");
        toolExpiryKey = new NamespacedKey(this, "breezy_tool_expires");
        baitTypeKey = new NamespacedKey(this, "breezy_bait_type");
        baitEventsFile = new File(getDataFolder(), "bait-events.yml");
        baitEvents = YamlConfiguration.loadConfiguration(baitEventsFile);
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
        marketFile = new File(getDataFolder(), "market.yml");
        market = YamlConfiguration.loadConfiguration(marketFile);
        initializeMarketPrices();
        homesFile = new File(getDataFolder(), "homes.yml");
        homes = YamlConfiguration.loadConfiguration(homesFile);
        socialFile = new File(getDataFolder(), "social.yml");
        social = YamlConfiguration.loadConfiguration(socialFile);
        teams = new TeamService(this);
        Bukkit.getPluginManager().registerEvents(teams, this);
        mangcoinsFile = new File(getDataFolder(), "mangcoins.yml");
        mangcoinsConfig = YamlConfiguration.loadConfiguration(mangcoinsFile);
        ConfigurationSection coinSection = mangcoinsConfig.getConfigurationSection("balances");
        if (coinSection != null) for (String key : coinSection.getKeys(false)) { try { mangcoins.put(UUID.fromString(key), Math.max(0, coinSection.getInt(key))); } catch (IllegalArgumentException ignored) {} }
        Bukkit.getScheduler().runTaskTimer(this, this::processActiveMinutes, 1200L, 1200L);
        scheduleNewPlayerTips();
        scheduleAutomaticMangcoinsGame();
        Bukkit.getScheduler().runTaskTimer(this, this::refreshScoreboards, 20L, 40L);
        Bukkit.getPluginManager().registerEvents(teleportConfirmationGuis, this);
        Bukkit.getScheduler().runTaskTimer(this,
                new CombatTimerActionBar(player -> combatUntil.getOrDefault(player.getUniqueId(), 0L)),
                1L, 10L);
        Bukkit.getScheduler().runTaskTimer(this, this::expireTools, 20L, 20L * 30L);
        Bukkit.getScheduler().runTaskTimer(this, this::queuePlayerDataSync, 20L, 1200L);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollSubscriptions, 80L,
                Math.max(1200L, getConfig().getLong("website.subscription-poll-seconds", 60L) * 20L));
        progress = new ProgressService(this);
        Bukkit.getPluginManager().registerEvents(progress, this);
        Bukkit.getScheduler().runTaskTimer(this, progress::minute, 1200L, 1200L);
        Bukkit.getPluginManager().registerEvents(this, this);
        if (Bukkit.getPluginManager().isPluginEnabled("ProtocolLib")) {
            fakePlayerNpcs = new FakePlayerNpcService(this);
            Bukkit.getPluginManager().registerEvents(fakePlayerNpcs, this);
        } else {
            getLogger().warning("ProtocolLib is unavailable; /spawn player fake NPCs are disabled.");
        }
        chamberService = new ChamberService(this);
        chamberService.enable();
        Bukkit.getPluginManager().registerEvents(chamberService, this);
        Bukkit.getPluginManager().registerEvents(new PistonCompatibilityService(), this);
        Bukkit.getPluginManager().registerEvents(new RedstoneSoundMuteService(this), this);
        Bukkit.getScheduler().runTaskTimer(this, this::syncInvisibleTabList, 10L, 10L);
        inventoryService = new EnderChestService(this);
        Bukkit.getPluginManager().registerEvents(inventoryService, this);
        Bukkit.getPluginManager().registerEvents(new InvisibleDeathMessageService(), this);
        getLogger().info("BreezyCore economy foundation enabled. No external economy dependency is used.");
    }

    @Override
    public void onDisable() {
        if (fakePlayerNpcs != null) fakePlayerNpcs.removeAll();
        if (inventoryService != null) inventoryService.save();
        if (progress != null) progress.save();
        if (crates != null) crates.save();
        saveBalances();
        saveTransactions();
        saveAuctions();
        saveOrders();
        saveMarket();
        saveHomes();
        saveSocial();
        if (teams != null) teams.save();
        saveMangcoins();
    }

    private void syncInvisibleTabList() {
        // Keep invisibility hidden from TAB for everyone, but show teammate name tags
        // on each teammate's private scoreboard.
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player viewer : online) {
            Scoreboard board = playerBoards.get(viewer.getUniqueId());
            if (board == null) {
                createScoreboard(viewer);
                board = playerBoards.get(viewer.getUniqueId());
            }
            if (board == null) continue;

            Set<String> visibleTeammateEntries = new HashSet<>();
            for (Player target : online) {
                if (viewer.equals(target)) continue;
                boolean invisible = target.hasPotionEffect(PotionEffectType.INVISIBILITY);
                if (invisible) viewer.unlistPlayer(target);
                else if (viewer.canSee(target) && !viewer.isListed(target)) viewer.listPlayer(target);

                if (invisible && teams != null && teams.isSameTeam(viewer.getUniqueId(), target.getUniqueId())) {
                    String teamName = "bzi" + target.getUniqueId().toString().replace("-", "").substring(0, 13);
                    Team nameTagTeam = board.getTeam(teamName);
                    if (nameTagTeam == null) nameTagTeam = board.registerNewTeam(teamName);
                    nameTagTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
                    nameTagTeam.addEntry(target.getName());
                    visibleTeammateEntries.add(target.getName());
                }
            }

            for (Team nameTagTeam : new ArrayList<>(board.getTeams())) {
                if (!nameTagTeam.getName().startsWith("bzi")) continue;
                for (String entry : new ArrayList<>(nameTagTeam.getEntries())) {
                    if (!visibleTeammateEntries.contains(entry)) nameTagTeam.removeEntry(entry);
                }
                if (nameTagTeam.getEntries().isEmpty()) nameTagTeam.unregister();
            }
        }
    }

    private String adminNotificationWatcherName() {
        return getConfig().getString("admin-notifications.watch-player", "Mangzula");
    }

    private boolean isAdminNotificationWatcher(Player player) {
        return player.getName().equalsIgnoreCase(adminNotificationWatcherName());
    }

    private Player getAdminNotificationWatcher() {
        return Bukkit.getPlayerExact(adminNotificationWatcherName());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAdminGameModeChange(PlayerGameModeChangeEvent event) {
        Player actor = event.getPlayer();
        if (!actor.isOp() || isAdminNotificationWatcher(actor)) return;
        Player watcher = getAdminNotificationWatcher();
        if (watcher == null) return;
        String mode = event.getNewGameMode().name().toLowerCase(Locale.ROOT);
        watcher.sendMessage("§8[§cStaff§8] §e" + actor.getName() + " §7changed gamemode to §f" + mode + "§7.");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void redirectWatcherVanillaAdminCommands(PlayerCommandPreprocessEvent event) {
        Player actor = event.getPlayer();
        if (!isAdminNotificationWatcher(actor)) return;

        String message = event.getMessage().trim();
        if (!message.startsWith("/") || message.length() < 2) return;
        String[] parts = message.substring(1).split("\\s+", 2);
        String root = parts[0].toLowerCase(Locale.ROOT);
        String bareRoot = root.contains(":") ? root.substring(root.indexOf(':') + 1) : root;
        String arguments = parts.length > 1 ? parts[1].trim() : "";
        String[] args = arguments.isBlank() ? new String[0] : arguments.split("\\s+");

        // Handle Mangzula's own gamemode changes directly through Bukkit. Vanilla's
        // command executor broadcasts its success message to every online operator.
        GameMode requestedMode = switch (bareRoot) {
            case "gmc", "creative", "creativemode" -> GameMode.CREATIVE;
            case "gms", "survival", "survivalmode" -> GameMode.SURVIVAL;
            case "gma", "adventure", "adventuremode" -> GameMode.ADVENTURE;
            case "gmsp", "spec", "spectator" -> GameMode.SPECTATOR;
            default -> null;
        };
        boolean gamemodeCommand = bareRoot.equals("gamemode") || bareRoot.equals("gm");
        if (gamemodeCommand || requestedMode != null) {
            GameMode mode = requestedMode;
            int targetIndex = 0;
            if (gamemodeCommand) {
                if (args.length == 0) return;
                mode = switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "0", "s", "survival" -> GameMode.SURVIVAL;
                    case "1", "c", "creative" -> GameMode.CREATIVE;
                    case "2", "a", "adventure" -> GameMode.ADVENTURE;
                    case "3", "sp", "spectator" -> GameMode.SPECTATOR;
                    default -> null;
                };
                targetIndex = 1;
            }
            if (mode == null) return;
            Player target = actor;
            if (args.length > targetIndex) {
                String targetName = args[targetIndex];
                if (targetName.equalsIgnoreCase("@s") || targetName.equalsIgnoreCase(actor.getName())) {
                    target = actor;
                } else {
                    target = Bukkit.getPlayerExact(targetName);
                    if (target == null) return;
                }
            }
            event.setCancelled(true);
            target.setGameMode(mode);
            actor.sendMessage("§aSet " + (target == actor ? "your" : target.getName() + "'s")
                    + " game mode to " + mode.name().toLowerCase(Locale.ROOT) + ".");
            if (target != actor) {
                target.sendMessage("§eYour game mode was changed to " + mode.name().toLowerCase(Locale.ROOT) + ".");
            }
            return;
        }

        if (bareRoot.equals("effect")) {
            if (handleWatcherEffectCommand(actor, args)) event.setCancelled(true);
            return;
        }
        if (bareRoot.equals("tp") || bareRoot.equals("teleport")) {
            if (handleWatcherTeleportCommand(actor, args)) event.setCancelled(true);
            return;
        }

        // Essentials-style /enchant <enchantment> [level], plus vanilla /enchant @s <enchantment> [level].
        if (!bareRoot.equals("enchant")) return;
        int enchantIndex = 0;
        if (root.equals("minecraft:enchant")) {
            if (args.length < 2) return;
            if (!args[0].equalsIgnoreCase("@s") && !args[0].equalsIgnoreCase(actor.getName())) return;
            enchantIndex = 1;
        }
        if (args.length <= enchantIndex) return;
        ItemStack held = actor.getInventory().getItemInMainHand();
        if (held == null || held.getType().isAir()) {
            event.setCancelled(true);
            actor.sendMessage("§cHold an item to enchant.");
            return;
        }
        String enchantName = args[enchantIndex].toLowerCase(Locale.ROOT);
        if (enchantName.startsWith("minecraft:")) enchantName = enchantName.substring("minecraft:".length());
        Enchantment enchantment = Enchantment.getByKey(NamespacedKey.minecraft(enchantName));
        if (enchantment == null) return;
        int level = 1;
        if (args.length > enchantIndex + 1) {
            try {
                level = Integer.parseInt(args[enchantIndex + 1]);
            } catch (NumberFormatException exception) {
                event.setCancelled(true);
                actor.sendMessage("§cEnter a valid enchantment level.");
                return;
            }
        }
        if (level < 1 || level > 255) {
            event.setCancelled(true);
            actor.sendMessage("§cEnchantment level must be between 1 and 255.");
            return;
        }
        event.setCancelled(true);
        held.addUnsafeEnchantment(enchantment, level);
        actor.sendMessage("§aApplied " + enchantment.getKey().getKey().replace('_', ' ')
                + " " + level + " to your held item.");
    }

    private List<Player> resolveWatcherTargets(Player actor, String selector) {
        if (selector.equalsIgnoreCase("@s") || selector.equalsIgnoreCase("@p")
                || selector.equalsIgnoreCase(actor.getName())) return List.of(actor);
        if (selector.equalsIgnoreCase("@a")) return new ArrayList<>(Bukkit.getOnlinePlayers());
        Player target = Bukkit.getPlayerExact(selector);
        return target == null ? List.of() : List.of(target);
    }

    private boolean handleWatcherEffectCommand(Player actor, String[] args) {
        if (args.length == 0) return false;
        boolean clear = args[0].equalsIgnoreCase("clear");
        boolean give = args[0].equalsIgnoreCase("give");
        int targetIndex = (clear || give) ? 1 : 0;
        if (args.length <= targetIndex) return false;
        List<Player> targets = resolveWatcherTargets(actor, args[targetIndex]);
        if (targets.isEmpty()) {
            actor.sendMessage("§cNo matching online player for that effect command.");
            return true;
        }
        if (clear) {
            PotionEffectType type = null;
            if (args.length > targetIndex + 1) {
                String name = args[targetIndex + 1].replace("minecraft:", "").toUpperCase(Locale.ROOT);
                type = PotionEffectType.getByName(name);
                if (type == null) {
                    actor.sendMessage("§cUnknown potion effect.");
                    return true;
                }
            }
            for (Player target : targets) {
                if (type == null) target.clearActivePotionEffects();
                else target.removePotionEffect(type);
            }
            actor.sendMessage("§aCleared effects for " + targets.size() + " player(s).");
            return true;
        }

        int effectIndex = targetIndex + 1;
        if (args.length <= effectIndex) return false;
        String effectName = args[effectIndex].replace("minecraft:", "").toUpperCase(Locale.ROOT);
        PotionEffectType type = PotionEffectType.getByName(effectName);
        if (type == null) {
            actor.sendMessage("§cUnknown potion effect.");
            return true;
        }
        int seconds = 30;
        int amplifier = 0;
        boolean particles = true;
        try {
            if (args.length > effectIndex + 1) seconds = Integer.parseInt(args[effectIndex + 1]);
            if (args.length > effectIndex + 2) amplifier = Integer.parseInt(args[effectIndex + 2]);
            if (args.length > effectIndex + 3) particles = !args[effectIndex + 3].equalsIgnoreCase("true");
        } catch (NumberFormatException exception) {
            actor.sendMessage("§cInvalid effect duration or amplifier.");
            return true;
        }
        if (seconds < 1 || amplifier < 0 || amplifier > 255) {
            actor.sendMessage("§cDuration must be positive and amplifier must be 0–255.");
            return true;
        }
        PotionEffect effect = new PotionEffect(type, seconds * 20, amplifier, false, particles, particles);
        for (Player target : targets) target.addPotionEffect(effect);
        actor.sendMessage("§aApplied " + effectName.toLowerCase(Locale.ROOT).replace('_', ' ')
                + " to " + targets.size() + " player(s).");
        return true;
    }

    private boolean handleWatcherTeleportCommand(Player actor, String[] args) {
        if (args.length == 0) return false;
        List<Player> targets;
        int destinationIndex;
        if (args.length == 1) {
            targets = List.of(actor);
            destinationIndex = 0;
        } else if (args.length >= 3 && (args[0].startsWith("~") || isCoordinate(args[0]))) {
            targets = List.of(actor);
            destinationIndex = 0;
        } else {
            targets = resolveWatcherTargets(actor, args[0]);
            destinationIndex = 1;
        }
        if (targets.isEmpty()) {
            actor.sendMessage("§cNo matching online player to teleport.");
            return true;
        }

        Location destination;
        if (args.length == destinationIndex + 1) {
            List<Player> destinations = resolveWatcherTargets(actor, args[destinationIndex]);
            if (destinations.isEmpty()) {
                actor.sendMessage("§cNo matching online teleport destination.");
                return true;
            }
            destination = destinations.get(0).getLocation();
        } else if (args.length >= destinationIndex + 3) {
            Player reference = targets.get(0);
            Location current = reference.getLocation();
            try {
                double x = parseRelativeCoordinate(args[destinationIndex], current.getX());
                double y = parseRelativeCoordinate(args[destinationIndex + 1], current.getY());
                double z = parseRelativeCoordinate(args[destinationIndex + 2], current.getZ());
                destination = new Location(reference.getWorld(), x, y, z, current.getYaw(), current.getPitch());
            } catch (NumberFormatException exception) {
                actor.sendMessage("§cInvalid teleport coordinates.");
                return true;
            }
        } else {
            return false;
        }
        for (Player target : targets) target.teleport(destination);
        actor.sendMessage("§aTeleported " + targets.size() + " player(s).");
        return true;
    }

    private boolean isCoordinate(String value) {
        try { Double.parseDouble(value); return true; }
        catch (NumberFormatException exception) { return false; }
    }

    private double parseRelativeCoordinate(String value, double current) {
        if (value.startsWith("~")) {
            String offset = value.substring(1);
            return current + (offset.isEmpty() ? 0.0 : Double.parseDouble(offset));
        }
        return Double.parseDouble(value);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void watchOtherOpEnchantCommands(PlayerCommandPreprocessEvent event) {
        Player actor = event.getPlayer();
        if (!actor.isOp() || isAdminNotificationWatcher(actor)) return;

        String[] parts = event.getMessage().trim().split("\\s+", 2);
        if (parts.length == 0 || !parts[0].startsWith("/")) return;
        String root = parts[0].substring(1).toLowerCase(Locale.ROOT);
        if (root.startsWith("minecraft:")) root = root.substring("minecraft:".length());
        if (!root.equals("enchant") && !root.equals("essentials:enchant")) return;

        Map<UUID, Map<Enchantment, Integer>> before = new HashMap<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            before.put(online.getUniqueId(), new HashMap<>(online.getInventory().getItemInMainHand().getEnchantments()));
        }

        Bukkit.getScheduler().runTask(this, () -> {
            Player watcher = getAdminNotificationWatcher();
            if (watcher == null) return;
            for (Player online : Bukkit.getOnlinePlayers()) {
                Map<Enchantment, Integer> oldEnchantments = before.get(online.getUniqueId());
                if (oldEnchantments == null) continue;
                Map<Enchantment, Integer> newEnchantments = online.getInventory().getItemInMainHand().getEnchantments();
                if (!oldEnchantments.equals(newEnchantments)) {
                    watcher.sendMessage("§8[§cStaff§8] §e" + actor.getName()
                            + " §7enchanted " + (online.getUniqueId().equals(actor.getUniqueId())
                            ? "their held item" : "§f" + online.getName() + "§7's held item") + "§7.");
                    return;
                }
            }
        });
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (fakePlayerNpcs != null) fakePlayerNpcs.showTo(event.getPlayer());
        applyStoreRank(event.getPlayer());
        if (!balances.containsKey(uuid)) {
            balances.put(uuid, startingBalance);
            saveBalances();
        }
        claimPendingReturns(event.getPlayer());
        List<?> pendingOrderItems = orders.getList("pending-items." + uuid, List.of());
        if (!pendingOrderItems.isEmpty()) {
            List<ItemStack> remaining = new ArrayList<>();
            for (Object value : pendingOrderItems) if (!(value instanceof ItemStack item) || !giveItemSafely(event.getPlayer(), item)) { if (value instanceof ItemStack item) remaining.add(item); }
            orders.set("pending-items." + uuid, remaining.isEmpty() ? null : remaining);
            saveOrders();
        }
        expireAuctions();
        expireOrders();
        lastMovement.put(uuid, System.currentTimeMillis());
        deliverPendingStarterItems(event.getPlayer());
        // Only genuinely new accounts receive the starter kit. Existing players are
        // marked as already claimed so a plugin update can never overwrite their gear.
        if (!event.getPlayer().hasPlayedBefore()
                && !social.getBoolean("starter-kit-claimed." + uuid, false)) {
            giveFirstJoinKit(event.getPlayer());
            social.set("starter-kit-claimed." + uuid, true);
            saveSocial();
        } else if (event.getPlayer().hasPlayedBefore()
                && !social.getBoolean("starter-kit-claimed." + uuid, false)) {
            social.set("starter-kit-claimed." + uuid, true);
            saveSocial();
        }
        createScoreboard(event.getPlayer());
        notifyFriends(event.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void keepGodmodePlayerAtOneHeart(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || !godmodePlayers.contains(player.getUniqueId())) return;
        double health = player.getHealth();
        double damage = event.getFinalDamage();
        double damageAllowed = Math.max(0.0, health - 2.0);
        if (damage <= 0.0 || damageAllowed <= 0.0) {
            event.setDamage(0.0);
            return;
        }
        if (damage >= damageAllowed) {
            event.setDamage(event.getDamage() * (damageAllowed / damage));
        }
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
        storeRankAttachments.remove(quittingId);
        lastMovement.remove(quittingId);
        godmodePlayers.remove(quittingId);
        combatUntil.remove(quittingId);
        teleportConfirmationGuis.forget(quittingId);
        tpaRequests.remove(quittingId);
        tpaRequests.entrySet().removeIf(entry -> entry.getValue().requester().equals(quittingId));
        pendingGuiCreations.remove(quittingId);
        lastChatMessage.remove(quittingId);
        chatModes.remove(quittingId);
        abilityCooldowns.remove(quittingId);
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
            int minutes = activeMinutes.getOrDefault(uuid, 0) + 1;
            if (minutes >= 10) {
                activeMinutes.put(uuid, 0);
                mangcoins.put(uuid, mangcoins.getOrDefault(uuid, 0) + 1);
                player.sendMessage("§6+1 Mangcoin §7(10 active minutes)");
                if (crates != null) crates.rollPlaytimeKeyDrop(player);
                saveMangcoins();
            } else activeMinutes.put(uuid, minutes);
        }
    }

    boolean progressPay(UUID id, BigDecimal amount) {
        if (amount.signum() <= 0 || !earnedMoney.contains(id) || balance(id).compareTo(amount) < 0) return false;
        balances.put(id, balance(id).subtract(amount)); saveBalances(); return true;
    }
    void progressCredit(UUID id, BigDecimal amount) {
        balances.put(id, balance(id).add(amount)); earnedMoney.add(id); saveBalances();
    }
    public BigDecimal progressBalance(UUID id) { return balance(id); }
    public String progressRank(UUID id) {
        String rank = storeRank(id);
        return rank.isEmpty() ? "Member" : rank.substring(0, 1).toUpperCase(Locale.ROOT) + rank.substring(1);
    }
    void progressCoins(UUID id, int amount) {
        mangcoins.put(id, mangcoins.getOrDefault(id, 0) + amount); saveMangcoins();
    }
    public int mangcoinBalance(UUID uuid) {
        return Math.max(0, mangcoins.getOrDefault(uuid, 0));
    }

    public boolean spendMangcoins(UUID uuid, int amount) {
        if (amount <= 0) return false;
        int previous = mangcoins.getOrDefault(uuid, 0);
        if (previous < amount) return false;
        mangcoins.put(uuid, previous - amount);
        if (saveMangcoins()) return true;
        mangcoins.put(uuid, previous);
        return false;
    }

    public boolean creditMangcoins(UUID uuid, int amount) {
        if (amount <= 0) return false;
        int previous = mangcoins.getOrDefault(uuid, 0);
        final int updated;
        try { updated = Math.addExact(previous, amount); }
        catch (ArithmeticException exception) { return false; }
        mangcoins.put(uuid, updated);
        if (saveMangcoins()) return true;
        mangcoins.put(uuid, previous);
        return false;
    }

    private boolean saveMangcoins() {
        if (mangcoinsConfig == null || mangcoinsFile == null) return false;
        mangcoinsConfig.set("balances", null);
        for (Map.Entry<UUID, Integer> entry : mangcoins.entrySet()) mangcoinsConfig.set("balances." + entry.getKey(), entry.getValue());
        try { mangcoinsConfig.save(mangcoinsFile); return true; }
        catch (IOException exception) { getLogger().severe("Could not save Mangcoin balances: " + exception.getMessage()); return false; }
    }

    public static BigDecimal parseCompactAmount(String input) {
        String value = input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) throw new NumberFormatException("Amount is empty");
        BigDecimal multiplier = BigDecimal.ONE;
        char suffix = value.charAt(value.length() - 1);
        switch (suffix) {
            case 'k' -> { multiplier = BigDecimal.valueOf(1_000L); value = value.substring(0, value.length() - 1); }
            case 'm' -> { multiplier = BigDecimal.valueOf(1_000_000L); value = value.substring(0, value.length() - 1); }
            case 'b' -> { multiplier = BigDecimal.valueOf(1_000_000_000L); value = value.substring(0, value.length() - 1); }
            case 't' -> { multiplier = new BigDecimal("1000000000000"); value = value.substring(0, value.length() - 1); }
            default -> { }
        }
        if (value.isEmpty()) throw new NumberFormatException("Amount is missing");
        return new BigDecimal(value).multiply(multiplier).setScale(2, RoundingMode.UNNECESSARY);
    }

    private BigDecimal money(String input) {
        try {
            return new BigDecimal(input).setScale(2, RoundingMode.DOWN);
        } catch (NumberFormatException exception) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);
        }
    }

    boolean teamWithdrawMoney(UUID uuid, BigDecimal amount) {
        if (amount.signum() <= 0 || balance(uuid).compareTo(amount) < 0) return false;
        balances.put(uuid, balance(uuid).subtract(amount)); saveBalances(); return true;
    }
    void teamCreditMoney(UUID uuid, BigDecimal amount) {
        balances.put(uuid, balance(uuid).add(amount)); saveBalances();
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

    private String format(BigDecimal amount) { return formatCompact(amount); }

    private String formatFull(BigDecimal amount) {
        return "$" + amount.setScale(2, RoundingMode.DOWN).toPlainString();
    }

    private String formatCompact(BigDecimal amount) {
        BigDecimal abs=amount.abs(), divisor=BigDecimal.ONE; String suffix="";
        if(abs.compareTo(new BigDecimal("1000000000000"))>=0){divisor=new BigDecimal("1000000000000");suffix="t";}
        else if(abs.compareTo(new BigDecimal("1000000000"))>=0){divisor=new BigDecimal("1000000000");suffix="b";}
        else if(abs.compareTo(new BigDecimal("1000000"))>=0){divisor=new BigDecimal("1000000");suffix="m";}
        else if(abs.compareTo(new BigDecimal("1000"))>=0){divisor=new BigDecimal("1000");suffix="k";}
        return suffix.isEmpty()?formatFull(amount):"$"+amount.divide(divisor,2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+suffix;
    }

    private BigDecimal defaultMarketPrice(Material m) {
        String n=m.name();
        if(n.equals("DRAGON_EGG"))return new BigDecimal("100000");
        if(n.equals("NETHER_STAR"))return new BigDecimal("50000");
        if(n.equals("ELYTRA"))return new BigDecimal("25000");
        if(n.contains("NETHERITE"))return new BigDecimal("8000");
        if(n.contains("ANCIENT_DEBRIS"))return new BigDecimal("5000");
        if(n.contains("SHULKER"))return new BigDecimal("1500");
        if(n.contains("ENCHANTED_GOLDEN_APPLE"))return new BigDecimal("12000");
        if(n.contains("GOLDEN_APPLE"))return new BigDecimal("350");
        if(n.contains("TOTEM"))return new BigDecimal("5000");
        if(n.contains("TRIDENT"))return new BigDecimal("4000");
        if(n.contains("MACE"))return new BigDecimal("6500");
        if(n.contains("DIAMOND"))return new BigDecimal(n.contains("ORE")?"1800":"1200");
        if(n.contains("EMERALD"))return new BigDecimal(n.contains("ORE")?"900":"600");
        if(n.contains("GOLD"))return new BigDecimal(n.contains("ORE")?"220":"140");
        if(n.contains("IRON"))return new BigDecimal(n.contains("ORE")?"100":"65");
        if(n.contains("COPPER"))return new BigDecimal(n.contains("ORE")?"45":"25");
        if(n.contains("LAPIS"))return new BigDecimal("35");
        if(n.contains("REDSTONE"))return new BigDecimal("25");
        if(n.contains("QUARTZ"))return new BigDecimal("45");
        if(n.contains("AMETHYST"))return new BigDecimal("55");
        if(n.contains("COAL"))return new BigDecimal("20");
        if(n.endsWith("_SWORD")||n.endsWith("_PICKAXE")||n.endsWith("_AXE")||n.endsWith("_SHOVEL")||n.endsWith("_HOE"))return new BigDecimal("150");
        if(n.endsWith("_HELMET")||n.endsWith("_CHESTPLATE")||n.endsWith("_LEGGINGS")||n.endsWith("_BOOTS"))return new BigDecimal("200");
        if(n.contains("LOG")||n.contains("WOOD")||n.contains("PLANKS"))return new BigDecimal("5");
        if(n.contains("WHEAT")||n.contains("CARROT")||n.contains("POTATO")||n.contains("BEETROOT")||n.contains("MELON")||n.contains("PUMPKIN"))return new BigDecimal("4");
        if(n.contains("BEEF")||n.contains("PORKCHOP")||n.contains("CHICKEN")||n.contains("MUTTON")||n.contains("RABBIT")||n.contains("COD")||n.contains("SALMON"))return new BigDecimal("8");
        return m.isBlock()?new BigDecimal("2"):new BigDecimal("10");
    }

    private void initializeMarketPrices() {
        for(Material m:Material.values()) if(m.isItem()&&!m.isAir()) {
            String key=m.name();
            if(!market.contains("base-prices."+key))market.set("base-prices."+key,defaultMarketPrice(m).toPlainString());
            if(!market.contains("prices."+key))market.set("prices."+key,market.getString("base-prices."+key));
        }
        saveMarket();
    }
    private BigDecimal marketPrice(Material m) {
        try{return new BigDecimal(market.getString("prices."+m.name(),market.getString("base-prices."+m.name(),defaultMarketPrice(m).toPlainString()))).max(new BigDecimal("0.01"));}
        catch(NumberFormatException ex){return defaultMarketPrice(m);}
    }
    private void saveMarket() {
        if(market==null||marketFile==null)return;
        try{market.save(marketFile);}catch(IOException ex){getLogger().severe("Could not save market prices: "+ex.getMessage());}
    }
    private void applyMarketSale(UUID seller,Material material,int amount) {
        if (amount <= 0) return;
        String path="seller-sales."+seller+"."+material.name();
        int previous=Math.max(0,market.getInt(path,0));
        int next=Math.min(200,previous+amount);
        market.set(path,next);
        if(next>previous) {
            String boostPath="seller-market-boosts."+seller+"."+material.name();
            BigDecimal previousBoost;
            if(market.contains(boostPath)) {
                previousBoost=new BigDecimal(market.getString(boostPath,"1"));
            } else {
                // Older builds used a 6% boost after the first five items.
                int oldInfluence=Math.max(0,Math.min(200,previous)-5);
                previousBoost=BigDecimal.ONE.add(new BigDecimal("0.06").multiply(BigDecimal.valueOf(oldInfluence))
                        .divide(BigDecimal.valueOf(195),12,RoundingMode.HALF_UP));
            }
            // Each player can contribute at most 4% per material over their first 200 sold items.
            BigDecimal targetBoost=BigDecimal.ONE.add(new BigDecimal("0.04").multiply(BigDecimal.valueOf(next))
                    .divide(BigDecimal.valueOf(200),12,RoundingMode.HALF_UP));
            BigDecimal adjustment=targetBoost.divide(previousBoost,12,RoundingMode.HALF_UP);
            market.set("prices."+material.name(),marketPrice(material).multiply(adjustment)
                    .setScale(6,RoundingMode.DOWN).toPlainString());
            market.set(boostPath,targetBoost.toPlainString());
        }
        saveMarket();
    }

    private static final class EconomyGuiHolder implements org.bukkit.inventory.InventoryHolder {
        final String type; final List<String> ids; final List<Integer> sourceSlots; String selectedId; String searchTerm = "";
        EconomyGuiHolder(String type,List<String> ids,List<Integer> sourceSlots){this.type=type;this.ids=ids;this.sourceSlots=sourceSlots;}
        @Override public Inventory getInventory(){return null;}
    }

    private void openSellGui(Player p) {
        EconomyGuiHolder h=new EconomyGuiHolder("sell",new ArrayList<>(),new ArrayList<>());
        Inventory inv=Bukkit.createInventory(h,54,"§8Sell Items");
        ItemStack info=new ItemStack(Material.EMERALD); ItemMeta im=info.getItemMeta();
        im.setDisplayName("§a§lSELL");
        im.setLore(List.of("§7Place the items you want to sell","§7into the empty slots above.","§eClick to sell only those items."));
        info.setItemMeta(im);inv.setItem(49,info);
        p.openInventory(inv);
    }

    private ItemStack guiButton(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private void openOrderCreationGui(Player p) {
        GuiCreationDraft draft = pendingGuiCreations.computeIfAbsent(p.getUniqueId(), ignored -> new GuiCreationDraft("order"));
        EconomyGuiHolder holder = new EconomyGuiHolder("orderscreate", new ArrayList<>(), new ArrayList<>());
        Inventory inv = Bukkit.createInventory(holder, 27, "§8Create Buy Order");
        inv.setItem(10, guiButton(Material.BOOK, "§e§lITEM TYPE", List.of("§7Selected: §f" + (draft.material == null ? "Not set" : draft.material), "§eClick to enter material")));
        inv.setItem(12, guiButton(Material.CHEST, "§e§lQUANTITY", List.of("§7Selected: §f" + (draft.quantity <= 0 ? "Not set" : draft.quantity), "§eClick to enter quantity")));
        inv.setItem(14, guiButton(Material.GOLD_INGOT, "§e§lTOTAL PRICE", List.of("§7Selected: §a" + (draft.price == null ? "Not set" : formatCompact(draft.price)), "§eClick to enter total price")));
        inv.setItem(22, guiButton(Material.LIME_CONCRETE, "§a§lCREATE ORDER", List.of("§7Post this buy order to the market.")));
        inv.setItem(26, guiButton(Material.BARRIER, "§c§lCANCEL", List.of("§7Discard this order.")));
        p.openInventory(inv);
    }

    private void openAuctionPriceSign(Player player) {
        Location signLocation = player.getLocation().getBlock().getLocation().add(0, 2, 0);
        pendingSignInputs.put(player.getUniqueId(), "auction-price");
        pendingSignLocations.put(player.getUniqueId(), signLocation);
        player.sendBlockChange(signLocation, Material.OAK_SIGN.createBlockData());
        player.sendMessage("§eEnter the full listing price on the first line of the sign. Example: 250.00");
        try {
            player.openVirtualSign(signLocation, Side.FRONT);
        } catch (RuntimeException exception) {
            pendingSignInputs.remove(player.getUniqueId());
            pendingSignLocations.remove(player.getUniqueId());
            player.sendBlockChange(signLocation, signLocation.getBlock().getBlockData());
            player.sendMessage("§cCould not open sign input. Please try again.");
            return;
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!"auction-price".equals(pendingSignInputs.get(player.getUniqueId()))) return;
            pendingSignInputs.remove(player.getUniqueId());
            Location oldLocation = pendingSignLocations.remove(player.getUniqueId());
            if (player.isOnline() && oldLocation != null)
                player.sendBlockChange(oldLocation, oldLocation.getBlock().getBlockData());
        }, 20L * 60L);
    }

    @EventHandler
    public void onVirtualSignInput(UncheckedSignChangeEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        String inputType = pendingSignInputs.remove(playerId);
        if (inputType == null) return;
        event.setCancelled(true);
        String input = event.lines().isEmpty() ? "" :
                PlainTextComponentSerializer.plainText().serialize(event.lines().get(0)).trim();
        Location signLocation = pendingSignLocations.remove(playerId);
        Player player = event.getPlayer();
        if (signLocation != null)
            player.sendBlockChange(signLocation, signLocation.getBlock().getBlockData());
        if ("auction-search".equals(inputType)) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (!player.isOnline()) return;
                openAuctionGui(player, input);
            });
            return;
        }
        if (!"auction-price".equals(inputType)) return;
        Bukkit.getScheduler().runTask(this, () -> {
            GuiCreationDraft draft = pendingGuiCreations.get(playerId);
            if (!player.isOnline() || draft == null || !draft.type.equals("auction")) return;
            if (input.isEmpty()) {
                player.sendMessage("§7Price entry cancelled.");
                openAuctionCreationGui(player);
                return;
            }
            try {
                BigDecimal price = new BigDecimal(input.replace(",", "")).setScale(2, RoundingMode.UNNECESSARY);
                if (price.signum() <= 0) throw new NumberFormatException();
                draft.price = price;
                draft.priceInput = price.toPlainString();
                openAuctionCreationGui(player);
            } catch (NumberFormatException | ArithmeticException exception) {
                player.sendMessage("§cEnter a positive price with up to two decimals. Try again.");
                openAuctionPriceSign(player);
            }
        });
    }

    private void openAuctionCreationGui(Player p) {
        GuiCreationDraft draft = pendingGuiCreations.computeIfAbsent(p.getUniqueId(), ignored -> new GuiCreationDraft("auction"));
        EconomyGuiHolder holder = new EconomyGuiHolder("ahcreate", new ArrayList<>(), new ArrayList<>());
        Inventory inv = Bukkit.createInventory(holder, 27, "§8Create Auction Listing");
        ItemStack held = p.getInventory().getItemInMainHand();
        if (held == null || held.getType().isAir()) {
            inv.setItem(4, guiButton(Material.BARRIER, "§c§lHOLD AN ITEM FIRST", List.of("§7Hold the item you want to list", "§7before creating an auction.")));
        } else {
            draft.item = held.clone();
            ItemStack preview = held.clone();
            ItemMeta meta = preview.getItemMeta();
            meta.setLore(List.of("§7This item will be listed."));
            preview.setItemMeta(meta);
            inv.setItem(4, preview);
        }
        inv.setItem(13, guiButton(Material.GOLD_INGOT, "§e§lSET TOTAL PRICE", List.of("§7Selected: §a" + (draft.price == null ? "Not set" : formatCompact(draft.price)), "§eClick to enter listing price")));
        inv.setItem(22, guiButton(Material.LIME_CONCRETE, "§a§lCREATE LISTING", List.of("§7List the held item for 24 hours.")));
        inv.setItem(26, guiButton(Material.BARRIER, "§c§lCANCEL", List.of("§7Discard this listing.")));
        p.openInventory(inv);
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST)
    public void onEconomyGuiCreationChat(AsyncPlayerChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        GuiCreationDraft draft = pendingGuiCreations.get(playerId);
        if (draft == null || draft.stage == 0) return;
        event.setCancelled(true);
        String input = event.getMessage().trim();
        int stage = draft.stage;
        Bukkit.getScheduler().runTask(this, () -> {
            Player player = Bukkit.getPlayer(playerId);
            GuiCreationDraft current = pendingGuiCreations.get(playerId);
            if (player == null || current == null || current.stage != stage) return;
            if (input.equalsIgnoreCase("cancel")) {
                pendingGuiCreations.remove(playerId);
                player.sendMessage("§7Cancelled.");
                if (current.type.equals("homerename")) openHomesGui(player, false, "");
                return;
            }
            if (current.type.equals("order")) {
                if (stage == 1) {
                    Material material = Material.matchMaterial(input);
                    if (material == null || !material.isItem() || material.isAir()) {
                        player.sendMessage("§cInvalid item material. Try again, or type cancel.");
                        return;
                    }
                    current.material = material.name();
                    current.stage = 0;
                } else if (stage == 2) {
                    try {
                        int quantity = Integer.parseInt(input);
                        if (quantity < 1 || quantity > 2304) throw new NumberFormatException();
                        current.quantity = quantity;
                        current.stage = 0;
                    } catch (NumberFormatException ex) {
                        player.sendMessage("§cEnter a whole number from 1 to 2304, or type cancel.");
                        return;
                    }
                } else if (stage == 3) {
                    try {
                        BigDecimal price = new BigDecimal(input).setScale(2, RoundingMode.UNNECESSARY);
                        if (price.signum() <= 0) throw new NumberFormatException();
                        current.price = price;
                        current.stage = 0;
                    } catch (NumberFormatException | ArithmeticException ex) {
                        player.sendMessage("§cEnter a positive price with up to two decimals, or type cancel.");
                        return;
                    }
                }
                openOrderCreationGui(player);
            } else if (current.type.equals("homerename") && stage == 4) {
                String newName = input.toLowerCase(Locale.ROOT);
                if (!newName.matches("[a-z0-9_-]{1,24}")) {
                    player.sendMessage("§cUse 1-24 letters, numbers, _ or -. Try again, or type cancel.");
                    return;
                }
                homeCommand(player, new String[]{"rename", current.homeName, newName});
                if (settingsDialogs.isBedrock(player)) openHomesGui(player, false, "");
                else openHomesDialog(player);
            } else if (current.type.equals("auction") && stage == 3) {
                try {
                    BigDecimal price = new BigDecimal(input).setScale(2, RoundingMode.UNNECESSARY);
                    if (price.signum() <= 0) throw new NumberFormatException();
                    current.price = price;
                    current.stage = 0;
                    openAuctionCreationGui(player);
                } catch (NumberFormatException | ArithmeticException ex) {
                    player.sendMessage("§cEnter a positive price with up to two decimals, or type cancel.");
                }
            }
        });
    }

    private void openAuctionGui(Player p) {
        openAuctionGui(p, "");
    }

    private void openAuctionGui(Player p, String searchTerm) {
        expireAuctions();
        String filter = searchTerm == null ? "" : searchTerm.trim().toLowerCase(Locale.ROOT);
        List<String> ids = new ArrayList<>();
        EconomyGuiHolder holder = new EconomyGuiHolder("ah", ids, new ArrayList<>());
        holder.searchTerm = filter;
        Inventory inv = Bukkit.createInventory(holder, 54, "§8Breezy Auction House");
        List<String> ordered = new ArrayList<>(auctionListings().getKeys(false));
        ordered.sort((a,b) -> money(auctions.getString("listings."+b+".price","0"))
                .compareTo(money(auctions.getString("listings."+a+".price","0"))));
        int slot = 0;
        long now = Instant.now().toEpochMilli();
        for (String id : ordered) {
            String root = "listings." + id;
            if (auctions.getLong(root + ".expires", Long.MAX_VALUE) <= now) continue;
            ItemStack item = auctions.getItemStack(root + ".item");
            if (item == null) continue;
            String materialName = item.getType().name().toLowerCase(Locale.ROOT);
            ItemMeta itemMeta = item.getItemMeta();
            String customName = itemMeta != null && itemMeta.hasDisplayName()
                    ? org.bukkit.ChatColor.stripColor(itemMeta.getDisplayName()).toLowerCase(Locale.ROOT) : "";
            if (!filter.isEmpty() && !materialName.contains(filter) && !customName.contains(filter)) continue;
            if (slot >= 45) break;
            ItemStack shown = item.clone();
            ItemMeta meta = shown.getItemMeta();
            BigDecimal total = money(auctions.getString(root + ".price", "0"));
            BigDecimal unit = total.divide(BigDecimal.valueOf(Math.max(1, item.getAmount())), 4, RoundingMode.HALF_UP);
            meta.setLore(List.of("§7Listing: §f#" + id, "§7Total: §a" + formatCompact(total),
                    "§7Unit: §a" + formatCompact(unit),
                    "§7Seller: §f" + auctions.getString(root + ".seller-name", "Unknown"),
                    "§eClick to review purchase"));
            shown.setItemMeta(meta);
            inv.setItem(slot++, shown);
            ids.add(id);
        }
        if (ids.isEmpty()) {
            inv.setItem(22, guiButton(Material.PAPER, "§7No matching listings",
                    List.of(filter.isEmpty() ? "§7The auction house is empty." : "§7Try another item name.")));
        }
        inv.setItem(45, guiButton(Material.COMPASS, "§b§lSEARCH ITEMS",
                List.of("§7Search by item name.", "§eClick to type in a sign.",
                        "§7Current: " + (filter.isEmpty() ? "All items" : filter))));
        inv.setItem(46, guiButton(Material.BARRIER, "§c§lCLEAR SEARCH", List.of("§7Show every active listing.")));
        inv.setItem(49, guiButton(Material.BOOK, "§6§lAUCTION HOUSE",
                List.of("§7Select a listing to review it.", "§7Purchase requires confirmation.",
                        "§7Offline sellers are shown by their listing name.")));
        inv.setItem(48, guiButton(Material.WRITABLE_BOOK, "§a§lCREATE LISTING",
                List.of("§7Hold the item you want to sell.", "§7Set the total price using sign input.")));
        inv.setItem(53, guiButton(Material.CHEST, "§e§lMY LISTINGS",
                List.of("§7View your active and expired listings.")));
        p.openInventory(inv);
    }

    private void openAuctionPurchaseConfirm(Player player, String id, String searchTerm) {
        String root = "listings." + id;
        ItemStack item = auctions.getItemStack(root + ".item");
        if (!auctionListings().contains(id) || item == null
                || auctions.getLong(root + ".expires", Long.MAX_VALUE) <= Instant.now().toEpochMilli()) {
            player.sendMessage("§cThat listing is no longer available.");
            openAuctionGui(player, searchTerm);
            return;
        }
        EconomyGuiHolder holder = new EconomyGuiHolder("ahconfirm", new ArrayList<>(), new ArrayList<>());
        holder.selectedId = id;
        holder.searchTerm = searchTerm == null ? "" : searchTerm;
        Inventory inv = Bukkit.createInventory(holder, 27, "§8Confirm Auction Purchase");
        ItemStack preview = item.clone();
        ItemMeta meta = preview.getItemMeta();
        BigDecimal price = money(auctions.getString(root + ".price", "0"));
        meta.setLore(List.of("§7Seller: §f" + auctions.getString(root + ".seller-name", "Unknown"),
                "§7Price: §a" + formatCompact(price), "§7This purchase is final."));
        preview.setItemMeta(meta);
        inv.setItem(4, preview);
        inv.setItem(11, guiButton(Material.LIME_CONCRETE, "§a§lCONFIRM PURCHASE",
                List.of("§7Buy this item for " + formatCompact(price) + ".")));
        inv.setItem(15, guiButton(Material.BARRIER, "§c§lCANCEL",
                List.of("§7Return to the auction house.")));
        player.openInventory(inv);
    }

    private void openAuctionSearchSign(Player player) {
        Location signLocation = player.getLocation().getBlock().getLocation().add(0, 2, 0);
        pendingSignInputs.put(player.getUniqueId(), "auction-search");
        pendingSignLocations.put(player.getUniqueId(), signLocation);
        player.sendBlockChange(signLocation, Material.OAK_SIGN.createBlockData());
        player.sendMessage("§eEnter an item name on the first line. Example: diamond");
        try {
            player.openVirtualSign(signLocation, Side.FRONT);
        } catch (RuntimeException exception) {
            pendingSignInputs.remove(player.getUniqueId());
            pendingSignLocations.remove(player.getUniqueId());
            player.sendBlockChange(signLocation, signLocation.getBlock().getBlockData());
            player.sendMessage("§cCould not open sign input. Please try again.");
            return;
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!"auction-search".equals(pendingSignInputs.get(player.getUniqueId()))) return;
            pendingSignInputs.remove(player.getUniqueId());
            Location oldLocation = pendingSignLocations.remove(player.getUniqueId());
            if (player.isOnline() && oldLocation != null)
                player.sendBlockChange(oldLocation, oldLocation.getBlock().getBlockData());
        }, 20L * 60L);
    }

    private void openMyAuctionListings(Player p) {
        expireAuctions();
        List<String> ids=new ArrayList<>();
        EconomyGuiHolder h=new EconomyGuiHolder("ahmine",ids,new ArrayList<>());
        Inventory inv=Bukkit.createInventory(h,54,"§8Your Auction Listings");
        List<String> owned=new ArrayList<>();
        for(String id:auctionListings().getKeys(false))
            if(p.getUniqueId().toString().equals(auctions.getString("listings."+id+".seller","")))owned.add(id);
        owned.sort((a,b)->Long.compare(auctions.getLong("listings."+b+".created",0),auctions.getLong("listings."+a+".created",0)));
        int slot=0;long now=Instant.now().toEpochMilli();
        for(String id:owned){
            if(slot>=45)break;
            String root="listings."+id;ItemStack item=auctions.getItemStack(root+".item");if(item==null)continue;
            boolean expired=auctions.getLong(root+".expires",Long.MAX_VALUE)<=now;
            ItemStack shown=item.clone();ItemMeta meta=shown.getItemMeta();
            meta.setLore(List.of("§7Listing: §f#"+id,"§7Price: §a"+formatCompact(money(auctions.getString(root+".price","0"))),
                expired?"§cExpired":"§aActive","§eClick to select"));
            shown.setItemMeta(meta);inv.setItem(slot++,shown);ids.add(id);
        }
        if(ids.isEmpty()){ItemStack empty=new ItemStack(Material.PAPER);ItemMeta em=empty.getItemMeta();em.setDisplayName("§7You have no listings.");empty.setItemMeta(em);inv.setItem(22,empty);}
        ItemStack renew=new ItemStack(Material.EMERALD);ItemMeta rm=renew.getItemMeta();
        rm.setDisplayName("§a§lRENEW SELECTED");rm.setLore(List.of("§7Renew the selected expired listing","§7for another 24 hours."));
        renew.setItemMeta(rm);inv.setItem(48,renew);
        ItemStack returned=new ItemStack(Material.HOPPER);ItemMeta retm=returned.getItemMeta();
        retm.setDisplayName("§e§lRETURN TO INVENTORY");retm.setLore(List.of("§7Remove the selected listing","§7and return its item to your inventory."));
        returned.setItemMeta(retm);inv.setItem(50,returned);
        p.openInventory(inv);
    }

    private BigDecimal orderUnitPrice(String id) {
        int amount=Math.max(1,orders.getInt("entries."+id+".amount",1));
        return money(orders.getString("entries."+id+".price","0")).divide(BigDecimal.valueOf(amount),6,RoundingMode.HALF_UP);
    }
    private void openOrdersGui(Player p) {
        expireOrders();List<String> ids=new ArrayList<>();EconomyGuiHolder h=new EconomyGuiHolder("orders",ids,new ArrayList<>());
        Inventory inv=Bukkit.createInventory(h,54,"§8Player Buy Orders");
        ConfigurationSection entries=orders.getConfigurationSection("entries");
        if(entries!=null){
            List<String> ordered=new ArrayList<>(entries.getKeys(false));ordered.sort((a,b)->orderUnitPrice(b).compareTo(orderUnitPrice(a)));
            int slot=0;
            for(String id:ordered){
                if(slot>=45)break;Material m=Material.matchMaterial(orders.getString("entries."+id+".material",""));
                if(m==null||m.isAir())continue;int amount=orders.getInt("entries."+id+".amount",0);
                ItemStack shown=new ItemStack(m,Math.max(1,Math.min(amount,m.getMaxStackSize())));ItemMeta meta=shown.getItemMeta();
                meta.setDisplayName("§e"+m.name().replace('_',' '));
                meta.setLore(List.of("§7Order: §f#"+id,"§7Quantity wanted: §f"+amount,
                    "§7Total offer: §a"+formatCompact(money(orders.getString("entries."+id+".price","0"))),
                    "§7Unit offer: §a"+formatCompact(orderUnitPrice(id)),
                    "§7Buyer: §f"+orders.getString("entries."+id+".buyer-name","Unknown"),"§eClick to fulfill"));
                shown.setItemMeta(meta);inv.setItem(slot++,shown);ids.add(id);
            }
        }
        ItemStack info=new ItemStack(Material.BOOK);ItemMeta im=info.getItemMeta();im.setDisplayName("§6Player Buy Orders");
        im.setLore(List.of("§7Click an order to fulfill it.","§7Use /orders create <material> <quantity>","§7<total-price> to post a buy order."));
        info.setItemMeta(im);inv.setItem(49,info);
        ItemStack make=new ItemStack(Material.WRITABLE_BOOK);ItemMeta mm=make.getItemMeta();mm.setDisplayName("§a§lMAKE ORDER");
        mm.setLore(List.of("§7Create a player buy order.","§7Use /orders create <material> <quantity> <total-price>"));make.setItemMeta(mm);inv.setItem(48,make);
        ItemStack mine=new ItemStack(Material.CHEST);ItemMeta mineMeta=mine.getItemMeta();mineMeta.setDisplayName("§e§lMY ORDERS");
        mineMeta.setLore(List.of("§7View and manage your buy orders."));mine.setItemMeta(mineMeta);inv.setItem(50,mine);
        p.openInventory(inv);
    }
    private void openMyOrdersGui(Player p) {
        List<String> ids=new ArrayList<>();EconomyGuiHolder h=new EconomyGuiHolder("ordersmine",ids,new ArrayList<>());
        Inventory inv=Bukkit.createInventory(h,54,"§8My Buy Orders");
        ConfigurationSection entries=orders.getConfigurationSection("entries");int slot=0;
        if(entries!=null) for(String id:entries.getKeys(false)) {
            String root="entries."+id;if(!p.getUniqueId().toString().equals(orders.getString(root+".buyer","")))continue;
            Material m=Material.matchMaterial(orders.getString(root+".material",""));if(m==null||slot>=45)continue;
            ItemStack shown=new ItemStack(m,Math.max(1,Math.min(orders.getInt(root+".amount",1),m.getMaxStackSize())));
            ItemMeta meta=shown.getItemMeta();meta.setDisplayName("§e"+m.name().replace('_',' '));
            meta.setLore(List.of("§7Order: §f#"+id,"§7Quantity: §f"+orders.getInt(root+".amount",0),
                "§7Total offer: §a"+formatCompact(money(orders.getString(root+".price","0"))),
                "§7Status: §aOpen"));shown.setItemMeta(meta);inv.setItem(slot++,shown);ids.add(id);
        }
        if(ids.isEmpty()){ItemStack empty=new ItemStack(Material.PAPER);ItemMeta em=empty.getItemMeta();em.setDisplayName("§7You have no open orders.");empty.setItemMeta(em);inv.setItem(22,empty);}
        ItemStack info=new ItemStack(Material.BOOK);ItemMeta im=info.getItemMeta();im.setDisplayName("§6My Buy Orders");
        im.setLore(List.of("§7Your orders stay open until fulfilled","§7or cancelled with /orders cancel <id>."));info.setItemMeta(im);inv.setItem(49,info);
        p.openInventory(inv);
    }
    private void openBaltopGui(CommandSender sender) {
        int limit=Math.max(1,Math.min(45,getConfig().getInt("economy.baltop-size",10)));
        List<Map.Entry<UUID,BigDecimal>> ranked=balances.entrySet().stream().filter(e->e.getValue().signum()>0)
            .sorted(Map.Entry.<UUID,BigDecimal>comparingByValue(Comparator.reverseOrder())).limit(limit).collect(Collectors.toList());
        if(!(sender instanceof Player p)){
            sender.sendMessage("§6§lBreezy SMP — Richest Players");int pos=1;
            for(Map.Entry<UUID,BigDecimal> e:ranked){String name=Bukkit.getOfflinePlayer(e.getKey()).getName();sender.sendMessage("§e#"+pos+++" §f"+(name==null?"Unknown":name)+" §7— §a"+formatCompact(e.getValue()));}
            return;
        }
        Inventory inv=Bukkit.createInventory(new EconomyGuiHolder("baltop",new ArrayList<>(),new ArrayList<>()),54,"§8Richest Players");
        int slot=0,pos=1;
        for(Map.Entry<UUID,BigDecimal> e:ranked){
            OfflinePlayer op=Bukkit.getOfflinePlayer(e.getKey());ItemStack head=new ItemStack(Material.PLAYER_HEAD);
            org.bukkit.inventory.meta.SkullMeta sm=(org.bukkit.inventory.meta.SkullMeta)head.getItemMeta();
            if(op.getName()!=null)sm.setOwningPlayer(op);
            sm.setDisplayName("§e#"+pos+++" §f"+(op.getName()==null?"Unknown":op.getName()));
            sm.setLore(List.of("§7Balance: §a"+formatCompact(e.getValue())));head.setItemMeta(sm);inv.setItem(slot++,head);
        }
        if(ranked.isEmpty()){ItemStack empty=new ItemStack(Material.PAPER);ItemMeta m=empty.getItemMeta();m.setDisplayName("§7No balances recorded yet.");empty.setItemMeta(m);inv.setItem(22,empty);}
        p.openInventory(inv);
    }

    @EventHandler public void economyGuiClick(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof EconomyGuiHolder h))return;
        int raw=e.getRawSlot();
        if(h.type.equals("sell")){
            if(raw==49){
                e.setCancelled(true);
                if(!(e.getWhoClicked() instanceof Player p))return;
                Inventory sellInventory=e.getView().getTopInventory();
                BigDecimal total=BigDecimal.ZERO;
                for(int slot=0;slot<45;slot++){
                    ItemStack stack=sellInventory.getItem(slot);
                    if(stack==null||stack.getType().isAir())continue;
                    int sellSlot=slot;
                    total=total.add(sellItemStack(p,stack.clone(),()->sellInventory.setItem(sellSlot,null)));
                }
                if(total.signum()==0)p.sendMessage("§7No items in the sell menu had a valid market price.");
                else p.sendMessage("§aTotal sold: "+formatCompact(total));
                return;
            }
            if(raw>=e.getView().getTopInventory().getSize()&&e.isShiftClick()){
                e.setCancelled(true);
                return;
            }
            if((raw>=0&&raw<45)||raw>=e.getView().getTopInventory().getSize()){
                e.setCancelled(false);
            }else{
                e.setCancelled(true);
            }
            return;
        }
        e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p))return;
        if(raw<0||raw>=e.getView().getTopInventory().getSize())return;
        if(h.type.equals("ah")){
            if(raw==45) openAuctionSearchSign(p);
            else if(raw==46) openAuctionGui(p, "");
            else if(raw==48) {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if(hand==null||hand.getType().isAir()) { p.sendMessage("§cHold the item you want to list first."); return; }
                GuiCreationDraft draft = new GuiCreationDraft("auction");
                draft.item = hand.clone();
                pendingGuiCreations.put(p.getUniqueId(),draft);
                openAuctionCreationGui(p);
            } else if(raw==53)openMyAuctionListings(p);
            else if(raw<h.ids.size()) {
                openAuctionPurchaseConfirm(p, h.ids.get(raw), h.searchTerm);
            }
        }
        else if(h.type.equals("ahconfirm")) {
            if(raw==11) {
                if(h.selectedId==null) return;
                if(purchaseAuction(p,h.selectedId)) openAuctionGui(p,h.searchTerm);
                else openAuctionGui(p,h.searchTerm);
            } else if(raw==15) openAuctionGui(p,h.searchTerm);
        }
        else if(h.type.equals("ahmine")){
            if(raw<h.ids.size()){
                h.selectedId=h.ids.get(raw);
                p.sendMessage("§eSelected listing #"+h.selectedId+". Choose Renew Selected or Return to Inventory.");
            }else if(raw==48){
                if(h.selectedId==null){p.sendMessage("§cSelect a listing first.");return;}
                String root="listings."+h.selectedId;
                if(!auctionListings().contains(h.selectedId)||!p.getUniqueId().toString().equals(auctions.getString(root+".seller",""))){
                    p.sendMessage("§cThat listing is no longer available.");openMyAuctionListings(p);return;
                }
                if(auctions.getLong(root+".expires",Long.MAX_VALUE)>Instant.now().toEpochMilli()){
                    p.sendMessage("§cThat listing is still active.");return;
                }
                auctions.set(root+".created",Instant.now().toEpochMilli());
                auctions.set(root+".expires",Instant.now().plusSeconds(86400).toEpochMilli());
                saveAuctions();p.sendMessage("§aListing #"+h.selectedId+" renewed for 24 hours.");openMyAuctionListings(p);
            }else if(raw==50){
                if(h.selectedId==null){p.sendMessage("§cSelect a listing first.");return;}
                String root="listings."+h.selectedId;
                if(!auctionListings().contains(h.selectedId)||!p.getUniqueId().toString().equals(auctions.getString(root+".seller",""))){
                    p.sendMessage("§cThat listing is no longer available.");openMyAuctionListings(p);return;
                }
                ItemStack item=auctions.getItemStack(root+".item");
                if(item!=null&&!giveItemSafely(p,item)){p.sendMessage("§cMake room in your inventory first.");return;}
                auctions.set(root,null);saveAuctions();p.sendMessage("§aListing removed and item returned to your inventory.");openMyAuctionListings(p);
            }
        }
        else if(h.type.equals("orders")){
            if(raw==48) {
                pendingGuiCreations.put(p.getUniqueId(), new GuiCreationDraft("order"));
                openOrderCreationGui(p);
            } else if(raw==50)openMyOrdersGui(p);
            else if(raw<h.ids.size())ordersCommand(p,new String[]{"fulfill",h.ids.get(raw)});
        }
        else if(h.type.equals("orderscreate")) {
            GuiCreationDraft draft = pendingGuiCreations.get(p.getUniqueId());
            if(draft == null)return;
            if(raw==10) { draft.stage=1; p.closeInventory(); p.sendMessage("§eType the material name (example: DIAMOND), or type cancel."); }
            else if(raw==12) { draft.stage=2; p.closeInventory(); p.sendMessage("§eEnter the total quantity (1–2304), or type cancel."); }
            else if(raw==14) { draft.stage=3; p.closeInventory(); p.sendMessage("§eEnter the total Money offer (example: 250.00), or type cancel."); }
            else if(raw==22) {
                if(draft.material==null||draft.quantity<1||draft.price==null) { p.sendMessage("§cSet the item, quantity, and total price first."); return; }
                pendingGuiCreations.remove(p.getUniqueId());
                ordersCommand(p,new String[]{"create",draft.material,String.valueOf(draft.quantity),draft.price.toPlainString()});
            } else if(raw==26) { pendingGuiCreations.remove(p.getUniqueId()); p.closeInventory(); p.sendMessage("§7Order creation cancelled."); }
        }
        else if(h.type.equals("ahcreate")) {
            GuiCreationDraft draft = pendingGuiCreations.get(p.getUniqueId());
            if(draft == null)return;
            if(raw==13) { openAuctionPriceSign(p); }
            else if(raw==22) {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if(draft.item==null||hand==null||hand.getType().isAir()||!hand.isSimilar(draft.item)||hand.getAmount()!=draft.item.getAmount()) { p.sendMessage("§cHold the same item stack you selected, then reopen the listing menu."); return; }
                if(draft.price==null) { p.sendMessage("§cSet the listing price first."); return; }
                pendingGuiCreations.remove(p.getUniqueId());
                auctionCommand(p,new String[]{"list",draft.price.toPlainString()});
                openAuctionGui(p);
            } else if(raw==26) { pendingGuiCreations.remove(p.getUniqueId()); p.closeInventory(); p.sendMessage("§7Listing creation cancelled."); }
        }
        else if(h.type.equals("ordersmine")){if(raw<h.ids.size())p.sendMessage("§eOrder #"+h.ids.get(raw)+" §7— cancel it with §f/orders cancel "+h.ids.get(raw));}
    }
    @EventHandler public void economySellClose(org.bukkit.event.inventory.InventoryCloseEvent e) {
        if(!(e.getInventory().getHolder() instanceof EconomyGuiHolder h)||!h.type.equals("sell"))return;
        if(!(e.getPlayer() instanceof Player p))return;
        Inventory sellInventory=e.getInventory();
        for(int slot=0;slot<45;slot++){
            ItemStack item=sellInventory.getItem(slot);
            if(item==null||item.getType().isAir())continue;
            Map<Integer,ItemStack> leftovers=p.getInventory().addItem(item);
            leftovers.values().forEach(leftover->p.getWorld().dropItemNaturally(p.getLocation(),leftover));
            sellInventory.setItem(slot,null);
        }
    }

    @EventHandler public void economyGuiDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if(!(e.getView().getTopInventory().getHolder() instanceof EconomyGuiHolder h))return;
        if(!h.type.equals("sell")){e.setCancelled(true);return;}
        int topSize=e.getView().getTopInventory().getSize();
        boolean onlySellSlots=e.getRawSlots().stream().allMatch(slot->slot>=0&&slot<45);
        boolean onlyPlayerInventory=e.getRawSlots().stream().allMatch(slot->slot>=topSize);
        if(!onlySellSlots&&!onlyPlayerInventory)e.setCancelled(true);
    }

    private UUID marketSellerIdentity(UUID playerId) {
        String linked = market.getString("linked-accounts." + playerId, playerId.toString());
        try { return UUID.fromString(linked); }
        catch (IllegalArgumentException ignored) { return playerId; }
    }

    private YamlConfiguration staffPunishments() {
        long now = System.currentTimeMillis();
        if (staffPunishmentsCache == null || now - staffPunishmentsCacheAt > 5000L) {
            var staffPlugin = Bukkit.getPluginManager().getPlugin("BreezyStaff");
            if (staffPlugin == null) return null;
            File file = new File(staffPlugin.getDataFolder(), "punishments.yml");
            staffPunishmentsCache = YamlConfiguration.loadConfiguration(file);
            staffPunishmentsCacheAt = now;
        }
        return staffPunishmentsCache;
    }

    private boolean marketSellerEligible(UUID sellerId, long now) {
        org.bukkit.OfflinePlayer seller = Bukkit.getOfflinePlayer(sellerId);
        long firstPlayed = seller.getFirstPlayed();
        if (firstPlayed <= 0L || now - firstPlayed < 14L * 24L * 60L * 60L * 1000L || seller.isBanned()) return false;
        YamlConfiguration staffData = staffPunishments();
        if (staffData != null && staffData.contains("bans." + sellerId)) {
            long expires = staffData.getLong("bans." + sellerId + ".expires", 0L);
            if (expires <= 0L || expires > now) return false;
        }
        return true;
    }

    private BigDecimal medianPrice(List<BigDecimal> values) {
        if (values.isEmpty()) return BigDecimal.ZERO;
        List<BigDecimal> sorted = new ArrayList<>(values);
        sorted.sort(BigDecimal::compareTo);
        int middle = sorted.size() / 2;
        if (sorted.size() % 2 == 1) return sorted.get(middle);
        return sorted.get(middle - 1).add(sorted.get(middle)).divide(new BigDecimal("2"), 6, RoundingMode.HALF_UP);
    }

    private BigDecimal totalPlayerMoneyExcluding(UUID sellerIdentity) {
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<UUID, BigDecimal> entry : balances.entrySet()) {
            if (!marketSellerIdentity(entry.getKey()).equals(sellerIdentity)) {
                total = total.add(entry.getValue().max(BigDecimal.ZERO));
            }
        }
        return total;
    }

    private BigDecimal validAuctionMedianUnitPrice(Material material, UUID sellingPlayer) {
        long now = System.currentTimeMillis();
        UUID sellingIdentity = marketSellerIdentity(sellingPlayer);
        Map<UUID, BigDecimal> cheapestBySeller = new HashMap<>();
        for (String id : auctionListings().getKeys(false)) {
            String root = "listings." + id;
            if (auctions.getLong(root + ".expires", Long.MAX_VALUE) <= now) continue;
            ItemStack item = auctions.getItemStack(root + ".item");
            if (item == null || item.getType() != material || item.getAmount() <= 0) continue;
            String sellerText = auctions.getString(root + ".seller", "");
            UUID sellerId;
            try { sellerId = UUID.fromString(sellerText); }
            catch (IllegalArgumentException ignored) { continue; }
            UUID sellerIdentity = marketSellerIdentity(sellerId);
            if (sellerIdentity.equals(sellingIdentity) || !marketSellerEligible(sellerId, now)) continue;

            BigDecimal totalListingPrice = money(auctions.getString(root + ".price", "0"));
            if (totalListingPrice.signum() <= 0
                    || totalPlayerMoneyExcluding(sellingIdentity).compareTo(totalListingPrice) < 0) continue;

            BigDecimal unitPrice = totalListingPrice.divide(BigDecimal.valueOf(item.getAmount()), 6, RoundingMode.HALF_UP);
            if (unitPrice.signum() <= 0) continue;
            cheapestBySeller.merge(sellerIdentity, unitPrice,
                    (existing, candidate) -> existing.min(candidate));
        }

        if (cheapestBySeller.size() < 3) return null;
        List<BigDecimal> prices = new ArrayList<>(cheapestBySeller.values());
        BigDecimal initialMedian = medianPrice(prices);
        List<BigDecimal> filtered = prices.stream()
                .filter(price -> price.multiply(new BigDecimal("3")).compareTo(initialMedian) >= 0
                        && price.compareTo(initialMedian.multiply(new BigDecimal("3"))) <= 0)
                .toList();
        if (filtered.size() < 3) return null;
        return medianPrice(filtered);
    }

    private BigDecimal sellServerUnitPrice(Material material, UUID seller) {
        String root = "ah-market." + material.name();
        BigDecimal basePrice;
        try {
            basePrice = new BigDecimal(market.getString("base-prices." + material.name(),
                    defaultMarketPrice(material).toPlainString())).max(new BigDecimal("0.01"));
        } catch (NumberFormatException ignored) {
            basePrice = defaultMarketPrice(material).max(new BigDecimal("0.01"));
        }
        BigDecimal marketMultiplier = marketPrice(material).divide(basePrice, 12, RoundingMode.HALF_UP);
        BigDecimal median = validAuctionMedianUnitPrice(material, seller);
        if (median != null && median.signum() > 0) {
            market.set(root + ".last-price", median.toPlainString());
            market.set(root + ".last-qualified-at", System.currentTimeMillis());
            saveMarket();
            return median.multiply(new BigDecimal("0.10")).multiply(marketMultiplier)
                    .setScale(2, RoundingMode.DOWN);
        }

        BigDecimal lastPrice;
        try { lastPrice = new BigDecimal(market.getString(root + ".last-price", "")); }
        catch (NumberFormatException ignored) { lastPrice = null; }
        long lastQualifiedAt = market.getLong(root + ".last-qualified-at", 0L);
        if (lastPrice == null || lastQualifiedAt <= 0L) {
            return marketPrice(material).multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.DOWN);
        }

        long age = Math.max(0L, System.currentTimeMillis() - lastQualifiedAt);
        long grace = 24L * 60L * 60L * 1000L;
        long decayDuration = 3L * 24L * 60L * 60L * 1000L;
        BigDecimal retainedPrice;
        if (age <= grace) {
            retainedPrice = lastPrice;
        } else {
            BigDecimal progress = BigDecimal.valueOf(Math.min(decayDuration, age - grace))
                    .divide(BigDecimal.valueOf(decayDuration), 12, RoundingMode.HALF_UP);
            retainedPrice = lastPrice.subtract(basePrice).multiply(BigDecimal.ONE.subtract(progress))
                    .add(basePrice).max(BigDecimal.ZERO);
        }
        return retainedPrice.multiply(new BigDecimal("0.10")).multiply(marketMultiplier)
                .setScale(2, RoundingMode.DOWN);
    }
    private String bestValidOrder(Material material,UUID seller) {
        ConfigurationSection entries=orders.getConfigurationSection("entries");if(entries==null)return null;
        long now=Instant.now().toEpochMilli();String bestId=null;BigDecimal best=BigDecimal.ZERO;
        for(String id:entries.getKeys(false)){
            String root="entries."+id;if(!material.name().equals(orders.getString(root+".material","")))continue;
            if(orders.getInt(root+".amount",0)<=0)continue;
            String text=orders.getString(root+".buyer","");if(seller.toString().equals(text))continue;
            UUID buyer;try{buyer=UUID.fromString(text);}catch(IllegalArgumentException ex){continue;}
            BigDecimal unit=orderUnitPrice(id);if(unit.signum()<=0||balance(buyer).compareTo(unit)<0)continue;
            Player online=Bukkit.getPlayer(buyer);
            if(online!=null){Inventory test=Bukkit.createInventory(null,36);test.setStorageContents(online.getInventory().getStorageContents());if(!test.addItem(new ItemStack(material,1)).isEmpty())continue;}
            if(bestId==null||unit.compareTo(best)>0){bestId=id;best=unit;}
        }return bestId;
    }
    private BigDecimal sellItemStack(Player seller,ItemStack source,Runnable consumeSource) {
        if(source==null||source.getType().isAir())return BigDecimal.ZERO;
        Material material=source.getType();int original=source.getAmount();
        BigDecimal reference=sellServerUnitPrice(material,seller.getUniqueId());
        String orderId=bestValidOrder(material,seller.getUniqueId());UUID buyer=null;Player onlineBuyer=null;
        Inventory buyerInventory=null;int orderQuantity=0,orderAmount=0;BigDecimal orderUnit=BigDecimal.ZERO,orderPayment=BigDecimal.ZERO;
        if(orderId!=null){
            String root="entries."+orderId;try{buyer=UUID.fromString(orders.getString(root+".buyer",""));}catch(IllegalArgumentException ignored){}
            orderAmount=orders.getInt(root+".amount",0);orderUnit=orderUnitPrice(orderId);
            if(buyer!=null&&orderUnit.compareTo(reference)>0){
                int affordable=balance(buyer).divide(orderUnit,0,RoundingMode.DOWN).min(BigDecimal.valueOf(Integer.MAX_VALUE)).intValue();
                orderQuantity=Math.min(original,Math.min(orderAmount,affordable));onlineBuyer=Bukkit.getPlayer(buyer);
                if(orderQuantity>0&&onlineBuyer!=null){buyerInventory=Bukkit.createInventory(null,36);buyerInventory.setStorageContents(onlineBuyer.getInventory().getStorageContents());if(!buyerInventory.addItem(new ItemStack(material,orderQuantity)).isEmpty())orderQuantity=0;}
                if(orderQuantity>0)orderPayment=orderUnit.multiply(BigDecimal.valueOf(orderQuantity)).setScale(2,RoundingMode.DOWN);
            }
        }
        int serverQuantity=original-orderQuantity;
        BigDecimal serverPayment=reference.multiply(BigDecimal.valueOf(serverQuantity)).setScale(2,RoundingMode.DOWN);
        BigDecimal total=orderPayment.add(serverPayment);
        if(total.signum()<=0){seller.sendMessage("§cThat item has no valid market price.");return BigDecimal.ZERO;}
        consumeSource.run();
        if(orderQuantity>0&&buyer!=null){
            if(onlineBuyer!=null&&buyerInventory!=null)onlineBuyer.getInventory().setStorageContents(buyerInventory.getStorageContents());
            else{List<ItemStack> pending=new ArrayList<>(orders.getList("pending-items."+buyer,List.of()).stream().filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());pending.add(new ItemStack(material,orderQuantity));orders.set("pending-items."+buyer,pending);}
            String root="entries."+orderId;int remaining=orderAmount-orderQuantity;
            BigDecimal remainingPrice=money(orders.getString(root+".price","0")).subtract(orderPayment);
            if(remaining<=0||remainingPrice.signum()<=0)orders.set(root,null);
            else{orders.set(root+".amount",remaining);orders.set(root+".price",remainingPrice.toPlainString());}
            balances.put(buyer,balance(buyer).subtract(orderPayment));
            recordTransaction("ORDER_FULFILL",buyer,seller.getUniqueId(),orderPayment,"Auto-fulfilled buy order #"+orderId+" for "+orderQuantity+"x "+material.name());
            if(onlineBuyer!=null)onlineBuyer.sendMessage("§aYour buy order #"+orderId+" received "+orderQuantity+"x "+material.name()+".");
        }
        if(serverQuantity>0)recordTransaction("SELL_SERVER",seller.getUniqueId(),null,serverPayment,"Server purchase of "+serverQuantity+"x "+material.name());
        balances.put(seller.getUniqueId(),balance(seller.getUniqueId()).add(total));earnedMoney.add(seller.getUniqueId());
        applyMarketSale(seller.getUniqueId(),material,original);saveBalances();saveOrders();
        String msg="§aSold "+original+"x "+material.name()+" for "+formatCompact(total)+".";
        if(orderQuantity>0)msg+=" §7"+orderQuantity+" went to order #"+orderId+".";
        if(serverQuantity>0)msg+=" §7"+serverQuantity+" were bought by the server.";
        seller.sendMessage(msg);return total;
    }

    private boolean clearItemsCommand(CommandSender sender) {
        if (!sender.hasPermission("breezycore.clearitems")) {
            sender.sendMessage("§cNo permission.");
            return true;
        }
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Item item : world.getEntitiesByClass(Item.class)) {
                item.remove();
                removed++;
            }
        }
        sender.sendMessage("§aRemoved §f" + removed + " §adropped item" + (removed == 1 ? "" : "s") + " across all worlds.");
        return true;
    }

    private boolean godmodeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cThis command can only be used in-game.");
            return true;
        }
        if (!player.isOp()) {
            player.sendMessage("§cNo permission.");
            return true;
        }
        if (godmodePlayers.remove(player.getUniqueId())) {
            player.sendMessage("§7Godmode disabled.");
        } else {
            godmodePlayers.add(player.getUniqueId());
            player.sendMessage("§aGodmode enabled. Damage still applies, but your health cannot drop below one heart.");
        }
        return true;
    }

    private boolean flySpeedCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cThis command can only be used in-game.");
            return true;
        }
        if (!player.hasPermission("breezycore.admin")) {
            player.sendMessage("§cNo permission.");
            return true;
        }
        if (player.getGameMode() != org.bukkit.GameMode.CREATIVE
                && player.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
            player.sendMessage("§c/flyspeed can only be used in Creative or Spectator mode.");
            return true;
        }
        if (args.length != 1) {
            player.sendMessage("§eUsage: /flyspeed <1-10>");
            player.sendMessage("§7Current fly speed: §f" + Math.round(player.getFlySpeed() * 10.0f) + "/10");
            return true;
        }
        int speed;
        try {
            speed = Integer.parseInt(args[0]);
        } catch (NumberFormatException ex) {
            player.sendMessage("§cSpeed must be a whole number from 1 to 10.");
            return true;
        }
        if (speed < 1 || speed > 10) {
            player.sendMessage("§cSpeed must be between 1 and 10.");
            return true;
        }
        player.setFlySpeed(speed / 10.0f);
        player.sendMessage("§aFly speed set to §f" + speed + "/10§a.");
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase()) {
            case "money" -> moneyCommand(sender);
            case "pay" -> payCommand(sender, args);
            case "baltop" -> baltopCommand(sender);
            case "bounties", "stats", "playtime" -> progress.command(sender, command.getName(), args, transactions);
            case "sell" -> sellCommand(sender, args);
            case "transactions" -> transactionsCommand(sender);
            case "ah" -> auctionCommand(sender, args);
            case "rank" -> {
                if (args.length > 0 && args[0].equalsIgnoreCase("reset")) {
                    if (!sender.hasPermission("breezycore.admin")) {
                        sender.sendMessage("§cNo permission.");
                        yield true;
                    }
                    if (args.length > 2 || (args.length == 1 && !(sender instanceof Player))) {
                        sender.sendMessage("§cUsage: /rank reset [online-player]");
                        yield true;
                    }
                    Player target = args.length == 2 ? Bukkit.getPlayerExact(args[1]) : (Player) sender;
                    if (target == null) {
                        sender.sendMessage("§cPlayer must be online.");
                        yield true;
                    }
                    String path = "store-ranks." + target.getUniqueId();
                    String previous = mangcoinsConfig.getString(path);
                    mangcoinsConfig.set(path, null);
                    if (!saveMangcoins()) {
                        mangcoinsConfig.set(path, previous);
                        sender.sendMessage("§cCould not save rank reset.");
                        yield true;
                    }
                    applyStoreRank(target);
                    sender.sendMessage("§aStore rank reset to Member for " + target.getName() + ".");
                    if (!sender.equals(target)) target.sendMessage("§eYour store rank was reset to Member.");
                    yield true;
                }
                if (sender instanceof Player p) {
                    String rank = storeRank(p.getUniqueId());
                    p.sendMessage("§eStore rank: §f" + (rank.isEmpty() ? "Member" : rank.substring(0, 1).toUpperCase(Locale.ROOT) + rank.substring(1)));
                    p.sendMessage("§7Home limit: §f" + homeLimit(p.getUniqueId()) + " §8(3 base + rank and upgrades)");
                }
                else sender.sendMessage("Players only.");
                yield true;
            }
            case "mangcoins" -> mangcoinsCommand(sender, args);
            case "orders" -> ordersCommand(sender, args);
            case "homeshop" -> homeShopCommand(sender);
            case "sethome" -> setHomeCommand(sender, args);
            case "home" -> homeCommand(sender, args);
            case "delhome" -> deleteHomeCommand(sender, args);
            case "spawn" -> spawnCommand(sender, args);
            case "bait" -> baitCommand(sender, args);
            case "chamber" -> chamberService.command(sender, args);
            case "rtp" -> rtpCommand(sender);
            case "tpa" -> tpaCommand(sender, args);
            case "tpahere" -> tpaHereCommand(sender, args);
            case "tpauto" -> tpAutoCommand(sender);
            case "tpaccept" -> tpAcceptCommand(sender, args);
            case "tpdeny" -> tpDenyCommand(sender);
            case "friend" -> friendCommand(sender, args);
            case "follow" -> {
                if (args.length != 1) { sender.sendMessage("§cUsage: /follow <player>"); yield true; }
                yield friendCommand(sender, new String[]{"add", args[0]});
            }
            case "team" -> { if (sender instanceof Player player) yield teams.command(player, args); sender.sendMessage("This command can only be used in-game."); yield true; }
            case "settings" -> settingsCommand(sender, args);
            case "menu" -> menuCommand(sender);
            case "godmode" -> godmodeCommand(sender, args);
            case "staffchat" -> staffChatCommand(sender);
            case "staffmessages" -> staffMessagesCommand(sender);
            case "msg" -> messageCommand(sender, args);
            case "reply" -> replyCommand(sender, args);
            case "ignore" -> ignoreCommand(sender, args);
            case "msgtoggle" -> messageToggleCommand(sender);
            case "breezygive" -> breezyGiveCommand(sender, args);
            case "mangshop" -> mangshopCommand(sender);
            case "clearitems" -> clearItemsCommand(sender);
            case "flyspeed" -> flySpeedCommand(sender, args);
            case "announce" -> {
                if (!sender.hasPermission("breezycore.announce")) {
                    sender.sendMessage("§cNo permission.");
                    yield true;
                }
                if (args.length == 0) {
                    sender.sendMessage("§cUsage: /announce <message>");
                    yield true;
                }
                String announcement = String.join(" ", args).trim();
                Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + announcement);
                sender.sendMessage("§aAnnouncement sent to all online players.");
                yield true;
            }
            default -> false;
        };
    }






    private static class RewardsHolder implements org.bukkit.inventory.InventoryHolder {
        final boolean weekly;
        final int page;
        RewardsHolder(boolean weekly, int page) { this.weekly = weekly; this.page = page; }
        public Inventory getInventory() { return null; }
    }
    private boolean rewardsCommand(CommandSender sender) {
        if (!(sender instanceof Player p)) { sender.sendMessage("In-game only."); return true; }
        Inventory inv = Bukkit.createInventory(new RewardsHolder(false, -1), 27, "§8Rewards");
        ItemStack border = dailyIcon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i=0;i<27;i++) inv.setItem(i,border);
        inv.setItem(11,dailyIcon(Material.CLOCK,"§eDaily Rewards","§7Click to open daily rewards."));
        inv.setItem(15,dailyIcon(Material.CHEST,"§6Weekly Rewards","§7Click to open weekly rewards."));
        p.openInventory(inv); return true;
    }
    private boolean weeklyCommand(CommandSender sender) {
        if (!(sender instanceof Player p)) { sender.sendMessage("In-game only."); return true; }
        openWeekly(p,0); return true;
    }
    private static final String[] WEEKLY_REWARDS = {"coins","tool","coins","tool"};
    private ItemStack rewardItem(String kind, int amount) {
        if (kind.equals("tool")) return createBreezyTool(MANGSHOP_TOOLS.get(ThreadLocalRandom.current().nextInt(MANGSHOP_TOOLS.size())));
        Material mat;
        if (kind.equals("gear")) {
            String[] pieces={"HELMET","CHESTPLATE","LEGGINGS","BOOTS","SWORD","PICKAXE","AXE","SHOVEL","HOE"};
            String metal=ThreadLocalRandom.current().nextBoolean()?"DIAMOND":"NETHERITE";
            String piece=pieces[ThreadLocalRandom.current().nextInt(pieces.length)];
            ItemStack item=new ItemStack(Material.valueOf(metal+"_"+piece));
            ItemMeta meta=item.getItemMeta();
            addRewardEnchant(meta,"unbreaking",3); addRewardEnchant(meta,"mending",1);
            if (piece.equals("HELMET") || piece.equals("CHESTPLATE") || piece.equals("LEGGINGS") || piece.equals("BOOTS")) {
                addRewardEnchant(meta,"protection",4);
                if(piece.equals("HELMET")) { addRewardEnchant(meta,"respiration",3); addRewardEnchant(meta,"aqua_affinity",1); }
                if(piece.equals("LEGGINGS")) addRewardEnchant(meta,"swift_sneak",3);
                if(piece.equals("BOOTS")) { addRewardEnchant(meta,"feather_falling",4); addRewardEnchant(meta,"depth_strider",3); addRewardEnchant(meta,"soul_speed",3); }
            } else if(piece.equals("SWORD")) {
                addRewardEnchant(meta,"sharpness",5); addRewardEnchant(meta,"looting",3);
                addRewardEnchant(meta,"fire_aspect",2); addRewardEnchant(meta,"sweeping_edge",3); addRewardEnchant(meta,"knockback",2);
            } else {
                addRewardEnchant(meta,"efficiency",5); addRewardEnchant(meta,"fortune",3);
                if(piece.equals("AXE")) addRewardEnchant(meta,"sharpness",5);
            }
            item.setItemMeta(meta); return item;
        }
        mat=switch(kind) { case "diamonds" -> Material.DIAMOND; case "gold" -> Material.GOLD_INGOT; default -> Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE; };
        return new ItemStack(mat,amount);
    }
    private void addRewardEnchant(ItemMeta meta,String key,int level) {
        if(level<=0) return;
        Enchantment enchant=org.bukkit.Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));
        if(enchant!=null) meta.addEnchant(enchant,level,true);
    }
    private String rewardLabel(String kind) {
        return switch(kind) { case "coins" -> "Mangcoins"; case "tool" -> "Random Breezy Tool"; case "diamonds" -> "Diamonds"; case "gold" -> "Gold Ingots"; case "gear" -> "Random maxed Diamond/Netherite gear"; default -> "Netherite Upgrade Template"; };
    }
    private ItemStack rewardPreview(String kind,int amount) {
        Material mat=switch(kind) { case "coins" -> Material.SUNFLOWER; case "tool" -> Material.NETHER_STAR; case "diamonds" -> Material.DIAMOND; case "gold" -> Material.GOLD_INGOT; case "gear" -> Material.NETHERITE_CHESTPLATE; default -> Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE; };
        return dailyIcon(mat,"§e"+rewardLabel(kind),"§7Amount: "+amount);
    }
    private boolean giveReward(Player p,String kind,int amount,String base,long today,int next) {
        if(p.getInventory().firstEmpty()==-1) { p.sendMessage("§cMake space in your inventory first."); return false; }
        ItemStack item=kind.equals("coins") ? null : rewardItem(kind,amount);
        if (!kind.equals("coins") && item==null) { p.sendMessage("§cReward unavailable."); return false; }
        UUID uuid=p.getUniqueId();
        int oldCoins=mangcoins.getOrDefault(uuid,0);
        if (kind.equals("coins")) mangcoins.put(uuid,oldCoins+amount);
        Object previous=mangcoinsConfig.get(base);
        mangcoinsConfig.set(base+".last-day",today); mangcoinsConfig.set(base+".next",next);
        if(!saveMangcoins()) { mangcoinsConfig.set(base,previous); if(kind.equals("coins")) mangcoins.put(uuid,oldCoins); p.sendMessage("§cCould not save reward."); return false; }
        if(item!=null) p.getInventory().addItem(item);
        p.sendMessage("§aReward claimed! §e"+amount+" "+rewardLabel(kind));
        return true;
    }
    private static final int[] WEEKLY_AMOUNTS={25,1,50,1};
    private void openWeekly(Player p,int page) {
        UUID id=p.getUniqueId(); String base="weekly."+id;
        long last=mangcoinsConfig.getLong(base+".last-day",-1), today=dailyToday();
        int next=mangcoinsConfig.getInt(base+".next",0);
        Inventory inv=Bukkit.createInventory(new RewardsHolder(true,page),36,"§8Weekly Rewards §7("+(page+1)+"/4)");
        ItemStack border=dailyIcon(Material.GRAY_STAINED_GLASS_PANE," ");
        for(int i=0;i<36;i++) inv.setItem(i,border);
        boolean ready=last<0 || today-last>=7;
        ItemStack preview=rewardPreview(WEEKLY_REWARDS[page],WEEKLY_AMOUNTS[page]);
        ItemMeta meta=preview.getItemMeta();
        meta.setLore(List.of("§7Week "+(page+1),"§7"+rewardLabel(WEEKLY_REWARDS[page]),page==next?(ready?"§aClick to claim!":"§cAvailable in "+(7-(today-last))+" day(s)"):"§cLocked"));
        preview.setItemMeta(meta); inv.setItem(13,preview);
        if(page>0) inv.setItem(27,dailyIcon(Material.ARROW,"§ePrevious page"));
        inv.setItem(31,dailyIcon(Material.COMPASS,"§eRewards menu"));
        if(page<3) inv.setItem(35,dailyIcon(Material.ARROW,"§eNext page"));
        p.openInventory(inv);
    }
    @EventHandler public void rewardsClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof RewardsHolder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !e.isLeftClick()) return;
        int slot=e.getRawSlot();
        if(h.page<0) { if(slot==11) dailyCommand(p); else if(slot==15) weeklyCommand(p); return; }
        if(slot==31) { rewardsCommand(p); return; }
        if(slot==27 && h.page>0) { openWeekly(p,h.page-1); return; }
        if(slot==35 && h.page<3) { openWeekly(p,h.page+1); return; }
        if(slot!=13) return;
        String base="weekly."+p.getUniqueId();
        long today=dailyToday(),last=mangcoinsConfig.getLong(base+".last-day",-1);
        int next=mangcoinsConfig.getInt(base+".next",0);
        if(next!=h.page || (last>=0 && today-last<7)) return;
        if(giveReward(p,WEEKLY_REWARDS[next],WEEKLY_AMOUNTS[next],base,today,(next+1)%4)) openWeekly(p,h.page);
    }
    @EventHandler public void rewardsDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if(e.getInventory().getHolder() instanceof RewardsHolder) e.setCancelled(true);
    }

    // Daily rewards: four weekly pages, one claim per UTC calendar day.
    private static final String[] DAILY_KINDS={
        "coins","diamonds","template","coins","gear","diamonds","tool",
        "coins","template","diamonds","gear","coins","template","tool",
        "coins","gear","template","diamonds","tool","coins","tool",
        "coins","template","tool","diamonds","gear","template","tool"
    };
    private static final int[] DAILY_REWARDS={5,12,1,8,1,24,1, 10,1,24,1,12,2,1, 15,1,2,32,1,20,1, 25,2,1,64,1,3,1};
    private static final int[] DAILY_SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private static class DailyHolder implements org.bukkit.inventory.InventoryHolder {
        final int page;
        DailyHolder(int page) { this.page = page; }
        public Inventory getInventory() { return null; }
    }
    private long dailyToday() {
        return java.time.LocalDate.now(java.time.ZoneOffset.UTC).toEpochDay();
    }
    private int dailyNext(UUID id) {
        String base = "daily." + id;
        long last = mangcoinsConfig.getLong(base + ".last-day", -1);
        long today = dailyToday();
        if (last == today) return mangcoinsConfig.getInt(base + ".next", 0);
        if (last == today - 1) return mangcoinsConfig.getInt(base + ".next", 0);
        return 0;
    }
    private ItemStack dailyIcon(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(List.of(lore));
        item.setItemMeta(meta);
        return item;
    }
    private boolean dailyCommand(CommandSender sender) {
        if (!(sender instanceof Player p)) { sender.sendMessage("In-game only."); return true; }
        int next = dailyNext(p.getUniqueId());
        openDaily(p, Math.min(3, Math.max(0, next / 7)));
        return true;
    }
    private void openDaily(Player p, int page) {
        UUID id = p.getUniqueId();
        int next = dailyNext(id);
        boolean claimed = mangcoinsConfig.getLong("daily." + id + ".last-day", -1) == dailyToday();
        Inventory inv = Bukkit.createInventory(new DailyHolder(page), 36, "§8Daily Rewards §7(" + (page + 1) + "/4)");
        ItemStack border = dailyIcon(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 36; i++) inv.setItem(i, border);
        for (int i = 0; i < 7; i++) {
            int day = page * 7 + i;
            boolean available = day == next && !claimed;
            boolean completed = day < next;
            String status = available ? "§aClick to claim!" : completed ? "§aClaimed" : "§cLocked";
            Material icon = available ? Material.LIME_STAINED_GLASS_PANE : completed ? Material.GREEN_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE;
            ItemStack preview = rewardPreview(DAILY_KINDS[day], DAILY_REWARDS[day]);
            ItemMeta meta = preview.getItemMeta();
            meta.setDisplayName("§eDay " + (day + 1));
            meta.setLore(List.of("§6" + DAILY_REWARDS[day] + " " + rewardLabel(DAILY_KINDS[day]), status));
            preview.setItemMeta(meta);
            inv.setItem(DAILY_SLOTS[i], preview);
        }
        inv.setItem(4, dailyIcon(Material.CLOCK, "§eDaily Rewards", "§7Claim once per UTC day.", "§7Keep your streak to unlock rewards."));
        inv.setItem(22, dailyIcon(Material.SUNFLOWER, "§6Daily rewards", "§7Daily loot & Mangcoins", claimed ? "§aClaimed today" : "§eReward available"));
        if (page > 0) inv.setItem(27, dailyIcon(Material.ARROW, "§ePrevious page"));
        if (page < 3) inv.setItem(35, dailyIcon(Material.ARROW, "§eNext page"));
        p.openInventory(inv);
    }
    @EventHandler public void dailyClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof DailyHolder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !e.isLeftClick()) return;
        int slot = e.getRawSlot();
        if (slot == 27 && holder.page > 0) { openDaily(p, holder.page - 1); return; }
        if (slot == 35 && holder.page < 3) { openDaily(p, holder.page + 1); return; }
        UUID id = p.getUniqueId();
        int next = dailyNext(id);
        String base = "daily." + id;
        long today = dailyToday();
        if (mangcoinsConfig.getLong(base + ".last-day", -1) == today) return;
        if (next < 0 || next >= DAILY_REWARDS.length) return;
        if (holder.page != next / 7 || slot != DAILY_SLOTS[next % 7]) return;
        if (!giveReward(p,DAILY_KINDS[next],DAILY_REWARDS[next],base,today,(next+1)%DAILY_REWARDS.length)) return;
        openDaily(p, holder.page);
    }
    @EventHandler public void dailyDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof DailyHolder) e.setCancelled(true);
    }

    private static final List<String> MANGSHOP_TOOLS = List.of("mangohoe","mangoshovel","mangoaxe","mangopickaxe","breezesword","breezespear","breezetotem");
    private static final int[] MANGSHOP_PRICES = {40,60,100,125,175,200,150};
    private static final int[] MANGSHOP_SLOTS = {10,12,14,16,20,22,24};
    private static class MangshopHolder implements org.bukkit.inventory.InventoryHolder {
        public org.bukkit.inventory.Inventory getInventory() { return null; }
    }
    private boolean mangshopCommand(CommandSender sender) {
        if (!(sender instanceof Player p)) { sender.sendMessage("In-game only."); return true; }
        org.bukkit.inventory.Inventory inv = Bukkit.createInventory(new MangshopHolder(), 36, "§8Mangshop");
        for (int i=0;i<MANGSHOP_TOOLS.size();i++) {
            ItemStack item=createBreezyTool(MANGSHOP_TOOLS.get(i));
            if(item==null) continue;
            ItemMeta meta=item.getItemMeta();
            List<String> lore=new ArrayList<>(meta.getLore()==null?List.of():meta.getLore());
            lore.add("§6Price: "+MANGSHOP_PRICES[i]+" Mangcoins");
            lore.add("§eClick to purchase");
            meta.setLore(lore); item.setItemMeta(meta); inv.setItem(MANGSHOP_SLOTS[i],item);
        }
        p.openInventory(inv); return true;
    }
    @EventHandler public void mangshopClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof MangshopHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || !e.isLeftClick()) return;
        for(int i=0;i<MANGSHOP_SLOTS.length;i++) if(e.getRawSlot()==MANGSHOP_SLOTS[i]) {
            int price=MANGSHOP_PRICES[i]; String id=MANGSHOP_TOOLS.get(i);
            UUID uuid=p.getUniqueId(); int balance=mangcoins.getOrDefault(uuid,0);
            if(balance<price) { p.sendMessage("§cNot enough Mangcoins."); return; }
            if(p.getInventory().firstEmpty()<0) { p.sendMessage("§cFree an inventory slot first."); return; }
            ItemStack item=createBreezyTool(id); if(item==null) return;
            mangcoins.put(uuid,balance-price);
            if(!saveMangcoins()) { mangcoins.put(uuid,balance); p.sendMessage("§cPurchase failed."); return; }
            p.getInventory().addItem(item); p.sendMessage("§aPurchased for "+price+" Mangcoins."); return;
        }
    }
    @EventHandler public void mangshopDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if(e.getInventory().getHolder() instanceof MangshopHolder) e.setCancelled(true);
    }

    private boolean breezyGiveCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof org.bukkit.command.ConsoleCommandSender) && !sender.hasPermission("breezycore.admin")) {
            sender.sendMessage("You do not have permission to give Breezy tools.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /breezygive <online-player> <mangopickaxe>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage("That player must be online.");
            return true;
        }
        ItemStack tool = createBreezyTool(args[1]);
        if (tool == null) { sender.sendMessage("Unknown tool."); return true; }
        Map<Integer, ItemStack> leftovers = target.getInventory().addItem(tool);
        for (ItemStack leftover : leftovers.values()) target.getWorld().dropItemNaturally(target.getLocation(), leftover);
        sender.sendMessage("Gave Mango Pickaxe to " + target.getName() + ".");
        target.sendMessage("§6You received a Mango Pickaxe.");
        return true;
    }

    private ItemStack createBreezyTool(String input) {
        String toolName = input.toLowerCase(Locale.ROOT);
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
            meta.setLore(List.of("§7Sharpness V", "§7Unbreaking III", "§eF: Frost Trap", "§7Freeze 3s + Slowness 5s", "§8Cooldown: 5 minutes", "§8Expires 24 hours after issue"));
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
            meta.setLore(List.of("§7Sharpness V", "§7Unbreaking III", "§eF: Wind Surge", "§7Knock back nearby players", "§7Gain Speed II for 5s", "§8Cooldown: 3 minutes", "§8Expires 24 hours after issue"));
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
            meta.setLore(List.of("§7Efficiency V", "§7Unbreaking III", "§7Fortune III", "§8Expires 24 hours after issue"));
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
    public void onSpawnerSilkTouch(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.SPAWNER) return;

        ItemStack tool = event.getPlayer().getInventory().getItemInMainHand();
        if (tool == null || tool.getType().isAir()
                || tool.getEnchantmentLevel(Enchantment.getByKey(NamespacedKey.minecraft("silk_touch"))) < 1) return;

        if (!(block.getState() instanceof CreatureSpawner spawner)) return;
        ItemStack drop = new ItemStack(Material.SPAWNER);
        if (drop.getItemMeta() instanceof BlockStateMeta stateMeta) {
            stateMeta.setBlockState(spawner);
            drop.setItemMeta(stateMeta);
        }

        event.setDropItems(false);
        block.getWorld().dropItemNaturally(block.getLocation(), drop);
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
            if (extra.getType().isAir() || extra.getState() instanceof TileState || isProtectedToolBlock(extra.getType())) continue;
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
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        long readyAt = abilityCooldowns.getOrDefault(uuid, 0L);
        if (readyAt > now) {
            player.sendMessage("§cAbility cooldown: " + Math.max(1, (readyAt - now + 999) / 1000) + "s.");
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
            abilityCooldowns.put(uuid, now + 300_000L);
        } else {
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
            abilityCooldowns.put(uuid, now + 180_000L);
        }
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
        if (!isTreeLog(start.getType())) return;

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
                        && isTreeLog(neighbor.getType())) queue.addLast(neighbor);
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
            world.getWorldBorder().setSize(1_000_000.0);
            world.setGameRule(GameRule.KEEP_INVENTORY, false);
            world.setGameRule(GameRule.DO_INSOMNIA, true);
            world.setGameRule(GameRule.NATURAL_REGENERATION, true);
            world.setGameRule(GameRule.PLAYERS_SLEEPING_PERCENTAGE, 101);
        }
    }

    private void giveFirstJoinKit(Player player) {
        ItemStack helmet = new ItemStack(Material.IRON_HELMET);
        ItemStack chestplate = new ItemStack(Material.IRON_CHESTPLATE);
        ItemStack leggings = new ItemStack(Material.IRON_LEGGINGS);
        ItemStack boots = new ItemStack(Material.IRON_BOOTS);
        for (ItemStack armor : List.of(helmet, chestplate, leggings, boots)) {
            armor.addEnchantment(Enchantment.PROTECTION, 2);
            armor.addEnchantment(Enchantment.UNBREAKING, 3);
        }

        // Never replace equipped gear. Empty armor slots are equipped; otherwise the
        // new piece goes into storage or a persistent pending-delivery queue.
        if (player.getInventory().getHelmet() == null || player.getInventory().getHelmet().getType().isAir())
            player.getInventory().setHelmet(helmet);
        else giveStarterItemSafely(player, helmet);
        if (player.getInventory().getChestplate() == null || player.getInventory().getChestplate().getType().isAir())
            player.getInventory().setChestplate(chestplate);
        else giveStarterItemSafely(player, chestplate);
        if (player.getInventory().getLeggings() == null || player.getInventory().getLeggings().getType().isAir())
            player.getInventory().setLeggings(leggings);
        else giveStarterItemSafely(player, leggings);
        if (player.getInventory().getBoots() == null || player.getInventory().getBoots().getType().isAir())
            player.getInventory().setBoots(boots);
        else giveStarterItemSafely(player, boots);

        giveStarterItemSafely(player, new ItemStack(Material.COOKED_BEEF, 16));
        ItemStack shield = new ItemStack(Material.SHIELD);
        shield.addEnchantment(Enchantment.UNBREAKING, 3);
        giveStarterItemSafely(player, shield);
        player.sendMessage("§b§lBREEZY §8» §fWelcome! Your starter kit is ready.");
    }

    private void giveStarterItemSafely(Player player, ItemStack item) {
        if (giveItemSafely(player, item)) return;
        String path = "pending-starter-items." + player.getUniqueId();
        List<ItemStack> pending = new ArrayList<>();
        for (Object value : social.getList(path, List.of())) {
            if (value instanceof ItemStack existing) pending.add(existing.clone());
        }
        pending.add(item.clone());
        social.set(path, pending);
        saveSocial();
        player.sendMessage("§eSome starter items were saved for you because your inventory is full.");
    }

    private void deliverPendingStarterItems(Player player) {
        String path = "pending-starter-items." + player.getUniqueId();
        List<ItemStack> remaining = new ArrayList<>();
        for (Object value : social.getList(path, List.of())) {
            if (value instanceof ItemStack item && !giveItemSafely(player, item.clone())) {
                remaining.add(item.clone());
            }
        }
        social.set(path, remaining.isEmpty() ? null : remaining);
        if (!remaining.isEmpty()) {
            player.sendMessage("§eYou still have starter items waiting. Make inventory space and rejoin to receive them.");
        }
        saveSocial();
    }

    private void scheduleNewPlayerTips() {
        long delay = ThreadLocalRandom.current().nextLong(5L * 60L * 20L, 20L * 60L * 20L + 1L);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            List<String> tips = List.of(
                    "§eNew here? Use §f/rtp §eto explore far beyond spawn.",
                    "§eDon't want to remember coordinates? Use §f/sethome base §eto save your spot, §f/homes §eto manage homes, and §f/home base §eto return.",
                    "§eNeed to get back to the main area? Use §f/spawn§e.",
                    "§eFind a place to build away from spawn, then save it with §f/sethome <name>§e.",
                    "§eYou can keep multiple saved locations. Open your home list with §f/homes§e."
            );
            String tip = tips.get(ThreadLocalRandom.current().nextInt(tips.size()));
            Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + tip);
            scheduleNewPlayerTips();
        }, delay);
    }

    private void createScoreboard(Player player) {
        var manager = Bukkit.getScoreboardManager();
        if (manager == null) return;
        Scoreboard board = manager.getNewScoreboard();
        playerBoards.put(player.getUniqueId(), board);
        scoreboardLines.put(player.getUniqueId(), new ArrayList<>());
        if (social.getBoolean("settings." + player.getUniqueId() + ".scoreboard-enabled", true)) {
            Objective objective = board.registerNewObjective("breezy", "dummy", "§b§l☁ BREEZY SMP ☁");
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
            playerObjectives.put(player.getUniqueId(), objective);
        } else {
            playerObjectives.remove(player.getUniqueId());
        }
        player.setScoreboard(board);
        updateScoreboard(player);
    }

    private void refreshScoreboards() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!playerBoards.containsKey(player.getUniqueId())) createScoreboard(player);
            else updateScoreboard(player);
        }
    }

    private void updateScoreboard(Player player) {
        UUID uuid = player.getUniqueId();
        Scoreboard board = playerBoards.get(uuid);
        if (board == null) {
            createScoreboard(player);
            board = playerBoards.get(uuid);
        }
        if (board == null) return;
        if (!social.getBoolean("settings." + uuid + ".scoreboard-enabled", true)) {
            Objective existing = playerObjectives.get(uuid);
            if (existing != null) existing.setDisplaySlot(null);
            if (player.getScoreboard() != board) player.setScoreboard(board);
            return;
        }
        Objective objective = playerObjectives.get(uuid);
        if (objective == null) {
            objective = board.registerNewObjective("breezy", "dummy", "§b§l☁ BREEZY SMP ☁");
            objective.numberFormat(NumberFormat.blank());
            playerObjectives.put(uuid, objective);
        }
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        // Tab-list names are owned by BreezyStaff so staff roles cannot be overwritten here.
        for (String old : scoreboardLines.getOrDefault(uuid, List.of())) board.resetScores(old);
        String rank = storeRank(uuid).isEmpty() ? "Member"
                : storeRank(uuid).substring(0, 1).toUpperCase(Locale.ROOT) + storeRank(uuid).substring(1);
        List<String> lines = new ArrayList<>();
        if (social.getBoolean("settings." + uuid + ".scoreboard-money", true))
            lines.add("§7Money: §a" + formatCompact(balance(uuid)));
        if (social.getBoolean("settings." + uuid + ".scoreboard-mangcoins", true))
            lines.add("§7Mangcoins: §6" + mangcoins.getOrDefault(uuid, 0));
        if (social.getBoolean("settings." + uuid + ".scoreboard-players", true))
            lines.add("§7Players: §f" + Bukkit.getOnlinePlayers().stream().filter(online -> !online.hasMetadata("breezystaff-supervanish")).count());
        if (social.getBoolean("settings." + uuid + ".scoreboard-team", true))
            lines.add("§7Team: " + (teams == null ? "None" : teams.teamScoreboardLabel(uuid)));
        if (social.getBoolean("settings." + uuid + ".scoreboard-rank", true))
            lines.add("§7Rank: §b" + rank);
        lines.add("§0§r");
        lines.add("§b§lbreezysmp.net");
        int score = lines.size();
        for (String line : lines) { var entry = objective.getScore(line); entry.setScore(score--); entry.numberFormat(NumberFormat.blank()); }
        scoreboardLines.put(uuid, lines);
    }


    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onChatGameAnswer(AsyncPlayerChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        String answer = event.getMessage().trim();
        Bukkit.getScheduler().runTask(this, () -> {
            Player player = Bukkit.getPlayer(playerId);
            if (player == null) return;
            for (Map.Entry<String, ChatGameSession> entry : new ArrayList<>(activeChatGames.entrySet())) {
                ChatGameSession session = entry.getValue();
                if (!entry.getKey().equals("item") && session.answer != null
                        && (entry.getKey().equals("missing") || entry.getKey().equals("mobquiz")
                            ? answer.replaceAll("[^A-Za-z0-9]", "").equalsIgnoreCase(session.answer.replaceAll("[^A-Za-z0-9]", ""))
                            : answer.equalsIgnoreCase(session.answer))) {
                    finishChatGame(entry.getKey(), session, player);
                }
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onStaffCommandAsSelectedPlayer(PlayerCommandPreprocessEvent event) {
        Player staff = event.getPlayer();
        UUID targetId = staffCommandTargets.get(staff.getUniqueId());
        if (targetId == null) return;
        event.setCancelled(true);
        String rawCommand = event.getMessage();
        Bukkit.getScheduler().runTask(this, () -> {
            Player currentStaff = Bukkit.getPlayer(staff.getUniqueId());
            Player target = Bukkit.getPlayer(targetId);
            if (currentStaff == null) return;
            if (!currentStaff.hasPermission("breezycore.staffmessages")) {
                staffCommandTargets.remove(currentStaff.getUniqueId());
                currentStaff.sendMessage("§cYou no longer have permission to use the staff message console.");
                return;
            }
            if (target == null) {
                staffCommandTargets.remove(currentStaff.getUniqueId());
                currentStaff.sendMessage("§cThat player is no longer online.");
                return;
            }
            if (rawCommand.equalsIgnoreCase("/cancel")) {
                staffCommandTargets.remove(currentStaff.getUniqueId());
                currentStaff.sendMessage("§7Command cancelled.");
                openStaffMessagesTarget(currentStaff, targetId);
                return;
            }
            String command = rawCommand.startsWith("/") ? rawCommand.substring(1).trim() : "";
            if (command.isBlank()) {
                currentStaff.sendMessage("§cEnter a command beginning with /. Type /cancel to stop.");
                return;
            }
            staffCommandTargets.remove(currentStaff.getUniqueId());
            appendStaffCommandAudit(currentStaff, target, "/" + command);
            target.performCommand(command);
            currentStaff.sendMessage("§aSubmitted /" + command + " as " + target.getName()
                    + ". §7The command uses the selected player's permissions.");
            openStaffMessagesTarget(currentStaff, targetId);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGlobalChat(AsyncChatEvent event) {
        Player sender = event.getPlayer();
        UUID senderId = sender.getUniqueId();
        String mode = chatModes.get(senderId);
        UUID composingTarget = staffComposeTargets.get(senderId);
        if (composingTarget != null) {
            String targetName = staffComposeNames.get(senderId);
            String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
            if (targetName == null || text.isBlank() || text.equalsIgnoreCase("cancel")) {
                event.setCancelled(true);
                Bukkit.getScheduler().runTask(this, () -> {
                    Player staff = Bukkit.getPlayer(senderId);
                    staffComposeTargets.remove(senderId);
                    staffComposeNames.remove(senderId);
                    if (staff == null) return;
                    if (text.equalsIgnoreCase("cancel")) {
                        staff.sendMessage("§7Message cancelled.");
                        openStaffMessagesTarget(staff, composingTarget);
                    } else {
                        staff.sendMessage("§cMessage cannot be empty. Type cancel to stop.");
                    }
                });
                return;
            }
            // Keep the real sender as staff for chat-head identity; customize only rendered text.
            event.renderer(ChatRenderer.viewerUnaware((source, sourceDisplayName, message) ->
                    Component.text("<" + targetName + "> ").append(message)));
            Bukkit.getScheduler().runTask(this, () -> {
                Player staff = Bukkit.getPlayer(senderId);
                staffComposeTargets.remove(senderId);
                staffComposeNames.remove(senderId);
                if (staff == null) return;
                if (!staff.hasPermission("breezycore.staffmessages")) {
                    staff.sendMessage("§cYou no longer have permission to use the staff message console.");
                    return;
                }
                appendStaffMessageAudit(staff, composingTarget, targetName, text);
                staff.sendMessage("§aGlobal message broadcast as " + targetName + ".");
                Player target = Bukkit.getPlayer(composingTarget);
                if (target != null) openStaffMessagesTarget(staff, composingTarget);
                else openStaffMessagesGui(staff);
            });
            return;
        }
        if ("STAFF".equals(mode)) {
            if (!sender.hasPermission("breezycore.staffchat")) {
                chatModes.remove(senderId);
                event.setCancelled(true);
                return;
            }
            event.viewers().removeIf(viewer ->
                    !(viewer instanceof Player recipient && recipient.hasPermission("breezycore.staffchat")));
            event.renderer(ChatRenderer.viewerUnaware((source, sourceDisplayName, message) ->
                    Component.text("[STAFF] ").append(sourceDisplayName).append(Component.text(" » ")).append(message)));
        } else {
            event.viewers().removeIf(viewer -> viewer instanceof Player recipient
                    && !social.getBoolean("settings." + recipient.getUniqueId() + ".public-chat", true));
        }
        long now = System.currentTimeMillis();
        Long previous = lastChatMessage.putIfAbsent(senderId, now);
        if (previous != null && now - previous < 5_000L) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(this, () ->
                    sender.sendMessage("§cPlease wait before sending another chat message."));
            return;
        }
        lastChatMessage.put(senderId, now);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void recordPublicChatForStaffConsole(AsyncChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(this, () -> {
            java.util.ArrayDeque<String> history = staffRecentPublicChatHistory.computeIfAbsent(
                    playerId, id -> new java.util.ArrayDeque<>());
            history.addLast(message);
            while (history.size() > 20) history.removeFirst();
        });
    }

    private boolean staffChatCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (!player.hasPermission("breezycore.staffchat")) { player.sendMessage("§cYou do not have permission to use staff chat."); return true; }
        UUID id = player.getUniqueId();
        if ("STAFF".equals(chatModes.get(id))) {
            chatModes.remove(id);
            player.sendMessage("§aStaff chat disabled. Your messages are public again.");
        } else {
            chatModes.put(id, "STAFF");
            player.sendMessage("§cStaff chat enabled. §7Your messages are now staff-only. Run §f/staffchat §7again to return to public chat.");
        }
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onLocalMobSpawnControl(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        boolean phantom = event.getEntityType() == org.bukkit.entity.EntityType.PHANTOM;
        if (!phantom && !(event.getEntity() instanceof Monster)) return;
        Location spawn = event.getLocation();
        int radius = Math.max(1, spawn.getWorld().getSimulationDistance()) * 16;
        double radiusSquared = (double) radius * radius;
        for (Player nearby : Bukkit.getOnlinePlayers()) {
            if (!nearby.getWorld().equals(spawn.getWorld())) continue;
            String key = phantom ? "phantom-spawning" : "hostile-spawning";
            if (social.getBoolean("settings." + nearby.getUniqueId() + "." + key, true)) continue;
            if (nearby.getLocation().distanceSquared(spawn) <= radiusSquared) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onSpawnEntityExplosion(EntityExplodeEvent event) {
        if (isSpawnSafe(event.getEntity().getLocation())) event.setCancelled(true);
    }

    @EventHandler
    public void onSpawnBlockExplosion(BlockExplodeEvent event) {
        if (isSpawnSafe(event.getBlock().getLocation())) event.setCancelled(true);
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

    private int rankHomeBonus(UUID uuid) {
        return switch (storeRank(uuid)) {
            case "breeze" -> 5;
            case "gust" -> 10;
            case "storm" -> 15;
            default -> 0;
        };
    }

    private int purchasedHomeBonus(UUID uuid) {
        return Math.min(7, Math.max(0, mangcoinsConfig.getInt("home-upgrades." + uuid, 0)));
    }

    private int subscriptionHomeBonus(UUID uuid) {
        String path = "subscriptions." + uuid;
        long expires = mangcoinsConfig.getLong(path + ".expires-at", 0L);
        if (expires <= System.currentTimeMillis() / 1000L) return 0;
        return switch (mangcoinsConfig.getString(path + ".plan", "").toLowerCase(Locale.ROOT)) {
            case "breezy-plus" -> 9;
            case "breezy-plus-plus" -> 27;
            case "breezy-plus-plus-plus" -> 90;
            default -> 0;
        };
    }

    private int permanentHomeLimit(UUID uuid) {
        return 3 + purchasedHomeBonus(uuid) + rankHomeBonus(uuid);
    }

    private int homeLimit(UUID uuid) {
        return permanentHomeLimit(uuid) + subscriptionHomeBonus(uuid);
    }

    private boolean homeShopCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        UUID uuid = player.getUniqueId();
        int bought = purchasedHomeBonus(uuid);
        int coins = mangcoins.getOrDefault(uuid, 0);
        Inventory inv = Bukkit.createInventory(new HomeShopHolder(), 27, "§8Home Upgrades");
        ItemStack pane = homeGuiItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) inv.setItem(i, pane);
        inv.setItem(4, homeGuiItem(Material.SUNFLOWER, "§6Mangcoins: §e" + coins,
                "§7Permanent home upgrades", "§7Purchased: " + bought + "/7",
                "§7Current limit: " + homeLimit(uuid)));
        inv.setItem(11, homeGuiItem(Material.BOOK, "§eUpgrade progress",
                "§7Each purchase adds one permanent home.",
                "§7Cost: 150 Mangcoins each.",
                "§7Purchases remaining: " + (7 - bought)));
        inv.setItem(13, homeGuiItem(bought < 7 ? Material.LIME_DYE : Material.BARRIER,
                bought < 7 ? "§aBuy +1 home — 150 Mangcoins" : "§cAll upgrades purchased",
                "§7Adds one permanent home slot.",
                bought < 7 ? "§eClick to purchase" : "§7Maximum seven purchases per player."));
        inv.setItem(22, homeGuiItem(Material.BOOK, "§bBreezy+ subscriptions",
                "§7Breezy+ +9 homes — $2.49/month",
                "§7Breezy++ +27 homes — $4.99/month",
                "§7Breezy+++ +90 homes — $8.49/month",
                "§7Manage subscriptions on the website."));
        player.openInventory(inv);
        return true;
    }

    private static final class HomeShopHolder implements org.bukkit.inventory.InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }

    @EventHandler public void homeShopDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof HomeShopHolder) event.setCancelled(true);
    }

    @EventHandler public void homeShopClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof HomeShopHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !event.isLeftClick()) return;
        if (event.getRawSlot() != 13) return;
        int amount = 1;
        UUID uuid = player.getUniqueId();
        int bought = purchasedHomeBonus(uuid);
        if (bought + amount > 7) { player.sendMessage("§cYou can purchase a maximum of seven home upgrades."); return; }
        int cost = amount * 150;
        int balance = mangcoins.getOrDefault(uuid, 0);
        if (balance < cost) { player.sendMessage("§cYou need " + cost + " Mangcoins for this upgrade."); return; }
        int oldBalance = balance;
        String path = "home-upgrades." + uuid;
        int oldBought = bought;
        mangcoins.put(uuid, balance - cost);
        mangcoinsConfig.set(path, bought + amount);
        if (!saveMangcoins()) {
            mangcoins.put(uuid, oldBalance);
            mangcoinsConfig.set(path, oldBought == 0 ? null : oldBought);
            player.sendMessage("§cPurchase failed: your balance could not be saved.");
            return;
        }
        player.sendMessage("§aPurchased " + amount + " permanent home slot(s) for " + cost + " Mangcoins!");
        homeShopCommand(player);
    }

    private void expireSubscriptionHomes(UUID uuid) {
        String root = uuid + ".homes";
        ConfigurationSection section = homes.getConfigurationSection(root);
        if (section == null) return;
        List<String> subscriptionHomes = new ArrayList<>();
        int permanentCount = 0;
        for (String name : section.getKeys(false)) {
            if (homes.getBoolean(root + "." + name + ".subscription-slot", false)) subscriptionHomes.add(name);
            else permanentCount++;
        }
        Collections.sort(subscriptionHomes);
        int keepAsPermanent = Math.max(0, permanentHomeLimit(uuid) - permanentCount);
        boolean changed = false;
        for (int i = 0; i < subscriptionHomes.size(); i++) {
            String name = subscriptionHomes.get(i);
            if (i < keepAsPermanent) {
                homes.set(root + "." + name + ".subscription-slot", false);
            } else {
                homes.set(root + "." + name, null);
            }
            changed = true;
        }
        if (changed) {
            saveHomes();
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) online.sendMessage("§eYour Breezy+ subscription expired. Subscription-only homes were removed; any slots covered by permanent upgrades were kept.");
        }
    }

    private boolean setHomeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length > 1) { player.sendMessage("Usage: /sethome [name]"); return true; }
        if (isSpawnSafe(player.getLocation())) { player.sendMessage("You cannot set a home inside the spawn safe zone."); return true; }
        String name = args.length == 0 ? "home" : args[0].toLowerCase();
        if (!name.matches("[a-z0-9_-]{1,16}")) { player.sendMessage("Home names can use letters, numbers, _ and - (max 16)."); return true; }
        UUID uuid = player.getUniqueId();
        if (subscriptionHomeBonus(uuid) == 0) expireSubscriptionHomes(uuid);
        String root = uuid + ".homes";
        ConfigurationSection section = homes.getConfigurationSection(root);
        boolean replacing = section != null && section.contains(name);
        int count = section == null ? 0 : section.getKeys(false).size();
        int limit = homeLimit(uuid);
        if (!replacing && count >= limit) {
            player.sendMessage("§cYou have reached your home limit (" + count + "/" + limit + "). Upgrade with /homeshop or Breezy+.");
            return true;
        }
        Location loc = player.getLocation();
        String home = root + "." + name;
        boolean subscriptionSlot = replacing
                ? homes.getBoolean(home + ".subscription-slot", false)
                : count >= permanentHomeLimit(uuid);
        homes.set(home + ".world", loc.getWorld().getName());
        homes.set(home + ".x", loc.getX());
        homes.set(home + ".y", loc.getY());
        homes.set(home + ".z", loc.getZ());
        homes.set(home + ".yaw", loc.getYaw());
        homes.set(home + ".pitch", loc.getPitch());
        homes.set(home + ".subscription-slot", subscriptionSlot);
        saveHomes();
        player.sendMessage("Saved home '" + name + "' (" + (count + (replacing ? 0 : 1)) + "/" + limit + ").");
        return true;
    }


    /** Opens the Java-native homes screen. Bedrock clients keep the inventory fallback. */
    private void openHomesDialog(Player player) {
        ConfigurationSection section = homes.getConfigurationSection(player.getUniqueId() + ".homes");
        List<HomesDialogService.HomeEntry> entries = new ArrayList<>();
        if (section != null) {
            List<String> names = new ArrayList<>(section.getKeys(false));
            Collections.sort(names);
            for (String name : names) {
                String root = player.getUniqueId() + ".homes." + name;
                entries.add(new HomesDialogService.HomeEntry(name,
                        homes.getString(root + ".world", "unknown"),
                        homes.getDouble(root + ".x"), homes.getDouble(root + ".y"), homes.getDouble(root + ".z"),
                        homes.getBoolean(root + ".subscription-slot", false)));
            }
        }
        new HomesDialogService().open(player, entries, homeLimit(player.getUniqueId()),
                permanentHomeLimit(player.getUniqueId()), subscriptionHomeBonus(player.getUniqueId()));
    }

    private boolean homeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (inCombat(player)) { player.sendMessage("You cannot teleport while combat-tagged."); return true; }
        if (args.length == 0) { if (settingsDialogs.isBedrock(player)) openHomesGui(player, false, ""); else openHomesDialog(player); return true; }
        if (args.length == 2 && args[0].equalsIgnoreCase("manage")) {
            String name = args[1].toLowerCase(Locale.ROOT);
            String root = player.getUniqueId() + ".homes." + name;
            if (!homes.contains(root + ".world")) { player.sendMessage("§cThat home does not exist."); return true; }
            World world = Bukkit.getWorld(homes.getString(root + ".world", ""));
            if (world == null) { player.sendMessage("§cThat home's world is unavailable."); return true; }
            HomesDialogService.HomeEntry entry = new HomesDialogService.HomeEntry(name, world.getName(),
                    homes.getDouble(root + ".x"), homes.getDouble(root + ".y"), homes.getDouble(root + ".z"),
                    homes.getBoolean(root + ".subscription-slot", false));
            new HomesDialogService().openDetails(player, entry);
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("deleteconfirm")) {
            String name = args[1].toLowerCase(Locale.ROOT);
            if (!homes.contains(player.getUniqueId() + ".homes." + name + ".world")) {
                player.sendMessage("§cThat home does not exist."); return true;
            }
            new HomesDialogService().openDeleteConfirmation(player, name);
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("renameprompt")) {
            String name = args[1].toLowerCase(Locale.ROOT);
            if (!homes.contains(player.getUniqueId() + ".homes." + name + ".world")) {
                player.sendMessage("§cThat home does not exist."); return true;
            }
            GuiCreationDraft draft = new GuiCreationDraft("homerename");
            draft.stage = 4;
            draft.homeName = name;
            pendingGuiCreations.put(player.getUniqueId(), draft);
            player.sendMessage("§eType the new name for §f" + name
                    + "§e in chat (1-24 letters, numbers, _ or -). Type cancel to go back.");
            return true;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("rename")) {
            String oldName = args[1].toLowerCase(Locale.ROOT), newName = args[2].toLowerCase(Locale.ROOT);
            if (!newName.matches("[a-z0-9_-]{1,24}")) { player.sendMessage("§cUse 1-24 letters, numbers, _ or -."); return true; }
            String base = player.getUniqueId() + ".homes.";
            if (!homes.contains(base + oldName + ".world")) { player.sendMessage("§cThat home does not exist."); return true; }
            if (homes.contains(base + newName)) { player.sendMessage("§cThat name is already used."); return true; }
            Map<String, Object> data = homes.getConfigurationSection(base + oldName).getValues(false);
            homes.createSection(base + newName, data);
            homes.set(base + oldName, null);
            saveHomes();
            player.sendMessage("§aRenamed " + oldName + " to " + newName + ".");
            return true;
        }
        if (args.length > 1) { player.sendMessage("Usage: /home [name] or /home rename <old> <new>"); return true; }
        String name = args.length == 0 ? "home" : args[0].toLowerCase();
        String root = player.getUniqueId() + ".homes." + name;
        if (!homes.contains(root + ".world")) { player.sendMessage("That home does not exist."); return true; }
        if (homes.getBoolean(root + ".subscription-slot", false) && subscriptionHomeBonus(player.getUniqueId()) == 0) {
            expireSubscriptionHomes(player.getUniqueId());
            player.sendMessage("§cThat home used an expired Breezy+ slot and is no longer available.");
            return true;
        }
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

    private static final class HomesGui implements org.bukkit.inventory.InventoryHolder {
        final boolean confirm;
        final boolean details;
        final String name;
        final int page;
        final java.util.Map<Integer,String> slots = new java.util.HashMap<>();
        HomesGui(boolean confirm, String name, int page) { this(confirm, false, name, page); }
        HomesGui(boolean confirm, boolean details, String name, int page) {
            this.confirm=confirm; this.details=details; this.name=name; this.page=page;
        }
        @Override public Inventory getInventory() { return null; }
    }

    private ItemStack homeGuiItem(Material material, String title, String... lore) {
        ItemStack item=new ItemStack(material);
        ItemMeta meta=item.getItemMeta();
        meta.setDisplayName(title);
        meta.setLore(java.util.Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private void openHomesGui(Player p, boolean confirm, String name) {
        openHomesGui(p, confirm, name, 0);
    }

    private void openHomesGui(Player p, boolean confirm, String name, int page) {
        HomesGui holder = new HomesGui(confirm, name, page);
        Inventory inv = Bukkit.createInventory(holder, 54, confirm ? "§8Delete home?" : "§8Your Homes");
        ItemStack border = homeGuiItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, border);
        if (confirm) {
            inv.setItem(20, homeGuiItem(Material.LIME_WOOL, "§aConfirm delete", "§7Delete " + name));
            inv.setItem(24, homeGuiItem(Material.RED_WOOL, "§cCancel"));
        } else {
            ConfigurationSection section = homes.getConfigurationSection(p.getUniqueId() + ".homes");
            List<String> names = section == null ? new ArrayList<>() : new ArrayList<>(section.getKeys(false));
            Collections.sort(names);
            int[] slots = {10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34};
            int pages = Math.max(1, (names.size() + slots.length - 1) / slots.length);
            int safePage = Math.max(0, Math.min(page, pages - 1));
            holder = new HomesGui(false, "", safePage);
            inv = Bukkit.createInventory(holder, 54, "§8Your Homes §7(" + (safePage + 1) + "/" + pages + ")");
            for (int i = 0; i < 54; i++) inv.setItem(i, border);
            int begin = safePage * slots.length;
            for (int i = begin; i < Math.min(names.size(), begin + slots.length); i++) {
                String n = names.get(i);
                int slot = slots[i - begin];
                holder.slots.put(slot, n);
                boolean subscription = homes.getBoolean(p.getUniqueId() + ".homes." + n + ".subscription-slot", false);
                inv.setItem(slot, homeGuiItem(Material.RED_BED, "§e" + n,
                        "§7World: " + homes.getString(p.getUniqueId() + ".homes." + n + ".world", "unknown"),
                        subscription ? "§dBreezy+ slot" : "§aPermanent slot",
                        "§aLeft click: teleport", "§cRight click: delete", "§eShift + left click: rename"));
            }
            inv.setItem(4, homeGuiItem(Material.MAP, "§6Homes: " + names.size() + "/" + homeLimit(p.getUniqueId()),
                    "§7Permanent limit: " + permanentHomeLimit(p.getUniqueId()),
                    "§7Subscription slots: " + subscriptionHomeBonus(p.getUniqueId())));
            inv.setItem(49, homeGuiItem(names.size() < homeLimit(p.getUniqueId()) ? Material.LIME_DYE : Material.GRAY_DYE,
                    "§aCreate home", "§7" + names.size() + "/" + homeLimit(p.getUniqueId()), "§7Saves your current location."));
            if (safePage > 0) inv.setItem(45, homeGuiItem(Material.ARROW, "§ePrevious page"));
            if (safePage + 1 < pages) inv.setItem(53, homeGuiItem(Material.ARROW, "§eNext page"));
        }
        p.openInventory(inv);
    }

    private void openHomeDetailsGui(Player p, String name, int page) {
        String root = p.getUniqueId() + ".homes." + name;
        if (!homes.contains(root + ".world")) {
            p.sendMessage("§cThat home does not exist.");
            openHomesGui(p, false, "", page);
            return;
        }
        String world = homes.getString(root + ".world", "unknown");
        boolean subscription = homes.getBoolean(root + ".subscription-slot", false);
        HomesGui holder = new HomesGui(false, true, name, page);
        Inventory inv = Bukkit.createInventory(holder, 54, "§8Home: " + name);
        ItemStack border = homeGuiItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, border);
        inv.setItem(20, homeGuiItem(Material.ENDER_PEARL, "§a✦ Teleport",
                "§7Travel to " + name, "§73-second delay; cancels in combat."));
        inv.setItem(22, homeGuiItem(Material.RED_BED, "§e§l" + name,
                "§7World: " + world,
                "§7X: " + homes.getDouble(root + ".x") + "  Y: " + homes.getDouble(root + ".y")
                        + "  Z: " + homes.getDouble(root + ".z"),
                subscription ? "§dBreezy+ slot" : "§aPermanent slot"));
        inv.setItem(24, homeGuiItem(Material.NAME_TAG, "§b✎ Rename",
                "§7Choose a new name for this home."));
        inv.setItem(31, homeGuiItem(Material.TNT, "§c✕ Delete",
                "§7You will be asked to confirm."));
        inv.setItem(49, homeGuiItem(Material.ARROW, "§7← Back to homes"));
        p.openInventory(inv);
    }

    @EventHandler public void homesGuiClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof HomesGui h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= e.getInventory().getSize()) return;
        if (h.details) {
            if (!e.isLeftClick()) return;
            if (slot == 20) {
                p.closeInventory();
                homeCommand(p, new String[]{h.name});
            } else if (slot == 24) {
                GuiCreationDraft draft = new GuiCreationDraft("homerename");
                draft.stage = 4;
                draft.homeName = h.name;
                pendingGuiCreations.put(p.getUniqueId(), draft);
                p.closeInventory();
                p.sendMessage("§eEnter a new name for §f" + h.name
                        + "§e (1-24 letters, numbers, _ or -). Type cancel to go back.");
            } else if (slot == 31) {
                openHomesGui(p, true, h.name, h.page);
            } else if (slot == 49) {
                openHomesGui(p, false, "", h.page);
            }
            return;
        }
        if (h.confirm) {
            if (!e.isLeftClick()) return;
            if (slot == 20) { deleteHomeCommand(p, new String[]{h.name}); openHomesGui(p, false, "", h.page); }
            else if (slot == 24) openHomeDetailsGui(p, h.name, h.page);
            return;
        }
        if (slot == 49 && e.isLeftClick()) {
            ConfigurationSection section = homes.getConfigurationSection(p.getUniqueId() + ".homes");
            int count = section == null ? 0 : section.getKeys(false).size();
            if (count >= homeLimit(p.getUniqueId())) { p.sendMessage("§cYou have reached your home limit."); return; }
            int n = 1;
            while (section != null && section.contains("home" + n)) n++;
            setHomeCommand(p, new String[]{"home" + n});
            openHomesGui(p, false, "", h.page);
            return;
        }
        if (slot == 45 && e.isLeftClick() && h.page > 0) { openHomesGui(p, false, "", h.page - 1); return; }
        if (slot == 53 && e.isLeftClick()) { openHomesGui(p, false, "", h.page + 1); return; }
        String name = h.slots.get(slot);
        if (name == null || !e.isLeftClick()) return;
        openHomeDetailsGui(p, name, h.page);
    }

    @EventHandler public void homesGuiDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if(e.getInventory().getHolder() instanceof HomesGui) e.setCancelled(true);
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

    private boolean rtpCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        if (!player.hasPermission("breezycore.rtp")) {
            player.sendMessage("§cNo permission.");
            return true;
        }
        World world = player.getWorld();
        var border = world.getWorldBorder();
        Location center = border.getCenter();
        double half = border.getSize() / 2.0 - 2;
        if (half < 5000) {
            player.sendMessage("§cWorld border is too small for RTP.");
            return true;
        }
        player.sendMessage("§eFinding a random location...");
        findRtp(player, world, center, half, 0);
        return true;
    }

    private void findRtp(Player player, World world, Location center, double half, int attempt) {
        if (!player.isOnline() || player.getWorld() != world) return;
        if (attempt >= 24) {
            player.sendMessage("§cNo safe location found. Try again.");
            return;
        }
        var random = ThreadLocalRandom.current();
        int x = (int) Math.floor(center.getX() + random.nextDouble(-half, half));
        int z = (int) Math.floor(center.getZ() + random.nextDouble(-half, half));
        if (Math.hypot(x - world.getSpawnLocation().getX(), z - world.getSpawnLocation().getZ()) < 5000) {
            findRtp(player, world, center, half, attempt + 1);
            return;
        }
        world.getChunkAtAsync(x >> 4, z >> 4, true).whenComplete((chunk, error) ->
            Bukkit.getScheduler().runTask(this, () -> {
                if (!player.isOnline() || player.getWorld() != world) return;
                if (error == null && chunk != null) {
                    int y = world.getHighestBlockYAt(x, z);
                    if (y >= world.getMinHeight() && y + 2 < world.getMaxHeight()) {
                        var ground = world.getBlockAt(x, y, z);
                        var feet = world.getBlockAt(x, y + 1, z);
                        var head = world.getBlockAt(x, y + 2, z);
                        Location dest = new Location(world, x + 0.5, y + 1, z + 0.5);
                        if (ground.getType().isSolid() && feet.getType().isAir() && head.getType().isAir()
                            && !Set.of(Material.LAVA, Material.MAGMA_BLOCK, Material.CACTUS, Material.CAMPFIRE,
                                Material.SOUL_CAMPFIRE, Material.POWDER_SNOW, Material.FIRE, Material.SOUL_FIRE,
                                Material.SWEET_BERRY_BUSH, Material.WITHER_ROSE).contains(ground.getType())
                            && world.getWorldBorder().isInside(dest)) {
                            if (player.teleport(dest)) player.sendMessage("§aTeleported to a random location.");
                            return;
                        }
                    }
                }
                findRtp(player, world, center, half, attempt + 1);
            }));
    }

    private boolean spawnCommand(CommandSender sender, String[] args) {
        if (args.length > 0) {
            if (!sender.hasPermission("breezycore.bait.admin")) { sender.sendMessage("§cNo permission."); return true; }
            String type = args[0].toLowerCase(Locale.ROOT);
            Set<String> types = Set.of("player", "base", "spawner", "diamonds", "vault", "netherite", "chamber", "supply");
            if (!types.contains(type)) { sender.sendMessage("§cTypes: player, base, spawner, diamonds, vault, netherite, chamber, supply"); return true; }
            boolean oreAmount = type.equals("diamonds") || type.equals("netherite");
            int amount = oreAmount ? 10 : 1;
            Player target = sender instanceof Player p ? p : null;
            if (oreAmount) {
                if (args.length >= 2) {
                    try { amount = Integer.parseInt(args[1]); }
                    catch (NumberFormatException ignored) { sender.sendMessage("§cAmount must be a number from 1 to 10."); return true; }
                }
                if (amount < 1 || amount > 10 || args.length > 3) { sender.sendMessage("§cUsage: /spawn " + type + " [amount 1-10] [online-player]"); return true; }
                if (args.length == 3) target = Bukkit.getPlayerExact(args[2]);
            } else {
                if (args.length > 2) { sender.sendMessage("§cUsage: /spawn <player|base|spawner|vault|chamber|supply> [online-player]"); return true; }
                if (args.length == 2) target = Bukkit.getPlayerExact(args[1]);
            }
            if (target == null) { sender.sendMessage("§cSpecify an online player: /spawn <type> [amount] [online-player]"); return true; }
            if (type.equals("diamonds") && target.getWorld().getEnvironment() != World.Environment.NORMAL) {
                sender.sendMessage("§cDeepslate diamond ore bait must be spawned in the Overworld."); return true;
            }
            if (type.equals("netherite") && target.getWorld().getEnvironment() != World.Environment.NETHER) {
                sender.sendMessage("§cAncient debris bait must be spawned in the Nether."); return true;
            }
            if (type.equals("player")) {
                if (fakePlayerNpcs == null) {
                    sender.sendMessage("§cFake player NPCs require ProtocolLib to be installed and enabled.");
                    return true;
                }
                Location npcLocation = findBaitPlayerLocation(target);
                if (npcLocation == null) {
                    sender.sendMessage("§cCouldn't find safe natural ground for a fake player near " + target.getName() + ".");
                    return true;
                }
                fakePlayerNpcs.spawn(npcLocation, target);
                recordBaitEvent(target, type, "FAKE_PLAYER_NPC_SPAWNED");
                sender.sendMessage("§aSpawned a fake player NPC near " + target.getName() + ".");
                if (!sender.equals(target)) target.sendMessage("§eSomeone appeared nearby.");
                return true;
            }
            int radius = type.equals("base") ? 5 : type.equals("chamber") ? 3 : (type.equals("spawner") || oreAmount || type.equals("supply") || type.equals("vault")) ? 0 : 2;
            // Ore discoveries are centered on the target's exact current block,
            // rather than being placed several blocks ahead like other bait.
            Location discovery = oreAmount
                    ? target.getLocation().getBlock().getLocation()
                    : findBaitLocation(target, radius);
            if (discovery == null) { sender.sendMessage("§cCouldn't find enough natural space to place the " + type + " near " + target.getName() + "."); return true; }
            boolean built = buildBaitDiscovery(type, discovery, amount);
            if (!built) { sender.sendMessage("§cThe " + type + " could not be generated."); return true; }
            recordBaitEvent(target, type, "WORLD_DISCOVERY_BUILT");
            sender.sendMessage("§aGenerated " + (oreAmount ? amount + " " + (type.equals("diamonds") ? "diamond ore" : "ancient debris") + " block(s)" : "a real " + type + " discovery") + " near " + target.getName() + ".");
            if (!sender.equals(target)) target.sendMessage("§eA suspicious " + type + " discovery appeared nearby.");
            return true;
        }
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

    private Location findBaitPlayerLocation(Player target) {
        Location base = target.getLocation();
        Vector direction = base.getDirection().setY(0).normalize();
        if (direction.lengthSquared() < 0.01) direction = new Vector(0, 0, 1);
        World world = target.getWorld();
        for (int verticalOffset : new int[]{0, 1, -1, 2, -2, 3, -3}) {
            int y = base.getBlockY() + verticalOffset;
            if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()) continue;
            for (int distance = 7; distance <= 12; distance++) {
                Location candidate = base.clone().add(direction.clone().multiply(distance));
                int x = candidate.getBlockX(), z = candidate.getBlockZ();
                Block floor = world.getBlockAt(x, y - 1, z);
                Block feet = world.getBlockAt(x, y, z);
                Block head = world.getBlockAt(x, y + 1, z);
                if (!isNaturalNpcTerrain(floor) || !isNaturalNpcTerrain(feet) || !isNaturalNpcTerrain(head)) continue;
                if (!floor.getType().isSolid() || floor.isLiquid()) continue;
                if (feet.getState() instanceof TileState || head.getState() instanceof TileState) continue;
                feet.setType(Material.AIR, false);
                head.setType(Material.AIR, false);
                return new Location(world, x + 0.5, y, z + 0.5, base.getYaw(), 0);
            }
        }
        return null;
    }

    private boolean isNaturalNpcTerrain(Block block) {
        Material material = block.getType();
        return material.isAir() || material == Material.STONE || material == Material.DEEPSLATE
                || material == Material.TUFF || material == Material.ANDESITE || material == Material.DIORITE
                || material == Material.GRANITE || material == Material.DIRT || material == Material.COARSE_DIRT
                || material == Material.ROOTED_DIRT || material == Material.GRAVEL || material == Material.SAND
                || material == Material.RED_SAND || material == Material.SANDSTONE || material == Material.RED_SANDSTONE
                || material == Material.NETHERRACK || material == Material.BASALT || material == Material.BLACKSTONE
                || material == Material.END_STONE;
    }

    private Location findBaitLocation(Player target, int radius) {
        Location base = target.getLocation().clone();
        Vector direction = base.getDirection().setY(0).normalize();
        if (direction.lengthSquared() < 0.01) direction = new Vector(0, 0, 1);
        int height = radius == 0 ? 0 : radius == 5 ? 5 : 4;
        int targetY = base.getBlockY();

        // Discoveries are intentionally carved into the terrain. Search nearby
        // underground elevations, then clear the full build volume so the
        // generated structure can replace stone, deepslate and other blocks.
        for (int verticalOffset : new int[]{0, 1, -1, 2, -2, 3, -3}) {
            int y = targetY + verticalOffset;
            if (y < target.getWorld().getMinHeight() + 2 || y + height >= target.getWorld().getMaxHeight()) continue;
            for (int distance = Math.max(7, radius + 2); distance <= Math.max(12, radius + 7); distance++) {
                Location candidate = base.clone().add(direction.clone().multiply(distance));
                int x = candidate.getBlockX();
                int z = candidate.getBlockZ();

                // Avoid carving into protected regions or any non-natural
                // containers/blocks; only natural terrain is replaceable.
                boolean replaceable = true;
                for (int dx = -radius; dx <= radius && replaceable; dx++) {
                    for (int dz = -radius; dz <= radius && replaceable; dz++) {
                        for (int dy = 0; dy <= height; dy++) {
                            Block block = target.getWorld().getBlockAt(x + dx, y + dy, z + dz);
                            Material material = block.getType();
                            if (block.getState() instanceof org.bukkit.block.TileState
                                    || !(material == Material.STONE || material == Material.DEEPSLATE
                                    || material == Material.TUFF || material == Material.ANDESITE
                                    || material == Material.DIORITE || material == Material.GRANITE
                                    || material == Material.CALCITE || material == Material.DRIPSTONE_BLOCK
                                    || material == Material.DIRT || material == Material.COARSE_DIRT
                                    || material == Material.ROOTED_DIRT || material == Material.GRAVEL
                                    || material == Material.SAND || material == Material.RED_SAND
                                    || material == Material.SANDSTONE || material == Material.RED_SANDSTONE
                                    || material == Material.NETHERRACK || material == Material.BASALT
                                    || material == Material.BLACKSTONE || material == Material.END_STONE
                                    || material.isAir())) {
                                replaceable = false;
                                break;
                            }
                        }
                    }
                }
                if (!replaceable) continue;

                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        for (int dy = 0; dy <= height; dy++) {
                            target.getWorld().getBlockAt(x + dx, y + dy, z + dz).setType(Material.AIR, false);
                        }
                    }
                }
                return new Location(target.getWorld(), x, y, z);
            }
        }
        return null;
    }

    private boolean buildBaitDiscovery(String type, Location at, int amount) {
        World world = at.getWorld();
        if (world == null) return false;
        int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
        if (type.equals("diamonds") || type.equals("netherite")) {
            Material ore = type.equals("diamonds") ? Material.DEEPSLATE_DIAMOND_ORE : Material.ANCIENT_DEBRIS;
            List<Block> candidates = new ArrayList<>();
            for (int dy = -6; dy <= 6; dy++) {
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dz = -6; dz <= 6; dz++) {
                        Block candidate = world.getBlockAt(x + dx, y + dy, z + dz);
                        Material existing = candidate.getType();
                        if (candidate.getState() instanceof TileState || !existing.isSolid()) continue;
                        boolean natural = type.equals("diamonds")
                                ? Set.of(Material.STONE, Material.DEEPSLATE, Material.TUFF, Material.ANDESITE,
                                    Material.DIORITE, Material.GRANITE, Material.CALCITE, Material.DRIPSTONE_BLOCK).contains(existing)
                                : Set.of(Material.NETHERRACK, Material.BASALT, Material.BLACKSTONE).contains(existing);
                        if (natural) candidates.add(candidate);
                    }
                }
            }
            if (candidates.size() < amount) return false;
            candidates.sort(java.util.Comparator.comparingInt(block ->
                    Math.abs(block.getX() - x) + Math.abs(block.getY() - y) + Math.abs(block.getZ() - z)));
            for (int i = 0; i < amount; i++) candidates.get(i).setType(ore, false);
            return true;
        }
        if (type.equals("player")) return false;
        if (type.equals("spawner")) {
            Block block = world.getBlockAt(x, y, z);
            block.setType(Material.SPAWNER, true);
            if (block.getState() instanceof CreatureSpawner spawner) {
                spawner.setSpawnedType(org.bukkit.entity.EntityType.ZOMBIE);
                spawner.setDelay(200); spawner.setMinSpawnDelay(200); spawner.setMaxSpawnDelay(400);
                spawner.update(true, true);
                return true;
            }
            return false;
        }
        if (type.equals("base")) {
            // Compact abandoned wooden base: solid floor, enclosed walls, roof, windows and two loot chests.
            for (int dx=-3; dx<=3; dx++) for (int dz=-3; dz<=3; dz++) {
                world.getBlockAt(x+dx,y-1,z+dz).setType(Material.SPRUCE_PLANKS, false);
                world.getBlockAt(x+dx,y+4,z+dz).setType(Material.SPRUCE_PLANKS, false);
            }
            for (int dy=0; dy<4; dy++) for (int dx=-3; dx<=3; dx++) for (int dz=-3; dz<=3; dz++) {
                if (Math.abs(dx)!=3 && Math.abs(dz)!=3) continue;
                if (dy==0 && dx==0 && dz==3) continue;
                Material wall = (dy==2 && (Math.abs(dx)==3 || Math.abs(dz)==3)) ? Material.GLASS_PANE : Material.SPRUCE_PLANKS;
                world.getBlockAt(x+dx,y+dy,z+dz).setType(wall, false);
            }
            world.getBlockAt(x,y,z+3).setType(Material.SPRUCE_DOOR, false);
            placeBaitContainer(world, x-2,y,z-2, Material.CHEST, "Abandoned Base Cache",
                    new ItemStack(Material.IRON_INGOT, 12), new ItemStack(Material.COOKED_BEEF, 8),
                    new ItemStack(Material.ARROW, 24), new ItemStack(Material.GOLD_INGOT, 5),
                    new ItemStack(Material.DIAMOND, 2));
            placeBaitContainer(world, x+2,y,z-2, Material.CHEST, "Abandoned Base Supplies",
                    new ItemStack(Material.OAK_PLANKS, 32), new ItemStack(Material.TORCH, 16),
                    new ItemStack(Material.COBBLESTONE, 48), new ItemStack(Material.BREAD, 12));
            return true;
        }
        if (type.equals("chamber")) {
            for (int dx=-2; dx<=2; dx++) for (int dz=-2; dz<=2; dz++) {
                world.getBlockAt(x+dx,y-1,z+dz).setType(Material.STONE_BRICKS, false);
                world.getBlockAt(x+dx,y+3,z+dz).setType(Material.STONE_BRICKS, false);
            }
            for (int dy=0; dy<3; dy++) for (int dx=-2; dx<=2; dx++) for (int dz=-2; dz<=2; dz++) {
                if (Math.abs(dx)!=2 && Math.abs(dz)!=2) continue;
                if (dy==0 && dx==0 && dz==2) continue;
                world.getBlockAt(x+dx,y+dy,z+dz).setType(Material.STONE_BRICKS, false);
            }
            world.getBlockAt(x,y,z+2).setType(Material.IRON_DOOR, false);
            placeBaitContainer(world,x,y,z,Material.CHEST,"Sealed Chamber Cache",
                    new ItemStack(Material.IRON_INGOT,16),new ItemStack(Material.GOLD_INGOT,8),
                    new ItemStack(Material.EXPERIENCE_BOTTLE,12),new ItemStack(Material.OBSIDIAN,16));
            return true;
        }
        Material container = type.equals("supply") || type.equals("netherite") ? Material.BARREL : Material.CHEST;
        String title = switch(type) {
            case "player" -> "Player Cache";
            case "diamonds" -> "Diamond Stash";
            case "vault" -> "Hidden Vault";
            case "netherite" -> "Netherite Cache";
            case "supply" -> "Abandoned Supply Drop";
            default -> "Discovery Cache";
        };
        List<ItemStack> loot = new ArrayList<>();
        switch(type) {
            case "player" -> { loot.add(new ItemStack(Material.IRON_INGOT,16)); loot.add(new ItemStack(Material.GOLD_INGOT,8)); loot.add(new ItemStack(Material.COOKED_BEEF,16)); loot.add(new ItemStack(Material.ARROW,32)); }
            case "diamonds", "netherite" -> { }
            case "vault" -> { loot.add(new ItemStack(Material.GOLD_INGOT,24)); loot.add(new ItemStack(Material.EMERALD,12)); loot.add(new ItemStack(Material.DIAMOND,8)); loot.add(new ItemStack(Material.EXPERIENCE_BOTTLE,16)); }
            case "supply" -> { loot.add(new ItemStack(Material.COOKED_BEEF,24)); loot.add(new ItemStack(Material.GOLDEN_CARROT,16)); loot.add(new ItemStack(Material.ARROW,32)); loot.add(new ItemStack(Material.OAK_PLANKS,32)); loot.add(new ItemStack(Material.TORCH,16)); }
            default -> loot.add(new ItemStack(Material.BREAD,8));
        }
        if (type.equals("vault")) {
            world.getBlockAt(x-1,y-1,z).setType(Material.GOLD_BLOCK,false);
            world.getBlockAt(x+1,y-1,z).setType(Material.GOLD_BLOCK,false);
            world.getBlockAt(x,y-1,z-1).setType(Material.GOLD_BLOCK,false);
            world.getBlockAt(x,y-1,z+1).setType(Material.GOLD_BLOCK,false);
        }
        placeBaitContainer(world,x,y,z,container,title,loot.toArray(new ItemStack[0]));
        return true;
    }

    private void placeBaitContainer(World world, int x, int y, int z, Material material, String title, ItemStack... loot) {
        Block block = world.getBlockAt(x,y,z);
        block.setType(material, false);
        org.bukkit.block.BlockState state = block.getState();
        if (state instanceof org.bukkit.block.Container container) {
            // Keep the vanilla container name (Chest / Barrel); bait labels belong in staff logs only.
            container.customName(null);
            container.update(true, false);
            org.bukkit.inventory.Inventory inventory = container.getInventory();
            for (ItemStack item : loot) inventory.addItem(item);
        }
    }

    private ItemStack createBaitItem(String type) {
        return createBaitItem(type, 1);
    }

    private ItemStack createBaitItem(String type, int amount) {
        Material material = switch (type) {
            case "player" -> Material.PLAYER_HEAD;
            case "base" -> Material.GRASS_BLOCK;
            case "spawner" -> Material.SPAWNER;
            case "diamonds" -> Material.DIAMOND;
            case "vault" -> Material.CHEST;
            case "netherite" -> Material.NETHERITE_INGOT;
            case "chamber" -> Material.BEDROCK;
            case "supply" -> Material.BARREL;
            default -> Material.PAPER;
        };
        String title = switch (type) {
            case "player" -> "§c§lPLAYER CACHE";
            case "base" -> "§6§lABANDONED BASE";
            case "spawner" -> "§5§lANCIENT SPAWNER";
            case "diamonds" -> "§b§lDIAMOND STASH";
            case "vault" -> "§6§lHIDDEN VAULT";
            case "netherite" -> "§8§lNETHERITE CACHE";
            case "chamber" -> "§c§lBEDROCK CHAMBER";
            case "supply" -> "§a§lABANDONED SUPPLY DROP";
            default -> "§f§lUNKNOWN DISCOVERY";
        };
        ItemStack item = new ItemStack(material, type.equals("diamonds") ? amount : 1);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(title));
        List<String> lore = new ArrayList<>();
        lore.add("§8Unverified discovery");
        switch (type) {
            case "diamonds" -> lore.add("§bReported amount: §f" + amount + " diamonds");
            case "vault" -> lore.add("§7Possible hidden storage coordinates");
            case "netherite" -> lore.add("§7Reported rare-material cache");
            case "chamber" -> lore.add("§7Suspicious underground chamber lead");
            case "supply" -> lore.add("§7Abandoned player supply drop");
            case "player" -> lore.add("§7Possible player stash");
            case "base" -> lore.add("§7Possible abandoned base");
            case "spawner" -> lore.add("§7Possible ancient spawner");
            default -> lore.add("§7Marked for temporary review");
        }
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(baitTypeKey, PersistentDataType.STRING, type);
        item.setItemMeta(meta);
        return item;
    }

    private String baitType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(baitTypeKey, PersistentDataType.STRING);
    }

    private void recordBaitEvent(Player player, String type, String action) {
        if (baitEvents == null) return;
        ConfigurationSection entries = baitEvents.getConfigurationSection("entries");
        int next = entries == null ? 0 : entries.getKeys(false).stream().mapToInt(key -> {
            try { return Integer.parseInt(key); } catch (NumberFormatException ignored) { return -1; }
        }).max().orElse(-1) + 1;
        String root = "entries." + next;
        Location at = player.getLocation();
        baitEvents.set(root + ".time", Instant.now().toString());
        baitEvents.set(root + ".player", player.getName());
        baitEvents.set(root + ".uuid", player.getUniqueId().toString());
        baitEvents.set(root + ".type", type);
        baitEvents.set(root + ".action", action);
        baitEvents.set(root + ".world", at.getWorld() == null ? "unknown" : at.getWorld().getName());
        baitEvents.set(root + ".x", at.getBlockX());
        baitEvents.set(root + ".y", at.getBlockY());
        baitEvents.set(root + ".z", at.getBlockZ());
        if (next >= 500) baitEvents.set("entries." + (next - 500), null);
        try { baitEvents.save(baitEventsFile); }
        catch (IOException exception) { getLogger().warning("Could not save bait event: " + exception.getMessage()); }
    }

    private boolean baitCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("breezycore.bait.admin")) { sender.sendMessage("§cNo permission."); return true; }
        if (args.length == 0) {
            sender.sendMessage("§eBait controls: §f/bait logs [player], /bait clear <player>, /bait spawn <type> [player]");
            return true;
        }
        if (args[0].equalsIgnoreCase("spawn")) {
            if (args.length < 2 || args.length > 4) {
                sender.sendMessage("§cUsage: /bait spawn <type> [amount] [online-player]");
                return true;
            }
            String[] spawnArgs = java.util.Arrays.copyOfRange(args, 1, args.length);
            return spawnCommand(sender, spawnArgs);
        }
        if (args[0].equalsIgnoreCase("clear") && args.length == 2) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) { sender.sendMessage("§cPlayer must be online."); return true; }
            int removed = 0;
            ItemStack[] contents = target.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                if (baitType(contents[i]) != null) { contents[i] = null; removed++; }
            }
            target.getInventory().setContents(contents);
            sender.sendMessage("§aRemoved " + removed + " bait item(s) from " + target.getName() + ".");
            return true;
        }
        if (args[0].equalsIgnoreCase("logs")) {
            String filter = args.length > 1 ? args[1] : null;
            sender.sendMessage("§6§lRecent bait interactions");
            ConfigurationSection entries = baitEvents.getConfigurationSection("entries");
            int shown = 0;
            if (entries != null) {
                List<String> keys = new ArrayList<>(entries.getKeys(false));
                keys.sort((a, b) -> Integer.compare(Integer.parseInt(b), Integer.parseInt(a)));
                for (String key : keys) {
                    String root = "entries." + key;
                    String name = baitEvents.getString(root + ".player", "unknown");
                    if (filter != null && !name.equalsIgnoreCase(filter)) continue;
                    sender.sendMessage("§7" + baitEvents.getString(root + ".time", "?") + " §f" + name
                            + " §8" + baitEvents.getString(root + ".action", "?") + " §d"
                            + baitEvents.getString(root + ".type", "?") + " §8@ "
                            + baitEvents.getString(root + ".world", "?") + " "
                            + baitEvents.getInt(root + ".x") + ", " + baitEvents.getInt(root + ".y") + ", " + baitEvents.getInt(root + ".z"));
                    if (++shown >= 12) break;
                }
            }
            if (shown == 0) sender.sendMessage("§7No matching bait events recorded.");
            sender.sendMessage("§8Logs are evidence for staff review, not an automatic ban trigger.");
            return true;
        }
        sender.sendMessage("§cUsage: /bait <logs [player]|clear <player>|spawn <type> [player]>");
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBaitPickup(org.bukkit.event.entity.EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        String type = baitType(event.getItem().getItemStack());
        if (type != null) recordBaitEvent(player, type, "PICKED_UP");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBaitUse(PlayerInteractEvent event) {
        String type = baitType(event.getItem());
        if (type == null) return;
        event.setCancelled(true);
        recordBaitEvent(event.getPlayer(), type, "USE_ATTEMPT");
        event.getPlayer().sendMessage("§cThis discovery is unstable and cannot be used.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBaitPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        String type = baitType(event.getItemInHand());
        if (type == null) return;
        event.setCancelled(true);
        recordBaitEvent(event.getPlayer(), type, "PLACE_ATTEMPT");
        event.getPlayer().sendMessage("§cThis discovery cannot be placed.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBaitInventoryMove(InventoryClickEvent event) {
        String type = baitType(event.getCurrentItem());
        if (type == null) type = baitType(event.getCursor());
        if (type == null) return;
        if (event.getAction() == org.bukkit.event.inventory.InventoryAction.MOVE_TO_OTHER_INVENTORY
                || (event.getClickedInventory() != null
                && event.getClickedInventory().getType() != org.bukkit.event.inventory.InventoryType.PLAYER)) {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player)
                recordBaitEvent(player, type, "CONTAINER_MOVE_ATTEMPT");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBaitInventoryDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        String type = baitType(event.getOldCursor());
        if (type == null) return;
        if (event.getInventory().getType() != org.bukkit.event.inventory.InventoryType.PLAYER) {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player)
                recordBaitEvent(player, type, "CONTAINER_DRAG_ATTEMPT");
        }
    }

    private boolean tpaCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player requester)) { sender.sendMessage("In-game only."); return true; }
        if (requester.hasMetadata("breezystaff-supervanish")) { requester.sendMessage("§cDisable /supervanish before using teleport requests."); return true; }
        if (inCombat(requester)) { requester.sendMessage("You cannot use teleport commands while combat-tagged."); return true; }
        if (args.length != 1) { requester.sendMessage("Usage: /tpa <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || target.equals(requester) || target.hasMetadata("breezystaff-supervanish")) { requester.sendMessage("That player is unavailable."); return true; }
        if (!social.getBoolean("settings." + target.getUniqueId() + ".tpa-enabled", true)) {
            requester.sendMessage("That player is not accepting teleport requests."); return true;
        }
        if (inCombat(target)) { requester.sendMessage("That player is combat-tagged."); return true; }
        TpaRequest request = new TpaRequest(requester.getUniqueId(), System.currentTimeMillis() + 60_000L, true);
        tpaRequests.put(target.getUniqueId(), request);
        requester.sendMessage("Teleport request sent to " + target.getName() + ".");
        if (social.getBoolean("settings." + target.getUniqueId() + ".tpauto", false)) {
            target.sendMessage(requester.getName() + "'s teleport request was automatically accepted by /tpauto.");
            tpaRequests.remove(target.getUniqueId());
            acceptTeleportRequest(target, request);
        } else {
            target.sendMessage(requester.getName() + " wants to teleport to you. Use /tpaccept or /tpdeny within 60 seconds.");
        }
        return true;
    }

    private boolean tpaHereCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player requester)) { sender.sendMessage("In-game only."); return true; }
        if (requester.hasMetadata("breezystaff-supervanish")) { requester.sendMessage("§cDisable /supervanish before using teleport requests."); return true; }
        if (inCombat(requester)) { requester.sendMessage("You cannot use teleport commands while combat-tagged."); return true; }
        if (args.length != 1) { requester.sendMessage("Usage: /tpahere <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || target.equals(requester) || target.hasMetadata("breezystaff-supervanish")) { requester.sendMessage("That player is unavailable."); return true; }
        if (!social.getBoolean("settings." + target.getUniqueId() + ".tpa-enabled", true)) {
            requester.sendMessage("That player is not accepting teleport requests."); return true;
        }
        if (inCombat(target)) { requester.sendMessage("That player is combat-tagged."); return true; }
        tpaRequests.put(target.getUniqueId(), new TpaRequest(requester.getUniqueId(), System.currentTimeMillis() + 60_000L, false));
        requester.sendMessage("Teleport-here request sent to " + target.getName() + ".");
        target.sendMessage(requester.getName() + " wants you to teleport to them. Use /tpaccept or /tpdeny within 60 seconds.");
        return true;
    }

    private boolean tpAutoCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        String path = "settings." + player.getUniqueId() + ".tpauto";
        boolean enabled = !social.getBoolean(path, false);
        social.set(path, enabled);
        saveSocial();
        player.sendMessage("§eAutomatic acceptance of §f/tpa §erequests: " + (enabled ? "§aON" : "§cOFF")
                + "§e. This does not affect §f/tpahere§e requests.");
        return true;
    }

    private void acceptTeleportRequest(Player target, TpaRequest request) {
        if (request == null || request.expiresAt() < System.currentTimeMillis()) {
            target.sendMessage("You have no active teleport requests.");
            return;
        }
        Player requester = Bukkit.getPlayer(request.requester());
        if (requester == null || requester.hasMetadata("breezystaff-supervanish") || inCombat(requester)) {
            target.sendMessage("The requester is unavailable or combat-tagged.");
            return;
        }
        target.sendMessage("Teleporting " + (request.requesterTeleports() ? requester.getName() : "you")
                + " in 3 seconds.");
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!target.isOnline() || !requester.isOnline() || inCombat(target) || inCombat(requester)) {
                if (target.isOnline()) target.sendMessage("Teleport cancelled.");
                if (requester.isOnline()) requester.sendMessage("Teleport cancelled.");
                return;
            }
            Player moving = request.requesterTeleports() ? requester : target;
            Player destination = request.requesterTeleports() ? target : requester;
            moving.teleport(destination.getLocation());
            moving.sendMessage("Teleport request accepted.");
        }, 60L);
    }

    private boolean tpAcceptCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player target)) { sender.sendMessage("In-game only."); return true; }
        if (inCombat(target)) { target.sendMessage("You cannot use teleport commands while combat-tagged."); return true; }
        TpaRequest request = tpaRequests.get(target.getUniqueId());
        if (request == null || request.expiresAt() < System.currentTimeMillis()) {
            tpaRequests.remove(target.getUniqueId());
            target.sendMessage("You have no active teleport requests."); return true;
        }
        if (args.length == 0 || !args[0].equalsIgnoreCase("confirm")) {
            Player requester = Bukkit.getPlayer(request.requester());
            if (requester == null) {
                tpaRequests.remove(target.getUniqueId());
                target.sendMessage("The requester is no longer online.");
                return true;
            }
            teleportConfirmationGuis.open(target, requester,
                    () -> {
                        tpaRequests.remove(target.getUniqueId());
                        acceptTeleportRequest(target, request);
                    },
                    () -> tpDenyCommand(target));
            return true;
        }
        tpaRequests.remove(target.getUniqueId());
        acceptTeleportRequest(target, request);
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

    private static final class FriendsGuiHolder implements InventoryHolder {
        final Map<Integer, String> online = new HashMap<>(), requests = new HashMap<>(),
                friends = new HashMap<>(), blocked = new HashMap<>();
        @Override public Inventory getInventory() { return null; }
    }

    private ItemStack friendHead(UUID id, String title, List<String> lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        org.bukkit.inventory.meta.SkullMeta meta = (org.bukkit.inventory.meta.SkullMeta) head.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
            meta.setDisplayName(title);
            meta.setLore(lore);
            head.setItemMeta(meta);
        }
        return head;
    }

    private void openFriendsGui(Player player) {
        FriendsGuiHolder holder = new FriendsGuiHolder();
        Inventory inventory = Bukkit.createInventory(holder, 54, "§8✦ Friends & Social");
        ItemStack filler = settingItem(Material.BLACK_STAINED_GLASS_PANE, "§0 ", " ");
        for (int i = 0; i < 54; i++) inventory.setItem(i, filler);
        inventory.setItem(4, settingItem(Material.NETHER_STAR, "§b§lFRIENDS",
                "§7Requests, friends and blocked players"));
        int[] onlineSlots = {10,11,12,13,14,15,16};
        int[] requestSlots = {19,20,21,22,23,24,25};
        int[] friendSlots = {28,29,30,31,32,33,34};
        int[] blockedSlots = {37,38,39,40,41,42,43};
        inventory.setItem(9, settingItem(Material.LIME_DYE, "§a§lONLINE PLAYERS", "§7Left: send request", "§7Right: block"));
        inventory.setItem(18, settingItem(Material.WRITABLE_BOOK, "§e§lFOLLOW REQUESTS", "§7Left: accept + add", "§7Right: deny"));
        inventory.setItem(27, settingItem(Material.PLAYER_HEAD, "§b§lFOLLOWING / FRIENDS", "§7Left: /tpa", "§7Right: remove"));
        inventory.setItem(36, settingItem(Material.BARRIER, "§c§lBLOCKED", "§7Left: unblock"));
        Set<String> friendIds = new HashSet<>(social.getStringList("friends." + player.getUniqueId()));
        Set<String> blockedIds = new HashSet<>(social.getStringList("blocked." + player.getUniqueId()));
        List<? extends Player> onlinePlayers = Bukkit.getOnlinePlayers().stream().filter(other -> !other.equals(player))
                .filter(other -> !friendIds.contains(other.getUniqueId().toString()))
                .filter(other -> !blockedIds.contains(other.getUniqueId().toString()))
                .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER)).toList();
        for (int i = 0; i < Math.min(onlineSlots.length, onlinePlayers.size()); i++) {
            Player target = onlinePlayers.get(i); int slot = onlineSlots[i];
            holder.online.put(slot, target.getUniqueId().toString());
            inventory.setItem(slot, friendHead(target.getUniqueId(), "§a" + target.getName(),
                    List.of("§7Online", "§eLeft: friend request", "§cRight: block")));
        }
        List<String> incoming = social.getStringList("requests." + player.getUniqueId());
        for (int i = 0; i < Math.min(requestSlots.length, incoming.size()); i++) try {
            UUID id = UUID.fromString(incoming.get(i)); OfflinePlayer target = Bukkit.getOfflinePlayer(id);
            int slot = requestSlots[i]; holder.requests.put(slot, id.toString());
            inventory.setItem(slot, friendHead(id, "§e" + (target.getName() == null ? "Unknown" : target.getName()),
                    List.of("§7Incoming follow request", "§aLeft: accept + add", "§cRight: deny")));
        } catch (IllegalArgumentException ignored) {}
        List<String> friendList = social.getStringList("friends." + player.getUniqueId());
        for (int i = 0; i < Math.min(friendSlots.length, friendList.size()); i++) try {
            UUID id = UUID.fromString(friendList.get(i)); OfflinePlayer target = Bukkit.getOfflinePlayer(id);
            Player online = Bukkit.getPlayer(id); int slot = friendSlots[i];
            holder.friends.put(slot, id.toString());
            inventory.setItem(slot, friendHead(id, (online == null ? "§7" : "§a") + (target.getName() == null ? "Unknown" : target.getName()),
                    List.of(online == null ? "§7Offline" : "§aOnline", "§eLeft: teleport request", "§cRight: remove")));
        } catch (IllegalArgumentException ignored) {}
        List<String> blockedList = social.getStringList("blocked." + player.getUniqueId());
        for (int i = 0; i < Math.min(blockedSlots.length, blockedList.size()); i++) try {
            UUID id = UUID.fromString(blockedList.get(i)); OfflinePlayer target = Bukkit.getOfflinePlayer(id);
            int slot = blockedSlots[i]; holder.blocked.put(slot, id.toString());
            inventory.setItem(slot, friendHead(id, "§c" + (target.getName() == null ? "Unknown" : target.getName()),
                    List.of("§7Blocked", "§eLeft: unblock")));
        } catch (IllegalArgumentException ignored) {}
        inventory.setItem(49, settingItem(Material.BOOK, "§b§lSOCIAL GUIDE",
                "§7/follow <player> sends a friend request", "§7/friend block <player> blocks a player"));
        inventory.setItem(53, settingItem(Material.BARRIER, "§c§lCLOSE", "§7Close menu"));
        player.openInventory(inventory);
    }

    @EventHandler
    public void onFriendsGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder() instanceof FriendsGuiHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        if (slot == 53) { player.closeInventory(); return; }
        String id = holder.online.get(slot);
        if (id != null) {
            friendCommand(player, new String[]{event.isRightClick() ? "block" : "add", id});
            openFriendsGui(player); return;
        }
        id = holder.requests.get(slot);
        if (id != null) {
            friendCommand(player, new String[]{event.isRightClick() ? "deny" : "accept", id});
            openFriendsGui(player); return;
        }
        id = holder.friends.get(slot);
        if (id != null) {
            if (event.isRightClick()) friendCommand(player, new String[]{"remove", id});
            else {
                Player target = Bukkit.getPlayer(UUID.fromString(id));
                if (target == null) player.sendMessage("§7That friend is offline.");
                else player.performCommand("tpa " + target.getName());
            }
            openFriendsGui(player); return;
        }
        id = holder.blocked.get(slot);
        if (id != null) { friendCommand(player, new String[]{"unblock", id}); openFriendsGui(player); }
    }

    @EventHandler
    public void onFriendsGuiDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof FriendsGuiHolder) event.setCancelled(true);
    }

    private UUID resolveFriendId(String input) {
        try { return UUID.fromString(input); }
        catch (IllegalArgumentException ignored) { return Bukkit.getOfflinePlayer(input).getUniqueId(); }
    }

    private boolean friendCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) { openFriendsGui(player); return true; }
        if (args.length != 2) {
            player.sendMessage("§cUsage: /friend <add|accept|deny|remove|block|unblock|list> <player>");
            return true;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        UUID targetId = resolveFriendId(args[1]);
        String self = player.getUniqueId().toString(), target = targetId.toString();
        Player onlineTarget = Bukkit.getPlayer(targetId);
        OfflinePlayer offlineTarget = Bukkit.getOfflinePlayer(targetId);
        String targetName = offlineTarget.getName() == null ? args[1] : offlineTarget.getName();
        switch (action) {
            case "add" -> {
                if (onlineTarget == null || onlineTarget.equals(player)) { player.sendMessage("§cPlayer must be online and cannot be yourself."); return true; }
                if (social.getStringList("blocked." + self).contains(target)
                        || social.getStringList("blocked." + target).contains(self)) {
                    player.sendMessage("§cA block prevents this request."); return true;
                }
                if (social.getStringList("friends." + self).contains(target)) { player.sendMessage("§7Already friends."); return true; }
                List<String> pending = stringList("requests." + target);
                if (!pending.contains(self)) pending.add(self);
                social.set("requests." + target, pending); saveSocial();
                player.sendMessage("§aFriend request sent to " + targetName + ".");
                onlineTarget.sendMessage("§a" + player.getName() + " sent you a friend request. Open /menu → Friends.");
                return true;
            }
            case "accept" -> {
                if (social.getStringList("blocked." + self).contains(target)
                        || social.getStringList("blocked." + target).contains(self)) { player.sendMessage("§cA block prevents this request."); return true; }
                List<String> pending = stringList("requests." + self);
                if (!pending.remove(target)) { player.sendMessage("§cNo request from that player."); return true; }
                List<String> mine = stringList("friends." + self), theirs = stringList("friends." + target);
                if (!mine.contains(target)) mine.add(target);
                if (!theirs.contains(self)) theirs.add(self);
                social.set("requests." + self, pending); social.set("friends." + self, mine);
                social.set("friends." + target, theirs); saveSocial();
                player.sendMessage("§aYou are now friends with " + targetName + ".");
                if (onlineTarget != null) onlineTarget.sendMessage("§aYou are now friends with " + player.getName() + ".");
                return true;
            }
            case "deny" -> {
                List<String> pending = stringList("requests." + self);
                if (!pending.remove(target)) { player.sendMessage("§7No request from that player."); return true; }
                social.set("requests." + self, pending); saveSocial();
                player.sendMessage("§7Friend request declined.");
                if (onlineTarget != null) onlineTarget.sendMessage("§7" + player.getName() + " declined your request.");
                return true;
            }
            case "remove" -> {
                List<String> mine = stringList("friends." + self), theirs = stringList("friends." + target);
                mine.remove(target); theirs.remove(self);
                social.set("friends." + self, mine); social.set("friends." + target, theirs); saveSocial();
                player.sendMessage("§7Removed " + targetName + " from friends."); return true;
            }
            case "block" -> {
                if (targetId.equals(player.getUniqueId())) { player.sendMessage("§cCannot block yourself."); return true; }
                List<String> blocked = stringList("blocked." + self);
                if (!blocked.contains(target)) blocked.add(target);
                social.set("blocked." + self, blocked);
                List<String> mine = stringList("friends." + self), theirs = stringList("friends." + target);
                mine.remove(target); theirs.remove(self);
                social.set("friends." + self, mine); social.set("friends." + target, theirs);
                List<String> incoming = stringList("requests." + self), outgoing = stringList("requests." + target);
                incoming.remove(target); outgoing.remove(self);
                social.set("requests." + self, incoming); social.set("requests." + target, outgoing);
                saveSocial(); player.sendMessage("§cBlocked " + targetName + ".");
                if (onlineTarget != null) onlineTarget.sendMessage("§7You can no longer interact with " + player.getName() + " through friends.");
                return true;
            }
            case "unblock" -> {
                List<String> blocked = stringList("blocked." + self);
                if (!blocked.remove(target)) { player.sendMessage("§7That player is not blocked."); return true; }
                social.set("blocked." + self, blocked); saveSocial();
                player.sendMessage("§aUnblocked " + targetName + "."); return true;
            }
            default -> { player.sendMessage("§cUsage: /friend <add|accept|deny|remove|block|unblock|list> <player>"); return true; }
        }
    }

    private ItemStack settingItem(Material material, String name, String state) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) { meta.setDisplayName("§e" + name); meta.setLore(List.of("§7Status: " + state, "§8Click to toggle")); item.setItemMeta(meta); }
        return item;
    }

    private ItemStack settingItem(Material material, String name, String state, String detail) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(List.of(state, detail));
            item.setItemMeta(meta);
        }
        return item;
    }

    private static final String SETTINGS_MAIN = "§8✦ Breezy Settings";
    private static final String SETTINGS_CHAT = "§8✦ Settings • Chat";
    private static final String SETTINGS_NOTIFICATIONS = "§8✦ Settings • Notifications";
    private static final String SETTINGS_GAMEPLAY = "§8✦ Settings • Gameplay";
    private static final String SETTINGS_VISUALS = "§8✦ Settings • Visuals";
    private static final String SETTINGS_PVP = "§8✦ Settings • PvP";
    private static final String SETTINGS_PRIVACY = "§8✦ Settings • Privacy";
    private static final String SETTINGS_SCOREBOARD = "§8✦ Settings • Scoreboard";

    private ItemStack settingsBorder() {
        ItemStack border = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = border.getItemMeta();
        if (meta != null) { meta.setDisplayName("§0 "); border.setItemMeta(meta); }
        return border;
    }

    private Inventory settingsBase(String title, String subtitle) {
        Inventory inventory = Bukkit.createInventory(null, 45, title);
        ItemStack border = settingsBorder();
        for (int slot = 0; slot < 45; slot++) {
            if (slot < 9 || slot >= 36 || slot % 9 == 0 || slot % 9 == 8) inventory.setItem(slot, border);
        }
        inventory.setItem(4, settingItem(Material.NETHER_STAR, "§b§l✦ " + title.replace("§8✦ ", "").toUpperCase(), subtitle));
        inventory.setItem(40, settingItem(Material.ARROW, "§e§lBACK", "§7Return to settings"));
        inventory.setItem(44, settingItem(Material.BARRIER, "§c§lCLOSE", "§7Close settings"));
        return inventory;
    }

    private boolean menuCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (!settingsDialogs.isBedrock(player)) {
            new MainMenuDialogService().open(player);
            return true;
        }
        Inventory menu = Bukkit.createInventory(null, 27, "§8✦ Breezy SMP");
        menu.setItem(10, settingItem(Material.COMPARATOR, "§b§lSETTINGS", "§7Personalize your Breezy experience"));
        menu.setItem(12, settingItem(Material.PLAYER_HEAD, "§a§lFRIENDS", "§7View friends and requests"));
        menu.setItem(14, settingItem(Material.BOOK, "§e§lPLAYER STATS", "§7View your stats and progress"));
        menu.setItem(16, settingItem(Material.OAK_DOOR, "§6§lHOMES", "§7Manage and visit your homes"));
        player.openInventory(menu);
        return true;
    }

    @EventHandler
    public void onBreezyMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!event.getView().getTitle().equals("§8✦ Breezy SMP")) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) return;
        switch (event.getRawSlot()) {
            case 10 -> settingsCommand(player);
            case 12 -> openFriendsGui(player);
            case 14 -> player.performCommand("stats");
            case 16 -> homeCommand(player, new String[0]);
            default -> { }
        }
    }

    private void applyPlayerVisibility(Player viewer) {
        boolean hidden = social.getBoolean("settings." + viewer.getUniqueId() + ".players-hidden", false);
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.equals(viewer)) continue;
            if (hidden) viewer.hidePlayer(this, other);
            else viewer.showPlayer(this, other);
        }
    }

    @EventHandler
    public void onSettingsVisibilityJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(this, () -> Bukkit.getOnlinePlayers().forEach(this::applyPlayerVisibility));
    }

    private boolean settingsCommand(CommandSender sender) {
        return settingsCommand(sender, new String[0]);
    }

    private boolean settingsCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("In-game only."); return true; }
        if (args.length >= 2 && args[0].equalsIgnoreCase("category")) {
            if (settingsDialogs.isBedrock(player)) {
                openSettingsCategory(player, args[1].toLowerCase(Locale.ROOT));
            } else {
                settingsDialogs.openCategory(player, args[1], key -> social.getBoolean(
                        "settings." + player.getUniqueId() + "." + key, !key.equals("tpauto") && !key.equals("players-hidden")));
            }
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("toggle")) {
            String key = args[1].toLowerCase(Locale.ROOT);
            Set<String> allowed = Set.of("public-chat", "pm-enabled", "friend-alerts", "payment-alerts",
                    "auction-alerts", "order-alerts", "tpa-enabled", "tpauto", "hostile-spawning",
                    "phantom-spawning", "scoreboard-enabled", "scoreboard-money", "scoreboard-mangcoins", "scoreboard-players", "scoreboard-team", "scoreboard-rank", "players-hidden");
            if (!allowed.contains(key)) { player.sendMessage("§cUnknown setting."); return true; }
            String path = "settings." + player.getUniqueId() + "." + key;
            boolean enabled = !social.getBoolean(path, !key.equals("tpauto") && !key.equals("players-hidden"));
            social.set(path, enabled);
            saveSocial();
            if (key.startsWith("scoreboard-")) updateScoreboard(player);
            if (key.equals("players-hidden")) Bukkit.getOnlinePlayers().forEach(this::applyPlayerVisibility);
            if (args.length >= 3) {
                String category = args[2].toLowerCase(Locale.ROOT);
                if (settingsDialogs.isBedrock(player)) openSettingsCategory(player, category);
                else settingsDialogs.openCategory(player, category,
                        setting -> social.getBoolean("settings." + player.getUniqueId() + "." + setting,
                                !setting.equals("tpauto") && !setting.equals("players-hidden")));
            } else {
                player.sendMessage("§e" + key.replace('-', ' ') + ": " + (enabled ? "§aON" : "§cOFF"));
            }
            return true;
        }
        if (!settingsDialogs.isBedrock(player)) {
            settingsDialogs.openMain(player, key -> social.getBoolean(
                    "settings." + player.getUniqueId() + "." + key, !key.equals("tpauto")));
            return true;
        }
        Inventory inventory = settingsBase(SETTINGS_MAIN, "§7Choose a category to personalize");
        inventory.setItem(19, settingItem(Material.WRITABLE_BOOK, "§b§lCHAT", "§7Public chat preferences", "§8Click to open"));
        inventory.setItem(21, settingItem(Material.BELL, "§d§lNOTIFICATIONS", "§7Choose which alerts you receive", "§8Click to open"));
        inventory.setItem(23, settingItem(Material.IRON_SWORD, "§c§lPVP", "§7Teleport request preferences", "§8Click to open"));
        inventory.setItem(25, settingItem(Material.PAINTING, "§e§lVISUALS", "§7Customize your display", "§8Click to open"));
        inventory.setItem(29, settingItem(Material.ENDER_EYE, "§a§lPRIVACY", "§7Control private communication", "§8Click to open"));
        inventory.setItem(31, settingItem(Material.OAK_SIGN, "§6§lSCOREBOARD", "§7Customize your sidebar", "§8Click to open"));
        player.openInventory(inventory);
        return true;
    }

    private void openSettingsCategory(Player player, String category) {
        UUID id = player.getUniqueId();
        Inventory inventory;
        switch (category) {
            case "chat" -> {
                inventory = settingsBase(SETTINGS_CHAT, "§7Control how you communicate");
                inventory.setItem(22, settingToggle(id, "public-chat", "Public Chat", Material.WRITABLE_BOOK));
            }
            case "notifications" -> {
                inventory = settingsBase(SETTINGS_NOTIFICATIONS, "§7Choose which alerts reach you");
                inventory.setItem(19, settingToggle(id, "friend-alerts", "Friend Join Alerts", Material.PLAYER_HEAD));
                inventory.setItem(21, settingToggle(id, "payment-alerts", "Payment Alerts", Material.GOLD_INGOT));
                inventory.setItem(23, settingToggle(id, "auction-alerts", "Auction Alerts", Material.CHEST));
                inventory.setItem(25, settingToggle(id, "order-alerts", "Order Alerts", Material.BARREL));
            }
            case "pvp" -> {
                inventory = settingsBase(SETTINGS_PVP, "§7Control player-versus-player preferences");
                inventory.setItem(22, settingToggle(id, "tpa-enabled", "Allow Teleport Requests", Material.ENDER_PEARL));
            }
            case "gameplay" -> {
                inventory = settingsBase(SETTINGS_GAMEPLAY, "§7Control gameplay preferences");
                inventory.setItem(20, settingToggle(id, "hostile-spawning", "Mob Spawns", Material.ZOMBIE_SPAWN_EGG));
                inventory.setItem(22, settingToggle(id, "phantom-spawning", "Phantom Spawning", Material.PHANTOM_SPAWN_EGG));
                inventory.setItem(31, settingItem(Material.COMPASS, "§b§lLOCAL SPAWN CONTROL", "§7Applies around you within server simulation distance"));
            }
            case "visuals" -> {
                inventory = settingsBase(SETTINGS_VISUALS, "§7Customize your on-screen display");
                inventory.setItem(22, settingItem(Material.NAME_TAG, "§eNametag Options", "§7More visual controls are being added."));
            }
            case "privacy" -> {
                inventory = settingsBase(SETTINGS_PRIVACY, "§7Control private communication");
                inventory.setItem(22, settingToggle(id, "pm-enabled", "Receive Private Messages", Material.PAPER));
            }
            case "scoreboard" -> {
                inventory = settingsBase(SETTINGS_SCOREBOARD, "§7Customize your sidebar");
                inventory.setItem(19, settingToggle(id, "scoreboard-enabled", "Scoreboard Sidebar", Material.OAK_SIGN));
                inventory.setItem(21, settingToggle(id, "scoreboard-money", "Show Money", Material.GOLD_INGOT));
                inventory.setItem(23, settingToggle(id, "scoreboard-mangcoins", "Show Mangcoins", Material.SUNFLOWER));
                inventory.setItem(25, settingToggle(id, "scoreboard-players", "Show Player Count", Material.PLAYER_HEAD));
                inventory.setItem(31, settingToggle(id, "scoreboard-rank", "Show Rank", Material.NAME_TAG));
            }
            default -> { settingsCommand(player); return; }
        }
        player.openInventory(inventory);
    }

    private ItemStack settingToggle(UUID id, String key, String name, Material icon) {
        boolean enabled = social.getBoolean("settings." + id + "." + key, true);
        ItemStack item = new ItemStack(icon);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName((enabled ? "§a" : "§c") + name);
            meta.setLore(List.of("§7Status: " + (enabled ? "§aON" : "§cOFF"), "§8Click to toggle"));
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onSettingsClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (!List.of(SETTINGS_MAIN, SETTINGS_CHAT, SETTINGS_NOTIFICATIONS, SETTINGS_GAMEPLAY, SETTINGS_VISUALS, SETTINGS_PVP, SETTINGS_PRIVACY, SETTINGS_SCOREBOARD).contains(title)) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) return;
        if (slot == 44) { player.closeInventory(); return; }
        if (slot == 40) { settingsCommand(player); return; }
        if (SETTINGS_MAIN.equals(title)) {
            switch (slot) {
                case 19 -> openSettingsCategory(player, "chat");
                case 21 -> openSettingsCategory(player, "notifications");
                case 23 -> openSettingsCategory(player, "pvp");
                case 25 -> openSettingsCategory(player, "visuals");
                case 29 -> openSettingsCategory(player, "privacy");
                case 31 -> openSettingsCategory(player, "scoreboard");
            }
            return;
        }
        String key = switch (title) {
            case SETTINGS_CHAT -> slot == 22 ? "public-chat" : null;
            case SETTINGS_NOTIFICATIONS -> switch (slot) { case 19 -> "friend-alerts"; case 21 -> "payment-alerts"; case 23 -> "auction-alerts"; case 25 -> "order-alerts"; default -> null; };
            case SETTINGS_GAMEPLAY -> switch (slot) { case 20 -> "hostile-spawning"; case 22 -> "phantom-spawning"; default -> null; };
            case SETTINGS_PVP -> slot == 22 ? "tpa-enabled" : null;
            case SETTINGS_PRIVACY -> slot == 22 ? "pm-enabled" : null;
            case SETTINGS_SCOREBOARD -> switch (slot) {
                case 19 -> "scoreboard-enabled"; case 21 -> "scoreboard-money";
                case 23 -> "scoreboard-mangcoins"; case 25 -> "scoreboard-players";
                case 31 -> "scoreboard-rank"; default -> null;
            };
            default -> null;
        };
        if (key == null) return;
        String path = "settings." + player.getUniqueId() + "." + key;
        boolean enabled = !social.getBoolean(path, true);
        social.set(path, enabled);
        saveSocial();
        if (key.startsWith("scoreboard-")) {
            if (enabled) createScoreboard(player);
            else {
                var manager = Bukkit.getScoreboardManager();
                if (manager != null) player.setScoreboard(manager.getMainScoreboard());
            }
        }
        String category = title.equals(SETTINGS_CHAT) ? "chat"
                : title.equals(SETTINGS_NOTIFICATIONS) ? "notifications"
                : title.equals(SETTINGS_GAMEPLAY) ? "gameplay"
                : title.equals(SETTINGS_PVP) ? "pvp"
                : title.equals(SETTINGS_PRIVACY) ? "privacy"
                : title.equals(SETTINGS_SCOREBOARD) ? "scoreboard" : "visuals";
        openSettingsCategory(player, category);
    }

    private void appendStaffMessageAudit(Player staff, Player target, String message) {
        appendStaffMessageAudit(staff, target.getUniqueId(), target.getName(), message);
    }

    private void appendStaffMessageAudit(Player staff, UUID targetId, String targetName, String message) {
        File audit = new File(getDataFolder(), "staff-message-audit.log");
        String record = java.time.Instant.now() + " staff=" + staff.getName() + "(" + staff.getUniqueId()
                + ") target=" + targetName + "(" + targetId + ") message="
                + message.replace("\\n", " ").replace("\\r", " ");
        try {
            java.nio.file.Files.createDirectories(getDataFolder().toPath());
            java.nio.file.Files.writeString(audit.toPath(), record + System.lineSeparator(),
                    java.nio.charset.StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException exception) {
            getLogger().warning("Could not write staff message audit log: " + exception.getMessage());
        }
    }

    private void appendStaffCommandAudit(Player staff, Player target, String command) {
        File audit = new File(getDataFolder(), "staff-message-audit.log");
        String record = java.time.Instant.now() + " staff=" + staff.getName() + "(" + staff.getUniqueId()
                + ") target=" + target.getName() + "(" + target.getUniqueId() + ") command="
                + command.replace("\\n", " ").replace("\\r", " ");
        try {
            java.nio.file.Files.createDirectories(getDataFolder().toPath());
            java.nio.file.Files.writeString(audit.toPath(), record + System.lineSeparator(),
                    java.nio.charset.StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException exception) {
            getLogger().warning("Could not write staff command audit log: " + exception.getMessage());
        }
    }

    private boolean staffMessagesCommand(CommandSender sender) {
        if (!(sender instanceof Player staff)) { sender.sendMessage("In-game only."); return true; }
        if (!staff.hasPermission("breezycore.staffmessages")) { staff.sendMessage("§cNo permission."); return true; }
        openStaffMessagesGui(staff);
        return true;
    }

    private void openStaffMessagesGui(Player staff) { openStaffMessagesGui(staff, 0); }

    private void openStaffMessagesGui(Player staff, int page) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        int pages = Math.max(1, (online.size() + 44) / 45);
        int safePage = Math.max(0, Math.min(page, pages - 1));
        Inventory inv = Bukkit.createInventory(new StaffMessagesHolder(
                online.stream().map(Player::getUniqueId).toList(), null, safePage), 54, "§8Staff Message Console §7(" + (safePage + 1) + "/" + pages + ")");
        for (int i = 0; i < Math.min(45, online.size() - safePage * 45); i++) {
            Player target = online.get(safePage * 45 + i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta meta) {
                meta.setOwningPlayer(target);
                meta.setDisplayName("§e" + target.getName());
                meta.setLore(List.of("§7Click to open message console", "§8Staff actions are logged"));
                head.setItemMeta(meta);
            }
            inv.setItem(i, head);
        }
        if (safePage > 0) inv.setItem(45, dailyIcon(Material.ARROW, "§ePrevious Page"));
        if (safePage + 1 < pages) inv.setItem(53, dailyIcon(Material.ARROW, "§eNext Page"));
        inv.setItem(49, dailyIcon(Material.BARRIER, "§cClose"));
        staff.openInventory(inv);
    }

    private void openStaffMessagesTarget(Player staff, UUID targetId) {
        Player target = Bukkit.getPlayer(targetId);
        if (target == null) { openStaffMessagesGui(staff); staff.sendMessage("§cThat player is offline."); return; }
        Inventory inv = Bukkit.createInventory(new StaffMessagesHolder(List.of(), targetId, 0), 27,
                "§8Messages: " + target.getName());
        inv.setItem(11, dailyIcon(Material.WRITABLE_BOOK, "§eBroadcast as " + target.getName(),
                "§7Click, then type in chat", "§7Message is sent to EVERYONE", "§8Staff identity stays in the audit log"));
        inv.setItem(13, dailyIcon(Material.COMMAND_BLOCK, "§cExecute Command as " + target.getName(),
                "§7Click, then enter a command", "§7Example: /tpa player", "§7Uses selected player permissions", "§8Staff sender is privately audited"));
        List<String> lore = new ArrayList<>();
        lore.add("§7Recent public chat by " + target.getName() + ":");
        java.util.ArrayDeque<String> history = staffRecentPublicChatHistory.get(targetId);
        if (history == null || history.isEmpty()) lore.add("§8No public messages recorded this session.");
        else {
            int start = Math.max(0, history.size() - 8);
            int index = 0;
            for (String line : history) if (index++ >= start) lore.add("§f" + line);
        }
        inv.setItem(15, dailyIcon(Material.BOOK, "§bRecent Public Chat", lore.toArray(String[]::new)));
        inv.setItem(22, dailyIcon(Material.ARROW, "§eBack to Players"));
        inv.setItem(26, dailyIcon(Material.BARRIER, "§cClose"));
        staff.openInventory(inv);
    }

    @EventHandler
    public void staffMessagesGuiClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof StaffMessagesHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player staff)) return;
        if (!staff.hasPermission("breezycore.staffmessages")) {
            staff.closeInventory();
            staff.sendMessage("§cNo permission.");
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) return;
        if (slot == 49 || slot == 26) { staff.closeInventory(); return; }
        if (holder.target == null) {
            if (slot == 45 && holder.page > 0) { openStaffMessagesGui(staff, holder.page - 1); return; }
            if (slot == 53 && (holder.page + 1) * 45 < holder.players.size()) { openStaffMessagesGui(staff, holder.page + 1); return; }
            if (slot < 0 || slot >= 45) return;
            int selected = holder.page * 45 + slot;
            if (selected >= holder.players.size()) return;
            openStaffMessagesTarget(staff, holder.players.get(selected));
            return;
        }
        if (slot == 22) { openStaffMessagesGui(staff); return; }
        if (slot == 13) {
            Player target = Bukkit.getPlayer(holder.target);
            if (target == null) { staff.sendMessage("§cThat player is offline."); openStaffMessagesGui(staff); return; }
            staffCommandTargets.put(staff.getUniqueId(), holder.target);
            staff.closeInventory();
            staff.sendMessage("§eEnter a command beginning with / to execute as " + target.getName()
                    + ". §7It uses that player's own permissions. Type §f/cancel §7to stop.");
            return;
        }
        if (slot == 11) {
            Player target = Bukkit.getPlayer(holder.target);
            if (target == null) { staff.sendMessage("§cThat player is offline."); openStaffMessagesGui(staff); return; }
            staffComposeTargets.put(staff.getUniqueId(), holder.target);
            staffComposeNames.put(staff.getUniqueId(), target.getName());
            staff.closeInventory();
            staff.sendMessage("§eType a message to broadcast as " + target.getName() + " to everyone. §7Staff sender is recorded in the audit log. Type §fcancel §7to stop.");
        }
    }

    @EventHandler
    public void staffMessagesGuiDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof StaffMessagesHolder) event.setCancelled(true);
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

    private void pollSubscriptions() {
        String base = getConfig().getString("website.api-base-url", "https://breezy-smp.pages.dev").replaceAll("/+$", "");
        String token = getConfig().getString("website.store-token", "").trim();
        if (base.isBlank() || token.isBlank()) return;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/server/subscriptions"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> response = storeHttp.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                getLogger().warning("Breezy+ subscription sync returned HTTP " + response.statusCode() + ".");
                return;
            }
            JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
            JsonArray rows = root.has("subscriptions") && root.get("subscriptions").isJsonArray()
                    ? root.getAsJsonArray("subscriptions") : new JsonArray();
            Bukkit.getScheduler().runTask(this, () -> applySubscriptionSync(rows));
        } catch (Exception exception) {
            getLogger().warning("Could not sync Breezy+ subscriptions: " + exception.getClass().getSimpleName());
        }
    }

    private void applySubscriptionSync(JsonArray rows) {
        Set<String> active = new HashSet<>();
        long now = System.currentTimeMillis() / 1000L;
        for (JsonElement element : rows) {
            if (!element.isJsonObject()) continue;
            JsonObject row = element.getAsJsonObject();
            if (!row.has("uuid") || !row.has("plan") || !row.has("expiresAt")) continue;
            String raw = row.get("uuid").getAsString().replace("-", "").toLowerCase(Locale.ROOT);
            if (!raw.matches("[0-9a-f]{32}")) continue;
            String canonical = raw.substring(0, 8) + "-" + raw.substring(8, 12) + "-" + raw.substring(12, 16)
                    + "-" + raw.substring(16, 20) + "-" + raw.substring(20);
            UUID uuid = UUID.fromString(canonical);
            String plan = row.get("plan").getAsString();
            long expires = row.get("expiresAt").getAsLong();
            if (expires <= now || !Set.of("breezy-plus", "breezy-plus-plus", "breezy-plus-plus-plus").contains(plan)) continue;
            String key = uuid.toString();
            active.add(key);
            mangcoinsConfig.set("subscriptions." + key + ".plan", plan);
            mangcoinsConfig.set("subscriptions." + key + ".expires-at", expires);
        }
        ConfigurationSection known = mangcoinsConfig.getConfigurationSection("subscriptions");
        if (known != null) {
            for (String key : new ArrayList<>(known.getKeys(false))) {
                if (!active.contains(key)) {
                    mangcoinsConfig.set("subscriptions." + key, null);
                    try { expireSubscriptionHomes(UUID.fromString(key)); }
                    catch (IllegalArgumentException ignored) {}
                }
            }
        }
        if (!saveMangcoins()) getLogger().warning("Could not persist Breezy+ subscription entitlements.");
        for (Player player : Bukkit.getOnlinePlayers()) updateScoreboard(player);
    }

    public void showSandboxTestKeys(Player player) {
        UUID uuid = player.getUniqueId();
        player.sendMessage("§eSandbox test keys (separate from normal crate keys):");
        for (String type : List.of("combat", "elite", "breeze")) {
            player.sendMessage("§7" + type + ": §f" + mangcoinsConfig.getInt("sandbox-test-keys." + uuid + "." + type, 0));
        }
    }

    /**
     * Economy-side API used by BreezyDeliveries. The delivery plugin owns HTTP polling;
     * Core owns the actual balances/ranks and the durable idempotency marker.
     */
    private boolean storeDeliveryAlreadyProcessed(String deliveryId) {
        return mangcoinsConfig.getBoolean("store-delivered." + deliveryId, false);
    }

    private boolean validStoreDeliveryId(String deliveryId) {
        return deliveryId != null && deliveryId.matches("[A-Za-z0-9:_-]{8,180}");
    }

    /**
     * Economy storage API for BreezyDeliveries. Catalog/product mapping stays in that plugin;
     * Core owns persistent balances and the idempotency ledger.
     */
    public String grantStoreMangcoins(String deliveryId, UUID uuid, int amount) {
        if (!validStoreDeliveryId(deliveryId) || uuid == null || amount <= 0) return "NEEDS_MANUAL_REVIEW";
        if (storeDeliveryAlreadyProcessed(deliveryId)) return "DELIVERED";
        int previous = mangcoins.getOrDefault(uuid, 0);
        int updated;
        try { updated = Math.addExact(previous, amount); }
        catch (ArithmeticException exception) { return "NEEDS_MANUAL_REVIEW"; }
        mangcoins.put(uuid, updated);
        mangcoinsConfig.set("balances." + uuid, updated);
        mangcoinsConfig.set("store-delivered." + deliveryId, true);
        if (!saveMangcoins()) {
            mangcoins.put(uuid, previous);
            mangcoinsConfig.set("balances." + uuid, previous);
            mangcoinsConfig.set("store-delivered." + deliveryId, null);
            return "NEEDS_MANUAL_REVIEW";
        }
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) online.sendMessage("§6Store purchase delivered: +" + amount + " Mangcoins.");
        getLogger().info("Delivered store Mangcoins " + deliveryId + " to " + uuid + ".");
        return "DELIVERED";
    }

    public String grantStoreRank(String deliveryId, UUID uuid, String rank) {
        if (!validStoreDeliveryId(deliveryId) || uuid == null
                || !Set.of("breeze", "gust", "storm").contains(rank == null ? "" : rank.toLowerCase(Locale.ROOT))) {
            return "NEEDS_MANUAL_REVIEW";
        }
        if (storeDeliveryAlreadyProcessed(deliveryId)) return "DELIVERED";
        rank = rank.toLowerCase(Locale.ROOT);
        String path = "store-ranks." + uuid;
        String previous = mangcoinsConfig.getString(path);
        int oldTier = switch (previous == null ? "" : previous.trim().toLowerCase(Locale.ROOT)) {
            case "breeze" -> 1; case "gust" -> 2; case "storm" -> 3; default -> 0;
        };
        int newTier = switch (rank) { case "breeze" -> 1; case "gust" -> 2; default -> 3; };
        if (newTier > oldTier) mangcoinsConfig.set(path, rank);
        mangcoinsConfig.set("store-delivered." + deliveryId, true);
        if (!saveMangcoins()) {
            mangcoinsConfig.set(path, previous);
            mangcoinsConfig.set("store-delivered." + deliveryId, null);
            return "NEEDS_MANUAL_REVIEW";
        }
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            applyStoreRank(online);
            online.sendMessage("§aPermanent store rank delivered: §f" + mangcoinsConfig.getString(path));
        }
        getLogger().info("Delivered permanent store rank " + rank + " for " + uuid + " (" + deliveryId + ").");
        return "DELIVERED";
    }

    public String grantSandboxTestKeys(String deliveryId, UUID uuid, String type, int quantity) {
        if (!validStoreDeliveryId(deliveryId) || uuid == null || quantity < 1 || quantity > 10
                || !Set.of("combat", "elite", "breeze").contains(type == null ? "" : type.toLowerCase(Locale.ROOT))) {
            return "NEEDS_MANUAL_REVIEW";
        }
        if (storeDeliveryAlreadyProcessed(deliveryId)) return "DELIVERED";
        type = type.toLowerCase(Locale.ROOT);
        String path = "sandbox-test-keys." + uuid + "." + type;
        int previous = mangcoinsConfig.getInt(path, 0);
        if (previous < 0 || previous > Integer.MAX_VALUE - quantity) return "NEEDS_MANUAL_REVIEW";
        mangcoinsConfig.set(path, previous + quantity);
        mangcoinsConfig.set("store-delivered." + deliveryId, true);
        if (!saveMangcoins()) {
            mangcoinsConfig.set(path, previous);
            mangcoinsConfig.set("store-delivered." + deliveryId, null);
            return "NEEDS_MANUAL_REVIEW";
        }
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) online.sendMessage("§aSandbox test keys delivered: " + quantity + " " + type);
        getLogger().info("Delivered sandbox test keys " + deliveryId + " to " + uuid);
        return "DELIVERED";
    }

    private boolean mangcoinsCommand(CommandSender sender, String[] args) {
        if (args.length > 0) {
            if (!sender.hasPermission("breezycore.admin")) {
                sender.sendMessage("§cYou do not have permission to manage Mangcoins or start chat games.");
                return true;
            }
            return switch (args[0].toLowerCase(Locale.ROOT)) {
                case "give" -> mangcoinsGiveCommand(sender, args);
                case "giveaway" -> mangcoinsGiveawayCommand(sender, args);
                case "game" -> mangcoinsGameCommand(sender, args);
                case "panel" -> mangcoinsGamesPanelCommand(sender);
                default -> {
                    sender.sendMessage("§eUsage: /mangcoins [give <player> <amount>|giveaway <amount>|game <steak|math|mango> <amount>]");
                    yield true;
                }
            };
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§eUsage: /mangcoins give <player> <amount> | giveaway <amount> | game <steak|math|mango> <amount>");
            return true;
        }
        sender.sendMessage("§6Your Mangcoins: §e" + mangcoins.getOrDefault(player.getUniqueId(), 0));
        return true;
    }

    private boolean mangcoinsGiveCommand(CommandSender sender, String[] args) {
        if (args.length != 3) {
            sender.sendMessage("§eUsage: /mangcoins give <player> <amount>");
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (target.getName() == null && !target.hasPlayedBefore() && !target.isOnline()) {
            sender.sendMessage("§cThat player has never joined this server.");
            return true;
        }
        int amount = parseMangcoinAmount(sender, args[2]);
        if (amount <= 0) return true;
        UUID id = target.getUniqueId();
        int previous = mangcoins.getOrDefault(id, 0);
        try { mangcoins.put(id, Math.addExact(previous, amount)); }
        catch (ArithmeticException exception) { sender.sendMessage("§cThat balance would be too large."); return true; }
        if (!saveMangcoins()) {
            mangcoins.put(id, previous);
            sender.sendMessage("§cCould not save Mangcoin balance.");
            return true;
        }
        sender.sendMessage("§aGave " + amount + " Mangcoins to " + (target.getName() == null ? args[1] : target.getName()) + ".");
        Player online = target.getPlayer();
        if (online != null) online.sendMessage("§6You received §e" + amount + " Mangcoins§6.");
        return true;
    }

    private boolean mangcoinsGiveawayCommand(CommandSender sender, String[] args) {
        if (args.length != 2) {
            sender.sendMessage("§eUsage: /mangcoins giveaway <amount>");
            return true;
        }
        int amount = parseMangcoinAmount(sender, args[1]);
        if (amount <= 0) return true;
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        if (players.isEmpty()) { sender.sendMessage("§cThere are no online players to receive the giveaway."); return true; }
        Map<UUID, Integer> previous = new HashMap<>();
        for (Player player : players) {
            UUID id = player.getUniqueId();
            int balance = mangcoins.getOrDefault(id, 0);
            try { Math.addExact(balance, amount); }
            catch (ArithmeticException exception) { sender.sendMessage("§cGiveaway cancelled: " + player.getName() + " would exceed the maximum balance."); return true; }
            previous.put(id, balance);
        }
        for (Player player : players) mangcoins.put(player.getUniqueId(), previous.get(player.getUniqueId()) + amount);
        if (!saveMangcoins()) {
            previous.forEach(mangcoins::put);
            sender.sendMessage("§cGiveaway failed because Mangcoin balances could not be saved.");
            return true;
        }
        for (Player player : players) player.sendMessage("§6Mangcoin giveaway! You received §e" + amount + " Mangcoins§6.");
        Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + "Mangcoin giveaway! Everyone online received §6" + amount + " Mangcoins§e!");
        sender.sendMessage("§aGave " + amount + " Mangcoins to " + players.size() + " online player(s).");
        return true;
    }

    private int parseMangcoinAmount(CommandSender sender, String input) {
        try {
            int amount = Integer.parseInt(input);
            if (amount <= 0) throw new NumberFormatException();
            return amount;
        } catch (NumberFormatException exception) {
            sender.sendMessage("§cEnter a whole-number amount greater than zero.");
            return 0;
        }
    }

    // Each chat game stores its own generated answer so prompts are randomized per launch.
    private boolean mangcoinsGameCommand(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§eUsage: /mangcoins game <item|math|scramble|trivia|guess|reaction|mobquiz|missing> <reward>");
            return true;
        }
        String type = args[1].toLowerCase(Locale.ROOT);
        String difficulty = "medium";
        Integer customGuess = null;
        int rewardIndex = 2;
        if (type.equals("mobquiz") || type.equals("missing")) {
            if (args.length != 4) {
                sender.sendMessage("§eUsage: /mangcoins game " + type + " <easy|medium|hard> <reward>");
                return true;
            }
            difficulty = args[2].toLowerCase(Locale.ROOT);
            if (!Set.of("easy", "medium", "hard").contains(difficulty)) {
                sender.sendMessage("§cDifficulty must be easy, medium, or hard.");
                return true;
            }
            rewardIndex = 3;
        } else if (type.equals("guess") && args.length == 4) {
            try {
                customGuess = Integer.parseInt(args[2]);
            } catch (NumberFormatException exception) {
                sender.sendMessage("§cChoose a whole number from 1 to 100.");
                return true;
            }
            if (customGuess < 1 || customGuess > 100) {
                sender.sendMessage("§cThe guess number must be from 1 to 100.");
                return true;
            }
            rewardIndex = 3;
        } else if (args.length != 3) {
            sender.sendMessage("§eUsage: /mangcoins game " + type + " <reward>");
            return true;
        }
        if (!Set.of("item", "math", "scramble", "trivia", "guess", "reaction", "mobquiz", "missing").contains(type)) {
            sender.sendMessage("§cChoose: item, math, scramble, trivia, guess, reaction, mobquiz, or missing.");
            return true;
        }
        int reward = parseMangcoinAmount(sender, args[rewardIndex]);
        if (reward <= 0) return true;
        if (type.equals("guess") && customGuess != null) {
            return startMangcoinsGame(sender, type, reward, difficulty, customGuess, false);
        }
        return startMangcoinsGame(sender, type, reward, difficulty, null, false);
    }

    private boolean startMangcoinsGame(CommandSender sender, String type, int reward, String difficulty, Integer customGuess, boolean automatic) {
        if (activeChatGames.containsKey(type)) {
            if (sender != null) sender.sendMessage("§cThat game is already running.");
            return false;
        }
        String answer = null;
        String prompt;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        switch (type) {
            case "item" -> {
                Material[] items = {
                    Material.DIAMOND, Material.EMERALD, Material.NETHERITE_INGOT,
                    Material.TOTEM_OF_UNDYING, Material.ELYTRA, Material.GOLDEN_APPLE,
                    Material.TRIDENT, Material.BREEZE_ROD, Material.HEART_OF_THE_SEA,
                    Material.NETHER_STAR, Material.ENCHANTED_GOLDEN_APPLE, Material.SHULKER_SHELL,
                    Material.DRAGON_EGG, Material.WITHER_SKELETON_SKULL, Material.MACE,
                    Material.TURTLE_HELMET, Material.ENDER_PEARL, Material.BLAZE_ROD
                };
                answer = items[random.nextInt(items.length)].name();
                prompt = "HOLD THE ITEM! First player holding §f" + answer.replace('_', ' ') + "§e in either hand wins " + reward + " Mangcoins!";
            }
            case "math" -> {
                int operation = random.nextInt(4);
                int left;
                int right;
                int result;
                String symbol;
                switch (operation) {
                    case 0 -> { left = random.nextInt(10, 100); right = random.nextInt(10, 100); result = left + right; symbol = "+"; }
                    case 1 -> { left = random.nextInt(20, 100); right = random.nextInt(1, left + 1); result = left - right; symbol = "-"; }
                    case 2 -> { left = random.nextInt(2, 16); right = random.nextInt(2, 16); result = left * right; symbol = "×"; }
                    default -> { right = random.nextInt(2, 13); result = random.nextInt(2, 13); left = right * result; symbol = "÷"; }
                }
                answer = Integer.toString(result);
                prompt = "MATH QUIZ! What is " + left + " " + symbol + " " + right + "? Type the answer to win " + reward + " Mangcoins!";
            }
            case "scramble" -> {
                String[][] words = {{"creeper", "reeperc"}, {"diamond", "nmodaid"}, {"breeze", "zeebre"}, {"mangcoin", "gcinamon"}, {"tornado", "doranot"}, {"netherite", "hertenite"}};
                String[] selected = words[random.nextInt(words.length)];
                answer = selected[0];
                prompt = "WORD SCRAMBLE! Unscramble §f" + selected[1] + "§e! First correct answer wins " + reward + " Mangcoins!";
            }
            case "trivia" -> {
                String[][] questions = {
                    {"Which Minecraft mob explodes when it gets close?", "creeper"},
                    {"What dimension is the Ender Dragon found in?", "end"},
                    {"What item lets you glide through the air?", "elytra"},
                    {"What block do you need to build a Nether portal?", "obsidian"},
                    {"What blue gem is required to enchant items at an enchanting table?", "lapis"}
                };
                String[] selected = questions[random.nextInt(questions.length)];
                answer = selected[1];
                prompt = "MINECRAFT TRIVIA! " + selected[0] + " Type your answer to win " + reward + " Mangcoins!";
            }
            case "guess" -> {
                answer = customGuess == null ? Integer.toString(random.nextInt(1, 101)) : Integer.toString(customGuess);
                prompt = "NUMBER GUESS! I'm thinking of a number from 1 to 100. First exact answer wins " + reward + " Mangcoins!";
            }
            case "reaction" -> {
                String[] words = {"BREEZE", "MANGO", "TORNADO", "DIAMOND", "CREEPER"};
                answer = words[random.nextInt(words.length)];
                prompt = "REACTION RACE! Type §f" + answer + "§e in chat as fast as you can to win " + reward + " Mangcoins!";
            }
            case "mobquiz" -> {
                String[][] questions = switch (difficulty) {
                    case "easy" -> new String[][] {
                        {"Which mob says 'ssss' before exploding?", "creeper"},
                        {"Which mob trades with players in villages?", "villager"},
                        {"Which undead mob shoots arrows?", "skeleton"}
                    };
                    case "hard" -> new String[][] {
                        {"Which illager can summon vexes?", "evoker"},
                        {"Which swamp skeleton fires poison arrows?", "bogged"},
                        {"Which wind-themed trial mob fires wind charges?", "breeze"}
                    };
                    default -> new String[][] {
                        {"Which tall mob can teleport and pick up certain blocks?", "enderman"},
                        {"Which underwater guardian protects ocean monuments?", "elder guardian"},
                        {"Which powerful ancient-city mob tracks sound?", "warden"}
                    };
                };
                String[] selected = questions[random.nextInt(questions.length)];
                answer = selected[1].replace(" ", "");
                prompt = "MOB QUIZ (" + difficulty.toUpperCase(Locale.ROOT) + ")! " + selected[0] + " Type the mob name" + (selected[1].contains(" ") ? " without spaces" : "") + " to win " + reward + " Mangcoins!";
            }
            case "missing" -> {
                String[] words = switch (difficulty) {
                    case "easy" -> new String[] {"creeper", "diamond", "elytra"};
                    case "hard" -> new String[] {"witherskeleton", "enchantedgoldenapple", "shulkershell"};
                    default -> new String[] {"netherite", "enderman", "trident"};
                };
                answer = words[random.nextInt(words.length)];
                int reveal = difficulty.equals("easy") ? 2 : difficulty.equals("hard") ? 1 : 2;
                char[] masked = answer.toCharArray();
                int hidden = Math.max(1, masked.length - reveal);
                for (int i = 0; i < masked.length; i++) masked[i] = ' ';
                Set<Integer> shown = new HashSet<>();
                while (shown.size() < reveal) shown.add(random.nextInt(answer.length()));
                for (int index : shown) masked[index] = answer.charAt(index);
                StringBuilder puzzle = new StringBuilder();
                for (char c : masked) puzzle.append(c == ' ' ? "_" : Character.toString(c)).append(' ');
                prompt = "MISSING LETTERS (" + difficulty.toUpperCase(Locale.ROOT) + ")! Complete: §f" + puzzle.toString().trim() + "§e. Type the full item/mob name (no spaces) to win " + reward + " Mangcoins!";
            }
            default -> throw new IllegalStateException("Unsupported chat game: " + type);
        }
        ChatGameSession session = new ChatGameSession(reward, answer);
        activeChatGames.put(type, session);
        Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + prompt);
        session.timeoutTaskId = Bukkit.getScheduler().runTaskLater(this, () -> {
            if (activeChatGames.remove(type, session)) {
                if (session.pollTaskId != -1) Bukkit.getScheduler().cancelTask(session.pollTaskId);
                Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + "The " + type + " game ended with no winner.");
            }
        }, 20L * 60L).getTaskId();
        if (type.equals("item")) {
            session.pollTaskId = Bukkit.getScheduler().runTaskTimer(this, () -> {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    Material target = Material.valueOf(session.answer);
                    Material main = player.getInventory().getItemInMainHand().getType();
                    Material off = player.getInventory().getItemInOffHand().getType();
                    if (main == target || off == target) {
                        finishChatGame("item", session, player);
                        break;
                    }
                }
            }, 1L, 5L).getTaskId();
        }
        if (sender != null) sender.sendMessage("§aStarted the " + (automatic ? "automatic " : "separate ") + type + " chat game for " + reward + " Mangcoins.");
        return true;
    }

    private void scheduleAutomaticMangcoinsGame() {
        long delayMinutes = ThreadLocalRandom.current().nextLong(60, 121);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!Bukkit.getOnlinePlayers().isEmpty()) {
                List<String> games = new ArrayList<>(List.of("item", "math", "scramble", "trivia", "guess", "reaction", "mobquiz", "missing"));
                games.removeIf(activeChatGames::containsKey);
                if (!games.isEmpty()) {
                    String type = games.get(ThreadLocalRandom.current().nextInt(games.size()));
                    int reward = ThreadLocalRandom.current().nextInt(20, 51);
                    startMangcoinsGame(null, type, reward, "medium", null, true);
                }
            }
            scheduleAutomaticMangcoinsGame();
        }, delayMinutes * 60L * 20L);
    }

    private static final class MangcoinsGamesHolder implements org.bukkit.inventory.InventoryHolder {
        @Override public Inventory getInventory() { return null; }
    }
    private final Map<UUID, Integer> mangcoinsPanelRewards = new HashMap<>();
    private final Map<UUID, String> mangcoinsPanelDifficulties = new HashMap<>();

    private boolean mangcoinsGamesPanelCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cThe games panel can only be opened in-game.");
            return true;
        }
        mangcoinsPanelRewards.putIfAbsent(player.getUniqueId(), 45);
        mangcoinsPanelDifficulties.putIfAbsent(player.getUniqueId(), "medium");
        openMangcoinsGamesPanel(player);
        return true;
    }

    private ItemStack mangcoinsPanelItem(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(java.util.Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private void openMangcoinsGamesPanel(Player player) {
        Inventory inv = Bukkit.createInventory(new MangcoinsGamesHolder(), 54, "§8Mangcoins Game Panel");
        ItemStack filler = mangcoinsPanelItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inv.setItem(i, filler);
        String[] names = {"Item Hunt", "Math Quiz", "Word Scramble", "Trivia", "Guess the Number", "Reaction Race", "Mob Quiz", "Missing Letters"};
        Material[] icons = {Material.DIAMOND, Material.PAPER, Material.BOOK, Material.KNOWLEDGE_BOOK, Material.COMPASS, Material.CLOCK, Material.CREEPER_SPAWN_EGG, Material.NAME_TAG};
        String[] types = {"item", "math", "scramble", "trivia", "guess", "reaction", "mobquiz", "missing"};
        int[] slots = {10, 12, 14, 16, 19, 21, 23, 25};
        for (int i = 0; i < types.length; i++) {
            String state = activeChatGames.containsKey(types[i]) ? "§cAlready running" : "§aClick to start";
            inv.setItem(slots[i], mangcoinsPanelItem(icons[i], "§e" + names[i], "§7Reward: §6" + mangcoinsPanelRewards.get(player.getUniqueId()) + " Mangcoins", state));
        }
        inv.setItem(29, mangcoinsPanelItem(Material.WRITABLE_BOOK, "§bDifficulty: §f" + mangcoinsPanelDifficulties.get(player.getUniqueId()), "§7Click to cycle Easy / Medium / Hard", "§7Used by Mob Quiz and Missing Letters"));
        inv.setItem(31, mangcoinsPanelItem(Material.GOLD_INGOT, "§6Reward: §e" + mangcoinsPanelRewards.get(player.getUniqueId()) + " Mangcoins", "§7Click to cycle the reward amount"));
        inv.setItem(45, mangcoinsPanelItem(Material.BARRIER, "§cCancel active games", "§7Click to stop every active chat game"));
        inv.setItem(49, mangcoinsPanelItem(Material.ARROW, "§eClose"));
        player.openInventory(inv);
    }

    @EventHandler
    public void mangcoinsGamesPanelClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MangcoinsGamesHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !event.isLeftClick()) return;
        if (!player.hasPermission("breezycore.admin")) {
            player.closeInventory();
            player.sendMessage("§cYou do not have permission to manage Mangcoins games.");
            return;
        }
        int slot = event.getRawSlot();
        UUID id = player.getUniqueId();
        if (slot == 49) { player.closeInventory(); return; }
        if (slot == 29) {
            String current = mangcoinsPanelDifficulties.getOrDefault(id, "medium");
            String next = switch (current) { case "easy" -> "medium"; case "medium" -> "hard"; default -> "easy"; };
            mangcoinsPanelDifficulties.put(id, next);
            openMangcoinsGamesPanel(player);
            return;
        }
        if (slot == 31) {
            int[] rewards = {20, 30, 40, 45, 50, 75, 100};
            int current = mangcoinsPanelRewards.getOrDefault(id, 45);
            int index = 0;
            for (int i = 0; i < rewards.length; i++) if (rewards[i] == current) index = i;
            mangcoinsPanelRewards.put(id, rewards[(index + 1) % rewards.length]);
            openMangcoinsGamesPanel(player);
            return;
        }
        if (slot == 45) {
            for (Map.Entry<String, ChatGameSession> entry : new ArrayList<>(activeChatGames.entrySet())) {
                ChatGameSession session = entry.getValue();
                if (activeChatGames.remove(entry.getKey(), session)) {
                    if (session.timeoutTaskId != -1) Bukkit.getScheduler().cancelTask(session.timeoutTaskId);
                    if (session.pollTaskId != -1) Bukkit.getScheduler().cancelTask(session.pollTaskId);
                }
            }
            Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + "All active Mangcoins games were cancelled by staff.");
            openMangcoinsGamesPanel(player);
            return;
        }
        String type = switch (slot) {
            case 10 -> "item"; case 12 -> "math"; case 14 -> "scramble"; case 16 -> "trivia";
            case 19 -> "guess"; case 21 -> "reaction"; case 23 -> "mobquiz"; case 25 -> "missing";
            default -> null;
        };
        if (type == null) return;
        if (startMangcoinsGame(player, type, mangcoinsPanelRewards.getOrDefault(id, 45), mangcoinsPanelDifficulties.getOrDefault(id, "medium"), null, false)) {
            player.closeInventory();
        } else openMangcoinsGamesPanel(player);
    }

    @EventHandler
    public void mangcoinsGamesPanelDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MangcoinsGamesHolder) event.setCancelled(true);
    }

    private void finishChatGame(String type, ChatGameSession session, Player winner) {
        if (!activeChatGames.remove(type, session)) return;
        if (session.timeoutTaskId != -1) Bukkit.getScheduler().cancelTask(session.timeoutTaskId);
        if (session.pollTaskId != -1) Bukkit.getScheduler().cancelTask(session.pollTaskId);
        UUID id = winner.getUniqueId();
        int previous = mangcoins.getOrDefault(id, 0);
        try { mangcoins.put(id, Math.addExact(previous, session.reward)); }
        catch (ArithmeticException exception) {
            mangcoins.put(id, previous);
            Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + winner.getName() + " won, but the Mangcoin reward could not be added because their balance is full.");
            return;
        }
        if (!saveMangcoins()) {
            mangcoins.put(id, previous);
            Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + "The game winner was found, but the reward could not be saved. Contact staff.");
            return;
        }
        winner.sendMessage("§6You earned §e" + session.reward + " Mangcoins§6!");
        Bukkit.broadcastMessage(BREEZY_ANNOUNCEMENT_PREFIX + winner.getName() + " won the " + type + " game and earned §6" + session.reward + " Mangcoins§e!");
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

    private boolean sellCommand(CommandSender sender,String[] args) {
        if(!(sender instanceof Player p)){sender.sendMessage("This command can only be used in-game.");return true;}
        if(args.length==0){openSellGui(p);return true;}
        p.sendMessage("Usage: /sell");return true;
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

    private boolean purchaseAuction(Player player, String id) {
        String root = "listings." + id;
        ItemStack item = auctions.getItemStack(root + ".item");
        if (!auctionListings().contains(id) || item == null
                || auctions.getLong(root + ".expires", Long.MAX_VALUE) <= Instant.now().toEpochMilli()) {
            player.sendMessage("§cThat listing is no longer available.");
            return false;
        }
        UUID seller;
        try {
            seller = UUID.fromString(auctions.getString(root + ".seller", ""));
        } catch (IllegalArgumentException exception) {
            player.sendMessage("§cThis listing has invalid seller data. Contact staff.");
            return false;
        }
        if (seller.equals(player.getUniqueId())) {
            player.sendMessage("§cYou cannot buy your own listing.");
            return false;
        }
        BigDecimal price = money(auctions.getString(root + ".price", "0"));
        if (!earnedMoney.contains(player.getUniqueId())) {
            player.sendMessage("§cYou must earn Money before buying items.");
            return false;
        }
        if (balance(player.getUniqueId()).compareTo(price) < 0) {
            player.sendMessage("§cYou do not have enough Money.");
            return false;
        }
        if (!giveItemSafely(player, item)) {
            player.sendMessage("§cMake room in your inventory before buying.");
            return false;
        }
        balances.put(player.getUniqueId(), balance(player.getUniqueId()).subtract(price));
        balances.put(seller, balance(seller).add(price));
        earnedMoney.add(seller);
        auctions.set(root, null);
        saveBalances();
        saveAuctions();
        recordTransaction("AH_BUY", player.getUniqueId(), seller, price,
                "Auction #" + id + " " + item.getAmount() + "x " + item.getType().name());
        player.sendMessage("§aPurchase complete. You bought " + item.getType().name() + " for " + formatCompact(price) + ".");
        Player sellerOnline = Bukkit.getPlayer(seller);
        if (sellerOnline != null && social.getBoolean("settings." + seller + ".auction-alerts", true))
            sellerOnline.sendMessage("§aYour auction #" + id + " sold for " + formatCompact(price) + ".");
        return true;
    }

    private boolean auctionCommand(CommandSender sender, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("history")) return progress.auctionHistory(sender, transactions);
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        expireAuctions();
        if(args.length==0||args[0].equalsIgnoreCase("browse")){openAuctionGui(player);return true;}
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
                BigDecimal price;
                try {
                    price = parseCompactAmount(args[1]);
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
                player.sendMessage("Listed " + hand.getAmount() + "x " + hand.getType().name() + " as auction #" + id + " for " + formatCompact(price) + ".");
                return true;
            }
            case "buy" -> {
                if (args.length != 2) {
                    player.sendMessage("Usage: /ah buy <listing-id>");
                    return true;
                }
                purchaseAuction(player, args[1]);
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
                player.sendMessage("Usage: /ah [browse|list <price>|buy <id>|cancel <id>]");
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
        // Keep expired listings in the owner's history so they can be renewed or returned.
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
        // Buy orders do not expire; they remain open until fulfilled or cancelled.
    }

    private boolean ordersCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game."); return true;
        }
        if(args.length==0||args[0].equalsIgnoreCase("browse")){openOrdersGui(player);return true;}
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
                if (material == null || !material.isItem() || material.isAir()) {
                    player.sendMessage("Enter a valid item material.");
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
                if (quantity < 1 || quantity > 2304 || price.signum() <= 0) {
                    player.sendMessage("Quantity must be 1–2304 and total price must be positive.");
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
                orders.set("next-id", id + 1);
                saveOrders();
                player.sendMessage("Created buy order #" + id + " for " + quantity + "x " + material.name()
                        + " at a total price of " + formatCompact(price) + ". Funds are only checked when fulfilled.");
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
                if (material == null || quantity < 1 || price.signum() <= 0) {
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
                org.bukkit.inventory.Inventory buyerInventory = Bukkit.createInventory(null, 36);
                Player onlineBuyer = Bukkit.getPlayer(buyer);
                if (onlineBuyer != null) buyerInventory.setStorageContents(onlineBuyer.getInventory().getStorageContents());
                else buyerInventory.setStorageContents(new ItemStack[36]);
                if (!buyerInventory.addItem(paymentItem.clone()).isEmpty()) {
                    player.sendMessage("The buyer needs inventory space. The order remains open."); return true;
                }
                player.getInventory().setStorageContents(simulated.getStorageContents());
                if (onlineBuyer != null) onlineBuyer.getInventory().setStorageContents(buyerInventory.getStorageContents());
                else {
                    List<ItemStack> pending = new ArrayList<>(orders.getList("pending-items." + buyer, List.of()).stream()
                            .filter(ItemStack.class::isInstance).map(ItemStack.class::cast).toList());
                    pending.add(paymentItem);
                    orders.set("pending-items." + buyer, pending);
                }
                balances.put(buyer, balance(buyer).subtract(price));
                balances.put(player.getUniqueId(), balance(player.getUniqueId()).add(price));
                earnedMoney.add(player.getUniqueId());
                orders.set(root, null);
                saveBalances();
                saveOrders();
                recordTransaction("ORDER_FULFILL", buyer, player.getUniqueId(), price, "Buy order #" + id);
                player.sendMessage("Fulfilled order #" + id + " and received " + formatCompact(price) + ".");
                if (onlineBuyer != null && social.getBoolean("settings." + buyer + ".order-alerts", true))
                    onlineBuyer.sendMessage("Your buy order #" + id + " was fulfilled.");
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
                player.sendMessage("Usage: /orders [browse [material]|create <material> <quantity> <total-price>|fulfill <id>|cancel <id>]");
                return true;
            }
        }
    }

    private boolean baltopCommand(CommandSender sender){openBaltopGui(sender);return true;}
}
