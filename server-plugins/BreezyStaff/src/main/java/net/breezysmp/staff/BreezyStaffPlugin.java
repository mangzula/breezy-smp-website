package net.breezysmp.staff;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Location;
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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CompletableFuture;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Gson;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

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
    private record PublicChatLine(long timestamp, String message) {}
    private final Map<UUID, ConcurrentLinkedDeque<PublicChatLine>> recentPublicChat = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> reportPages = new ConcurrentHashMap<>();
    private final HttpClient staffHttp = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final Gson staffGson = new Gson();
    private final AtomicBoolean staffSyncRunning = new AtomicBoolean(false);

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
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::beginStaffSync, 40L,
                Math.max(1200L, getConfig().getLong("website.staff-sync-seconds", 120L) * 20L));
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

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST)
    public void onChat(AsyncPlayerChatEvent event) {
        if (event.isCancelled()) return;
        Player speaker = event.getPlayer();
        String root = "mutes." + speaker.getUniqueId();
        long now = System.currentTimeMillis();
        boolean muted = false;
        synchronized (punishments) {
            if (punishments.contains(root)) {
                long expires = punishments.getLong(root + ".expires", 0L);
                if (expires == 0L || expires > now) muted = true;
                else {
                    punishments.set(root, null);
                    save(punishments, punishmentsFile);
                }
            }
        }
        if (muted) {
            event.setCancelled(true);
            speaker.sendMessage("§cYou are muted on Breezy SMP.");
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void captureRecentPublicChat(AsyncPlayerChatEvent event) {
        // AsyncPlayerChatEvent is public chat only; private messages are never captured here.
        Player speaker = event.getPlayer();
        long now = System.currentTimeMillis();
        ConcurrentLinkedDeque<PublicChatLine> lines = recentPublicChat.computeIfAbsent(
                speaker.getUniqueId(), ignored -> new ConcurrentLinkedDeque<>());
        lines.addLast(new PublicChatLine(now, event.getMessage()));
        while (lines.size() > 20) lines.pollFirst();
        long cutoff = now - 5 * 60_000L;
        while (!lines.isEmpty() && lines.peekFirst().timestamp() < cutoff) lines.pollFirst();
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


    // Advisory only: ore counts are not proof of cheating.
    private final Map<UUID, java.util.ArrayDeque<Long>> diamondBreaks = new java.util.HashMap<>();
    private final Map<UUID, Long> lastOreAlert = new java.util.HashMap<>();

    @EventHandler(ignoreCancelled = true)
    public void onOreBreak(org.bukkit.event.block.BlockBreakEvent event) {
        if (!getConfig().getBoolean("alerts.ore.enabled", true)) return;
        org.bukkit.Material material = event.getBlock().getType();
        if (material != Material.DIAMOND_ORE && material != Material.DEEPSLATE_DIAMOND_ORE) return;
        Player player = event.getPlayer();
        if (player.getGameMode() != org.bukkit.GameMode.SURVIVAL) return;
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        long window = Math.max(30, getConfig().getLong("alerts.ore.window-seconds", 300)) * 1000L;
        int threshold = Math.max(2, getConfig().getInt("alerts.ore.threshold", 12));
        var hits = diamondBreaks.computeIfAbsent(id, ignored -> new java.util.ArrayDeque<>());
        while (!hits.isEmpty() && hits.peekFirst() < now - window) hits.removeFirst();
        hits.addLast(now);
        if (hits.size() >= threshold && now - lastOreAlert.getOrDefault(id, 0L) >= window) {
            lastOreAlert.put(id, now);
            String detail = hits.size() + " diamond ore blocks in " + (window / 1000) + "s";
            String message = "§6[Staff Alert] §f" + player.getName() + " §7— " + detail
                    + " §e(review, not proof)";
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (hasStaffPermission(viewer.getUniqueId(), "staff.alerts")) viewer.sendMessage(message);
            }
            getLogger().info("[Staff Alert] " + player.getName() + " — " + detail);
            log("BreezyStaff", "ORE_ALERT", player.getName(), detail);
        }
    }

    @EventHandler
    public void clearOreTracking(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        diamondBreaks.remove(id);
        lastOreAlert.remove(id);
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

    private synchronized boolean save(YamlConfiguration yaml, File file) {
        if (yaml == null || file == null) return false;
        Path destination = file.toPath();
        Path temporary = destination.resolveSibling(destination.getFileName() + ".tmp");
        try {
            Files.createDirectories(destination.getParent());
            Files.writeString(temporary, yaml.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException exception) {
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) {}
            getLogger().severe("Could not save " + file.getName() + ": " + exception.getMessage());
            return false;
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
        int next = Math.max(1, audit.getInt("next-id", 1));
        var existing = audit.getConfigurationSection("entries");
        if (existing != null) {
            for (String key : existing.getKeys(false)) {
                try { next = Math.max(next, Integer.parseInt(key) + 1); }
                catch (NumberFormatException ignored) {}
            }
        }
        audit.set("entries." + next + ".time", Instant.now().toString());
        audit.set("entries." + next + ".actor", actor);
        audit.set("entries." + next + ".action", action);
        audit.set("entries." + next + ".target", target);
        audit.set("entries." + next + ".details", details);
        audit.set("next-id", next + 1);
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
            case "endersee" -> enderSeeCommand(sender, args);
            case "stafftp" -> teleportCommand(sender, args);
            case "report" -> reportCommand(sender, args);
            case "reports" -> reportsCommand(sender, args);
            case "reportclose" -> reportCloseCommand(sender, args);
            case "reportview" -> reportViewCommand(sender, args);
            case "stafflogs" -> staffLogsCommand(sender, args);
            case "history" -> historyCommand(sender, args);
            case "staff" -> staffMenuCommand(sender, args);
            case "staffnote" -> staffNoteCommand(sender, args);
            default -> false;
        };
    }



    private void beginStaffSync() {
        String base = getConfig().getString("website.api-base-url", "").replaceAll("/+$", "");
        String token = getConfig().getString("website.staff-token", "").trim();
        if (base.isBlank() || token.isBlank() || !staffSyncRunning.compareAndSet(false, true)) return;
        Bukkit.getScheduler().runTask(this, () -> {
            JsonObject snapshot = buildStaffSyncSnapshot();
            CompletableFuture.runAsync(() -> {
                try {
                    HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/server/staff-sync"))
                            .timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + token)
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(staffGson.toJson(snapshot))).build();
                    HttpResponse<String> response = staffHttp.send(request, HttpResponse.BodyHandlers.ofString());
                    if (response.statusCode() != 200) {
                        getLogger().warning("Staff portal sync returned HTTP " + response.statusCode() + ".");
                        return;
                    }
                    pollAppealDecisions(base, token);
                    pollReportDecisions(base, token);
                } catch (Exception exception) {
                    getLogger().warning("Could not synchronize BreezyStaff portal data: " + exception.getClass().getSimpleName());
                } finally {
                    staffSyncRunning.set(false);
                }
            });
        });
    }

    private JsonObject buildStaffSyncSnapshot() {
        JsonObject root = new JsonObject();
        JsonArray staff = new JsonArray();
        Map<UUID, String> roleMap = new java.util.LinkedHashMap<>();
        for (String value : getConfig().getStringList("owners")) addConfiguredRole(roleMap, value, "OWNER");
        for (String value : getConfig().getStringList("co-owners")) addConfiguredRole(roleMap, value, "CO_OWNER");
        var assigned = users.getConfigurationSection("roles");
        if (assigned != null) for (String value : assigned.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(value);
                roleMap.putIfAbsent(uuid, users.getString("roles." + value, "MEMBER").toUpperCase());
            } catch (IllegalArgumentException ignored) {}
        }
        for (Map.Entry<UUID, String> entry : roleMap.entrySet()) {
            String role = entry.getValue();
            if (!Set.of("OWNER", "CO_OWNER", "ADMIN", "MODERATOR", "JR_MOD", "SR_MOD", "HELPER").contains(role)) continue;
            JsonObject item = new JsonObject();
            item.addProperty("uuid", entry.getKey().toString());
            OfflinePlayer offline = Bukkit.getOfflinePlayer(entry.getKey());
            item.addProperty("username", offline.getName() == null ? "Unknown" : offline.getName());
            item.addProperty("role", role);
            staff.add(item);
        }
        root.add("staff", staff);

        JsonArray bans = new JsonArray();
        var banSection = punishments.getConfigurationSection("bans");
        if (banSection != null) for (String key : banSection.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                String path = "bans." + key;
                long issuedAt = punishments.getLong(path + ".issued-at", 0L);
                long expiresMillis = punishments.getLong(path + ".expires", 0L);
                long expiresAt = expiresMillis > 0 ? expiresMillis / 1000L : 0L;
                String status = expiresMillis > 0 && expiresMillis <= System.currentTimeMillis() ? "EXPIRED" : "ACTIVE";
                JsonObject item = new JsonObject();
                item.addProperty("punishmentId", punishments.getString(path + ".punishment-id", uuid + ":" + issuedAt));
                item.addProperty("uuid", uuid.toString());
                OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
                item.addProperty("username", offline.getName() == null ? key : offline.getName());
                item.addProperty("reason", punishments.getString(path + ".reason", "Banned from Breezy SMP"));
                item.addProperty("actorUuid", punishments.getString(path + ".actor", ""));
                item.addProperty("issuedAt", issuedAt);
                item.addProperty("expiresAt", expiresAt);
                item.addProperty("status", status);
                bans.add(item);
            } catch (IllegalArgumentException ignored) {}
        }
        root.add("bans", bans);

        JsonArray reportArray = new JsonArray();
        var reportSection = reports.getConfigurationSection("entries");
        if (reportSection != null) for (String id : reportSection.getKeys(false)) {
            String path = "entries." + id;
            try {
                JsonObject item = new JsonObject();
                item.addProperty("id", Integer.parseInt(id));
                item.addProperty("reporterUuid", reports.getString(path + ".reporter-uuid", ""));
                item.addProperty("reporterUsername", reports.getString(path + ".reporter-name", "Unknown"));
                item.addProperty("targetUuid", reports.getString(path + ".target-uuid", ""));
                item.addProperty("targetUsername", reports.getString(path + ".target-name", "Unknown"));
                item.addProperty("reason", reports.getString(path + ".reason", ""));
                item.addProperty("status", reports.getString(path + ".status", "OPEN"));
                item.addProperty("createdAt", reports.getString(path + ".created", ""));
                long closedAt = 0L;
                try { closedAt = Instant.parse(reports.getString(path + ".closed-at", "")).getEpochSecond(); }
                catch (RuntimeException ignored) {}
                item.addProperty("closedAt", closedAt);
                item.addProperty("closedByUuid", reports.getString(path + ".closed-by", ""));
                item.addProperty("resolution", reports.getString(path + ".resolution", ""));
                JsonObject evidence = new JsonObject();
                evidence.addProperty("targetOnline", reports.getBoolean(path + ".evidence.target-online", false));
                JsonObject targetLocation = new JsonObject();
                targetLocation.addProperty("world", reports.getString(path + ".evidence.target-location.world", ""));
                targetLocation.addProperty("x", reports.getDouble(path + ".evidence.target-location.x"));
                targetLocation.addProperty("y", reports.getDouble(path + ".evidence.target-location.y"));
                targetLocation.addProperty("z", reports.getDouble(path + ".evidence.target-location.z"));
                evidence.add("targetLocation", targetLocation);
                JsonObject reporterLocation = new JsonObject();
                reporterLocation.addProperty("world", reports.getString(path + ".evidence.reporter-location.world", ""));
                reporterLocation.addProperty("x", reports.getDouble(path + ".evidence.reporter-location.x"));
                reporterLocation.addProperty("y", reports.getDouble(path + ".evidence.reporter-location.y"));
                reporterLocation.addProperty("z", reports.getDouble(path + ".evidence.reporter-location.z"));
                evidence.add("reporterLocation", reporterLocation);
                JsonArray chat = new JsonArray();
                for (String line : reports.getStringList(path + ".evidence.recent-public-chat")) chat.add(line);
                evidence.add("recentPublicChat", chat);
                item.add("evidence", evidence);
                reportArray.add(item);
            } catch (NumberFormatException ignored) {}
        }
        root.add("reports", reportArray);

        JsonArray auditArray = new JsonArray();
        var auditSection = audit.getConfigurationSection("entries");
        if (auditSection != null) for (String id : auditSection.getKeys(false)) {
            try {
                String path = "entries." + id;
                JsonObject item = new JsonObject();
                item.addProperty("id", Integer.parseInt(id));
                item.addProperty("time", audit.getString(path + ".time", ""));
                item.addProperty("actor", audit.getString(path + ".actor", "Unknown"));
                item.addProperty("action", audit.getString(path + ".action", "UNKNOWN"));
                item.addProperty("target", audit.getString(path + ".target", "Unknown"));
                item.addProperty("details", audit.getString(path + ".details", ""));
                auditArray.add(item);
            } catch (NumberFormatException ignored) {}
        }
        root.add("audit", auditArray);
        return root;
    }

    private void addConfiguredRole(Map<UUID, String> roles, String value, String role) {
        try { roles.put(UUID.fromString(value), role); }
        catch (IllegalArgumentException ignored) { getLogger().warning("Ignoring invalid UUID in " + role + " configuration."); }
    }

    private void pollAppealDecisions(String base, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/server/appeal-decisions"))
                .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + token)
                .header("Accept", "application/json").GET().build();
        HttpResponse<String> response = staffHttp.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            getLogger().warning("Staff appeal decision poll returned HTTP " + response.statusCode() + ".");
            return;
        }
        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        JsonArray decisions = root.has("decisions") && root.get("decisions").isJsonArray()
                ? root.getAsJsonArray("decisions") : new JsonArray();
        for (var element : decisions) {
            if (!element.isJsonObject()) continue;
            JsonObject decision = element.getAsJsonObject();
            int appealId = decision.has("id") ? decision.get("id").getAsInt() : 0;
            if (appealId < 1) continue;
            CompletableFuture<Boolean> applied = new CompletableFuture<>();
            Bukkit.getScheduler().runTask(this, () -> {
                try { applied.complete(applyApprovedAppeal(decision)); }
                catch (Exception exception) { applied.completeExceptionally(exception); }
            });
            if (!applied.get(20, java.util.concurrent.TimeUnit.SECONDS)) continue;

            HttpRequest ack = HttpRequest.newBuilder(URI.create(base + "/api/server/appeal-ack"))
                    .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"appealId\":" + appealId + "}")).build();
            HttpResponse<String> ackResponse = staffHttp.send(ack, HttpResponse.BodyHandlers.ofString());
            if (ackResponse.statusCode() != 200) {
                getLogger().warning("Appeal #" + appealId + " was applied locally but acknowledgement returned HTTP " + ackResponse.statusCode() + ".");
            }
        }
    }

    private void pollReportDecisions(String base, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/server/report-decisions"))
                .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + token)
                .header("Accept", "application/json").GET().build();
        HttpResponse<String> response = staffHttp.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            getLogger().warning("Staff report decision poll returned HTTP " + response.statusCode() + ".");
            return;
        }
        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        JsonArray decisions = root.has("decisions") && root.get("decisions").isJsonArray()
                ? root.getAsJsonArray("decisions") : new JsonArray();
        for (var element : decisions) {
            if (!element.isJsonObject()) continue;
            JsonObject decision = element.getAsJsonObject();
            int reportId = decision.has("report_id") ? decision.get("report_id").getAsInt() : 0;
            String status = decision.has("status") ? decision.get("status").getAsString() : "";
            if (reportId < 1 || !Set.of("OPEN", "IN_PROGRESS", "CLOSED").contains(status)) continue;
            CompletableFuture<Boolean> applied = new CompletableFuture<>();
            Bukkit.getScheduler().runTask(this, () -> {
                try { applied.complete(applyWebsiteReportUpdate(decision)); }
                catch (Exception exception) { applied.completeExceptionally(exception); }
            });
            if (!applied.get(20, java.util.concurrent.TimeUnit.SECONDS)) continue;
            HttpRequest ack = HttpRequest.newBuilder(URI.create(base + "/api/server/report-ack"))
                    .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"reportId\":" + reportId + ",\"status\":\"" + status + "\"}")).build();
            HttpResponse<String> ackResponse = staffHttp.send(ack, HttpResponse.BodyHandlers.ofString());
            if (ackResponse.statusCode() != 200) {
                getLogger().warning("Report #" + reportId + " was applied locally but acknowledgement returned HTTP " + ackResponse.statusCode() + ".");
            }
        }
    }

    private boolean applyWebsiteReportUpdate(JsonObject decision) {
        int reportId = decision.has("report_id") ? decision.get("report_id").getAsInt() : 0;
        String status = decision.has("status") ? decision.get("status").getAsString() : "";
        String root = "entries." + reportId;
        if (reportId < 1 || !reports.contains(root + ".status")) {
            getLogger().warning("Website report #" + reportId + " is not present in local report storage.");
            return false;
        }
        String localStatus = reports.getString(root + ".status", "OPEN");
        if ("CLOSED".equalsIgnoreCase(localStatus) && !"CLOSED".equals(status)) {
            // Never reopen a report that was already resolved on the server.
            return true;
        }
        if ("OPEN".equals(status)) {
            reports.set(root + ".status", "OPEN");
        } else if ("IN_PROGRESS".equals(status)) {
            reports.set(root + ".status", "IN_PROGRESS");
            reports.set(root + ".assigned-to-uuid", decision.has("assigned_to_uuid")
                    ? decision.get("assigned_to_uuid").getAsString() : "");
            reports.set(root + ".assigned-to-name", decision.has("assigned_to_username")
                    ? decision.get("assigned_to_username").getAsString() : "");
        } else if ("CLOSED".equals(status)) {
            reports.set(root + ".status", "CLOSED");
            String closedBy = decision.has("closed_by_uuid") && !decision.get("closed_by_uuid").isJsonNull()
                    ? decision.get("closed_by_uuid").getAsString() : "WEBSITE";
            reports.set(root + ".closed-by", closedBy);
            long closedAt = decision.has("closed_at") && !decision.get("closed_at").isJsonNull()
                    ? decision.get("closed_at").getAsLong() : 0L;
            reports.set(root + ".closed-at", closedAt > 0 ? Instant.ofEpochSecond(closedAt).toString() : Instant.now().toString());
            reports.set(root + ".resolution", decision.has("resolution") && !decision.get("resolution").isJsonNull()
                    ? decision.get("resolution").getAsString() : "Reviewed through website staff portal");
            if (!"CLOSED".equalsIgnoreCase(localStatus)) {
                log("WEBSITE STAFF", "REPORT_CLOSED", String.valueOf(reportId),
                        reports.getString(root + ".resolution", "Reviewed through website staff portal"));
                try {
                    String reporterId = reports.getString(root + ".reporter-uuid", "");
                    Player reporter = Bukkit.getPlayer(UUID.fromString(reporterId));
                    if (reporter != null) reporter.sendMessage("§aYour report #" + reportId + " was reviewed by staff.");
                } catch (IllegalArgumentException ignored) {
                    getLogger().warning("Report #" + reportId + " has an invalid reporter UUID.");
                }
            }
        } else {
            return false;
        }
        return save(reports, reportsFile);
    }

    private boolean applyApprovedAppeal(JsonObject decision) {
        int appealId = decision.has("id") ? decision.get("id").getAsInt() : 0;
        String rawUuid = decision.has("player_uuid") ? decision.get("player_uuid").getAsString() : "";
        String punishmentId = decision.has("punishment_id") ? decision.get("punishment_id").getAsString() : "";
        UUID uuid;
        try {
            String compact = rawUuid.replace("-", "").toLowerCase(java.util.Locale.ROOT);
            if (!compact.matches("[0-9a-f]{32}")) return false;
            uuid = UUID.fromString(compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-"
                    + compact.substring(12, 16) + "-" + compact.substring(16, 20) + "-" + compact.substring(20));
        } catch (IllegalArgumentException exception) { return false; }
        String path = "bans." + uuid;
        long issuedAt = punishments.getLong(path + ".issued-at", 0L);
        String currentPunishmentId = punishments.getString(path + ".punishment-id", uuid + ":" + issuedAt);
        if (!punishments.contains(path) || !punishmentId.equals(currentPunishmentId)) {
            getLogger().warning("Approved appeal #" + appealId + " does not match the player's current ban; leaving it for manual review.");
            return false;
        }
        var banSection = punishments.getConfigurationSection(path);
        if (banSection == null) return false;
        Map<String, Object> previousBan = new java.util.LinkedHashMap<>(banSection.getValues(false));
        punishments.set(path, null);
        if (!save(punishments, punishmentsFile)) {
            punishments.createSection(path, previousBan);
            return false;
        }
        log("WEBSITE STAFF", "APPEAL_APPROVED", decision.has("player_username")
                ? decision.get("player_username").getAsString() : uuid.toString(), "Appeal #" + appealId);
        return true;
    }

    private void updateTabName(Player player) {
        String role = role(player.getUniqueId());
        String prefix = switch (role) {
            case "OWNER", "CO_OWNER" -> "§7[MEMBER] ";
            case "SR_MOD" -> "§2[SR MOD] ";
            case "JR_MOD" -> "§a[JR MOD] ";
            case "ADMIN" -> "§c[ADMIN] ";
            case "MODERATOR" -> "§2[MOD] ";
            case "HELPER" -> "§a[HELPER] ";
            default -> "§7[MEMBER] ";
        };
        player.setPlayerListName(prefix + "§f" + player.getName());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("staffrole")) return super.onTabComplete(sender, command, alias, args);
        if (sender instanceof Player player && !hasStaffPermission(player.getUniqueId(), "staff.roles.manage")) return List.of();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(java.util.Locale.ROOT);
            List<String> names = new ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers())
                if (online.getName().toLowerCase(java.util.Locale.ROOT).startsWith(prefix)) names.add(online.getName());
            return names;
        }
        if (args.length == 2) {
            String prefix = args[1].toUpperCase(java.util.Locale.ROOT);
            int priority = sender instanceof Player player ? rolePriority(role(player.getUniqueId())) : Integer.MAX_VALUE;
            List<String> roles = new ArrayList<>();
            for (String candidate : List.of("OWNER", "CO_OWNER", "ADMIN", "SR_MOD", "MODERATOR", "JR_MOD", "HELPER", "MEMBER"))
                if (candidate.startsWith(prefix) && rolePriority(candidate) < priority) roles.add(candidate);
            return roles;
        }
        return List.of();
    }

    private boolean roleCommand(CommandSender sender, String[] args) {
        Player actor = sender instanceof Player player ? player : null;
        if (actor != null && !hasStaffPermission(actor.getUniqueId(), "staff.roles.manage")) {
            sender.sendMessage("You do not have permission to manage staff roles.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /staffrole <player> <OWNER|CO_OWNER|ADMIN|SR_MOD|MODERATOR|JR_MOD|HELPER|MEMBER>");
            return true;
        }
        String requested = args[1].toUpperCase(java.util.Locale.ROOT);
        requested = switch (requested) {
            case "MOD" -> "MODERATOR";
            case "JRMOD" -> "JR_MOD";
            case "SRMOD" -> "SR_MOD";
            case "COOWNER" -> "CO_OWNER";
            default -> requested;
        };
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
            case "SR_MOD" -> 70;
            case "MODERATOR" -> 60;
            case "JR_MOD" -> 50;
            case "HELPER" -> 40;
            default -> 0;
        };
    }

    private boolean hasStaffPermission(CommandSender sender, String permission) {
        return !(sender instanceof Player player) || hasStaffPermission(player.getUniqueId(), permission);
    }

    private boolean canModerateTarget(CommandSender sender, UUID targetId) {
        if (!(sender instanceof Player actor)) return true; // Server console is trusted.
        if (actor.getUniqueId().equals(targetId)) {
            actor.sendMessage("§cYou cannot use staff moderation actions on yourself.");
            return false;
        }
        int actorPriority = rolePriority(role(actor.getUniqueId()));
        int targetPriority = rolePriority(role(targetId));
        if (targetPriority >= actorPriority) {
            actor.sendMessage("§cYou cannot moderate a player with an equal or higher staff role.");
            return false;
        }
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
        if (!hasStaffPermission(sender, "moderation.ban")) {
            sender.sendMessage("You do not have permission to ban players.");
            return true;
        }
        if (args.length < 3) { sender.sendMessage("Usage: /ban <player> <duration|perm> <reason>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
        long expires;
        try { expires = parseDuration(args[1]); }
        catch (RuntimeException ex) { sender.sendMessage("Invalid duration. Use 30m, 2h, 7d, or perm."); return true; }
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        String root = "bans." + target.getUniqueId();
        punishments.set(root + ".expires", expires);
        punishments.set(root + ".issued-at", System.currentTimeMillis() / 1000L);
        punishments.set(root + ".punishment-id", UUID.randomUUID().toString());
        punishments.set(root + ".reason", reason);
        punishments.set(root + ".actor", sender instanceof Player staffActor ? staffActor.getUniqueId().toString() : "CONSOLE");
        save(punishments, punishmentsFile);
        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) online.kickPlayer("§cYou are banned from Breezy SMP.\n§7Reason: " + reason);
        log(sender.getName(), "BAN", args[0], reason + " | expires=" + expires);
        sender.sendMessage("Banned " + args[0] + ".");
        return true;
    }

    private boolean unbanCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "moderation.unban")) {
            sender.sendMessage("You do not have permission to unban players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /unban <player>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
        punishments.set("bans." + target.getUniqueId(), null);
        save(punishments, punishmentsFile);
        log(sender.getName(), "UNBAN", args[0], "");
        sender.sendMessage("Unbanned " + args[0] + ".");
        return true;
    }

    private boolean kickCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "moderation.kick")) {
            sender.sendMessage("You do not have permission to kick players."); return true;
        }
        if (args.length < 2) { sender.sendMessage("Usage: /kick <player> <reason>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        target.kickPlayer("§cYou were kicked.\n§7Reason: " + reason);
        log(sender.getName(), "KICK", target.getName(), reason);
        sender.sendMessage("Kicked " + target.getName() + ".");
        return true;
    }

    private boolean warnCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "moderation.warn")) {
            sender.sendMessage("You do not have permission to warn players."); return true;
        }
        if (args.length < 2) { sender.sendMessage("Usage: /warn <player> <reason>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        int count = punishments.getInt("warnings." + target.getUniqueId() + ".count", 0) + 1;
        punishments.set("warnings." + target.getUniqueId() + ".count", count);
        punishments.set("warnings." + target.getUniqueId() + ".entries." + count + ".reason", reason);
        punishments.set("warnings." + target.getUniqueId() + ".entries." + count + ".actor", sender instanceof Player staffActor ? staffActor.getUniqueId().toString() : "CONSOLE");
        punishments.set("warnings." + target.getUniqueId() + ".entries." + count + ".time", Instant.now().toString());
        save(punishments, punishmentsFile);
        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) online.sendMessage("§cYou have been warned: §f" + reason);
        log(sender.getName(), "WARN", args[0], reason);
        sender.sendMessage("Warned " + args[0] + ".");
        return true;
    }

    private boolean muteCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "moderation.mute")) {
            sender.sendMessage("You do not have permission to mute players."); return true;
        }
        if (args.length < 3) { sender.sendMessage("Usage: /mute <player> <duration> <reason>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
        long expires;
        try { expires = parseDuration(args[1]); }
        catch (RuntimeException ex) { sender.sendMessage("Use a duration like 30m, 2h, or 7d."); return true; }
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        String root = "mutes." + target.getUniqueId();
        punishments.set(root + ".expires", expires);
        punishments.set(root + ".reason", reason);
        save(punishments, punishmentsFile);
        log(sender.getName(), "MUTE", args[0], reason + " | expires=" + expires);
        sender.sendMessage("Muted " + args[0] + ".");
        return true;
    }

    private boolean unmuteCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "moderation.mute")) {
            sender.sendMessage("You do not have permission to unmute players."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /unmute <player>"); return true; }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
        punishments.set("mutes." + target.getUniqueId(), null);
        save(punishments, punishmentsFile);
        log(sender.getName(), "UNMUTE", args[0], "");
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
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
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


    private boolean enderSeeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.inventory")) {
            sender.sendMessage("You do not have permission to inspect ender chests."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /endersee <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
        actor.openInventory(target.getEnderChest());
        log(actor.getName(), "ENDERCHEST_INSPECT", target.getName(), "Opened player ender chest");
        return true;
    }

    private boolean inventoryCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor) || !hasStaffPermission(actor.getUniqueId(), "moderation.inventory")) {
            sender.sendMessage("You do not have permission to inspect inventories."); return true;
        }
        if (args.length != 1) { sender.sendMessage("Usage: /invsee <player>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) { sender.sendMessage("That player is not online."); return true; }
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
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
        if (!canModerateTarget(sender, target.getUniqueId())) return true;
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
        if (!args[0].matches("[A-Za-z0-9_]{3,16}")) {
            sender.sendMessage("Enter a valid Minecraft username."); return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (target.getUniqueId().equals(reporter.getUniqueId())) {
            sender.sendMessage("You cannot report yourself."); return true;
        }
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)).trim();
        if (reason.isBlank() || reason.length() > 300) {
            sender.sendMessage("Reports must contain a reason under 300 characters."); return true;
        }
        String cooldownPath = "report-cooldowns." + reporter.getUniqueId();
        long lastReport = reports.getLong(cooldownPath, 0L);
        long now = System.currentTimeMillis();
        long wait = 30_000L - (now - lastReport);
        if (wait > 0) {
            sender.sendMessage("§cPlease wait " + Math.max(1, (wait + 999) / 1000) + "s before submitting another report.");
            return true;
        }
        int id = reports.getInt("next-id", 1);
        String root = "entries." + id;
        reports.set(root + ".reporter-uuid", reporter.getUniqueId().toString());
        reports.set(root + ".reporter-name", reporter.getName());
        reports.set(root + ".target-uuid", target.getUniqueId().toString());
        reports.set(root + ".target-name", args[0]);
        reports.set(root + ".reason", reason);
        reports.set(root + ".status", "OPEN");
        reports.set(root + ".created", Instant.now().toString());
        Player reportedPlayer = Bukkit.getPlayer(target.getUniqueId());
        Location targetLocation = reportedPlayer == null ? null : reportedPlayer.getLocation();
        Location reporterLocation = reporter.getLocation();
        reports.set(root + ".evidence.target-online", reportedPlayer != null);
        if (targetLocation != null && targetLocation.getWorld() != null) {
            reports.set(root + ".evidence.target-location.world", targetLocation.getWorld().getName());
            reports.set(root + ".evidence.target-location.x", targetLocation.getX());
            reports.set(root + ".evidence.target-location.y", targetLocation.getY());
            reports.set(root + ".evidence.target-location.z", targetLocation.getZ());
        }
        if (reporterLocation.getWorld() != null) {
            reports.set(root + ".evidence.reporter-location.world", reporterLocation.getWorld().getName());
            reports.set(root + ".evidence.reporter-location.x", reporterLocation.getX());
            reports.set(root + ".evidence.reporter-location.y", reporterLocation.getY());
            reports.set(root + ".evidence.reporter-location.z", reporterLocation.getZ());
        }
        java.util.List<String> chatEvidence = new java.util.ArrayList<>();
        ConcurrentLinkedDeque<PublicChatLine> recent = recentPublicChat.get(target.getUniqueId());
        if (recent != null) {
            long cutoff = now - 5 * 60_000L;
            for (PublicChatLine line : recent) {
                if (line.timestamp() >= cutoff && chatEvidence.size() < 10) {
                    chatEvidence.add(Instant.ofEpochMilli(line.timestamp()) + " " + args[0] + ": " + line.message());
                }
            }
        }
        reports.set(root + ".evidence.recent-public-chat", chatEvidence);
        reports.set(cooldownPath, now);
        reports.set("next-id", id + 1);
        save(reports, reportsFile);
        log(reporter.getName(), "PLAYER_REPORT", args[0], "Report #" + id + ": " + reason);
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (hasStaffPermission(staff.getUniqueId(), "reports.review")) {
                staff.sendMessage("§c[Report #" + id + "] §f" + reporter.getName() + " reported " + args[0] + ": " + reason);
            }
        }
        sender.sendMessage("§aReport #" + id + " submitted to staff.");
        return true;
    }

    private boolean reportsCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "reports.review")) {
            sender.sendMessage("You do not have permission to view reports."); return true;
        }
        if (args.length > 1) { sender.sendMessage("Usage: /reports [page]"); return true; }
        int page = 1;
        if (args.length == 1) {
            try { page = Integer.parseInt(args[0]); }
            catch (NumberFormatException exception) { sender.sendMessage("Enter a valid page number."); return true; }
            if (page < 1) { sender.sendMessage("Page must be 1 or greater."); return true; }
        }
        if (sender instanceof Player staff) {
            openReportsMenu(staff, page);
            return true;
        }
        List<Integer> ids = openReportIds();
        if (ids.isEmpty()) { sender.sendMessage("§7No open reports."); return true; }
        int pageSize = 8;
        int pages = (ids.size() + pageSize - 1) / pageSize;
        if (page > pages) { sender.sendMessage("There are only " + pages + " report pages."); return true; }
        sender.sendMessage("§6§lOpen Breezy SMP Reports §7(Page " + page + "/" + pages + ")");
        int start = (page - 1) * pageSize;
        for (int i = start; i < Math.min(start + pageSize, ids.size()); i++) {
            String id = String.valueOf(ids.get(i));
            String root = "entries." + id;
            sender.sendMessage("§e#" + id + " §f" + reports.getString(root + ".reporter-name", "Unknown")
                    + " → " + reports.getString(root + ".target-name", "Unknown") + " §7— "
                    + reports.getString(root + ".reason", ""));
        }
        return true;
    }

    private List<Integer> openReportIds() {
        List<Integer> ids = new ArrayList<>();
        var entries = reports.getConfigurationSection("entries");
        if (entries == null) return ids;
        for (String id : entries.getKeys(false)) {
            if (!"OPEN".equalsIgnoreCase(reports.getString("entries." + id + ".status", "OPEN"))) continue;
            try { ids.add(Integer.parseInt(id)); } catch (NumberFormatException ignored) {}
        }
        ids.sort(java.util.Comparator.reverseOrder());
        return ids;
    }

    private ItemStack reportMenuItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private String reportLoreText(String value, int maximum) {
        if (value == null || value.isBlank()) return "Not available";
        return value.length() > maximum ? value.substring(0, maximum - 3) + "..." : value;
    }

    private void openReportsMenu(Player staff, int page) {
        List<Integer> ids = openReportIds();
        int pageSize = 45;
        int maxPage = Math.max(1, (ids.size() + pageSize - 1) / pageSize);
        int safePage = Math.min(Math.max(1, page), maxPage);
        reportPages.put(staff.getUniqueId(), safePage);
        Inventory menu = Bukkit.createInventory(null, 54, "§cBreezy SMP Reports");
        int start = (safePage - 1) * pageSize;
        for (int index = start; index < Math.min(start + pageSize, ids.size()); index++) {
            String id = String.valueOf(ids.get(index));
            String root = "entries." + id;
            menu.setItem(index - start, reportMenuItem(Material.PAPER, "§eReport #" + id, List.of(
                    "§7From: §f" + reportLoreText(reports.getString(root + ".reporter-name", "Unknown"), 30),
                    "§7About: §f" + reportLoreText(reports.getString(root + ".target-name", "Unknown"), 30),
                    "§7Reason: §f" + reportLoreText(reports.getString(root + ".reason", "No reason supplied"), 65),
                    "§8Click to review"
            )));
        }
        menu.setItem(45, reportMenuItem(Material.ARROW, "§ePrevious page", List.of("§7Page " + safePage + " of " + maxPage)));
        menu.setItem(49, reportMenuItem(Material.BOOK, "§fOpen reports: §e" + ids.size(),
                List.of("§7Select a report to review it.")));
        menu.setItem(53, reportMenuItem(Material.ARROW, "§eNext page", List.of("§7Page " + safePage + " of " + maxPage)));
        staff.openInventory(menu);
    }

    private void openReportDetail(Player staff, String id) {
        String root = "entries." + id;
        if (!reports.contains(root + ".status") || !"OPEN".equalsIgnoreCase(reports.getString(root + ".status"))) {
            staff.sendMessage("§cThat report is no longer open.");
            openReportsMenu(staff, reportPages.getOrDefault(staff.getUniqueId(), 1));
            return;
        }
        Inventory menu = Bukkit.createInventory(null, 27, "§cReport #" + id);
        menu.setItem(11, reportMenuItem(Material.BARRIER, "§cClose report", List.of(
                "§7Mark this report as reviewed.",
                "§eClick to confirm."
        )));
        menu.setItem(15, reportMenuItem(Material.ARROW, "§eBack to reports", List.of("§7Return to the open report list.")));
        List<String> details = new ArrayList<>(List.of(
                "§7Reporter: §f" + reports.getString(root + ".reporter-name", "Unknown"),
                "§7Target: §f" + reports.getString(root + ".target-name", "Unknown"),
                "§7Reason: §f" + reportLoreText(reports.getString(root + ".reason", ""), 100),
                "§7Created: §f" + reports.getString(root + ".created", "Unknown"),
                "§7Target online: §f" + reports.getBoolean(root + ".evidence.target-online", false)
        ));
        String world = reports.getString(root + ".evidence.target-location.world", "");
        if (!world.isBlank()) {
            details.add("§7Target location: §f" + world + " "
                    + reports.getDouble(root + ".evidence.target-location.x") + ", "
                    + reports.getDouble(root + ".evidence.target-location.y") + ", "
                    + reports.getDouble(root + ".evidence.target-location.z"));
        }
        details.add("§6Recent public chat:");
        List<String> chat = reports.getStringList(root + ".evidence.recent-public-chat");
        if (chat.isEmpty()) details.add("§8No recent public chat captured.");
        else for (String line : chat.stream().limit(5).toList()) {
            details.add("§8" + reportLoreText(line, 90));
        }
        menu.setItem(4, reportMenuItem(Material.WRITTEN_BOOK, "§fReport details", details));
        staff.openInventory(menu);
    }

    private void openReportCloseConfirm(Player staff, String id) {
        Inventory menu = Bukkit.createInventory(null, 27, "§4Close #" + id + "?");
        menu.setItem(11, reportMenuItem(Material.GREEN_WOOL, "§aConfirm close", List.of(
                "§7This marks the report as reviewed.",
                "§cThis cannot be undone from this menu."
        )));
        menu.setItem(15, reportMenuItem(Material.RED_WOOL, "§cCancel", List.of("§7Return to report details.")));
        staff.openInventory(menu);
    }

    @EventHandler
    public void onReportMenuDrag(InventoryDragEvent event) {
        String title = event.getView().getTitle();
        if ("§cBreezy SMP Reports".equals(title)
                || title.startsWith("§cReport #")
                || title.startsWith("§4Close #")) {
            event.setCancelled(true);
        }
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
                reportCloseCommand(staff, new String[]{id, "Reviewed through in-game report menu"});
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
            if (name == null || !name.startsWith("§eReport #")) return;
            openReportDetail(staff, name.substring("§eReport #".length()));
            return;
        }
        String id = title.substring("§cReport #".length());
        if (slot == 15) { openReportsMenu(staff, reportPages.getOrDefault(staff.getUniqueId(), 1)); return; }
        if (slot == 11) openReportCloseConfirm(staff, id);
    }

    @EventHandler
    public void onStaffPlayerQuit(PlayerQuitEvent event) {
        reportPages.remove(event.getPlayer().getUniqueId());
    }

    private boolean staffMenuCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Use /staff in-game."); return true;
        }
        if (role(player.getUniqueId()).equals("MEMBER")) {
            player.sendMessage("§cStaff only."); return true;
        }
        openStaffMenu(player);
        return true;
    }

    private void openStaffMenu(Player player) {
        Inventory menu = Bukkit.createInventory(null, 27, "§cBreezy Staff");
        if (hasStaffPermission(player.getUniqueId(), "reports.review"))
            menu.setItem(11, reportMenuItem(Material.PAPER, "§cReports", List.of("§7Review open reports")));
        if (hasStaffPermission(player.getUniqueId(), "staff.audit.view")) {
            menu.setItem(13, reportMenuItem(Material.BOOK, "§cAudit log", List.of("§7View recent staff actions")));
            menu.setItem(15, reportMenuItem(Material.PLAYER_HEAD, "§cPlayer history", List.of("§7Select an online player")));
        }
        menu.setItem(22, reportMenuItem(Material.BARRIER, "§cClose", List.of()));
        player.openInventory(menu);
    }

    private void openHistoryPlayers(Player player, int page) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.sort(java.util.Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        int pages = Math.max(1, (online.size() + 44) / 45);
        page = Math.max(1, Math.min(page, pages));
        Inventory menu = Bukkit.createInventory(null, 54, "§cStaff Players " + page);
        for (int i = 0; i < 45 && (page - 1) * 45 + i < online.size(); i++) {
            Player target = online.get((page - 1) * 45 + i);
            ItemStack head = reportMenuItem(Material.PLAYER_HEAD, "§f" + target.getName(), List.of("§7View history"));
            var meta = head.getItemMeta();
            if (meta instanceof org.bukkit.inventory.meta.SkullMeta skull) {
                skull.setOwningPlayer(target); head.setItemMeta(skull);
            }
            menu.setItem(i, head);
        }
        if (page > 1) menu.setItem(45, reportMenuItem(Material.ARROW, "§fPrevious", List.of()));
        menu.setItem(49, reportMenuItem(Material.BARRIER, "§cBack", List.of()));
        if (page < pages) menu.setItem(53, reportMenuItem(Material.ARROW, "§fNext", List.of()));
        player.openInventory(menu);
    }

    @EventHandler
    public void onStaffMenuDrag(InventoryDragEvent event) {
        String title = event.getView().getTitle();
        if (title.equals("§cBreezy Staff") || title.startsWith("§cStaff Players ")) event.setCancelled(true);
    }

    @EventHandler
    public void onStaffMenuClick(InventoryClickEvent event) {
        String title = event.getView().getTitle();
        if (!title.equals("§cBreezy Staff") && !title.startsWith("§cStaff Players ")) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (role(player.getUniqueId()).equals("MEMBER")) { player.closeInventory(); return; }
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        if (title.equals("§cBreezy Staff")) {
            if (slot == 22) { player.closeInventory(); return; }
            if (slot == 11 && hasStaffPermission(player.getUniqueId(), "reports.review")) {
                reportsCommand(player, new String[0]); return;
            }
            if (!hasStaffPermission(player.getUniqueId(), "staff.audit.view")) return;
            if (slot == 13) { player.closeInventory(); staffLogsCommand(player, new String[0]); }
            if (slot == 15) openHistoryPlayers(player, 1);
            return;
        }
        if (!hasStaffPermission(player.getUniqueId(), "staff.audit.view")) { player.closeInventory(); return; }
        int page;
        try { page = Integer.parseInt(title.substring("§cStaff Players ".length())); }
        catch (NumberFormatException ex) { return; }
        if (slot == 49) { openStaffMenu(player); return; }
        if (slot == 45) { openHistoryPlayers(player, page - 1); return; }
        if (slot == 53) { openHistoryPlayers(player, page + 1); return; }
        ItemStack item = event.getCurrentItem();
        if (slot >= 45 || item == null || !(item.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta skull)
                || skull.getOwningPlayer() == null) return;
        String target = skull.getOwningPlayer().getUniqueId().toString();
        // Resolve the stored UUID rather than trusting a display name.
        OfflinePlayer selected = Bukkit.getOfflinePlayer(UUID.fromString(target));
        if (selected.getName() == null) return;
        player.closeInventory();
        historyCommand(player, new String[]{selected.getName()});
    }

    private boolean staffNoteCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "staff.notes")) {
            sender.sendMessage("You do not have permission to view or add staff notes."); return true;
        }
        if (args.length < 2) {
            sender.sendMessage("Usage: /staffnote <player> <list|add> [note or page]"); return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        UUID id = target.getUniqueId();
        String root = "staff-notes." + id;
        if (args[1].equalsIgnoreCase("add")) {
            if (args.length < 3) { sender.sendMessage("Usage: /staffnote <player> add <note>"); return true; }
            String note = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
            if (note.length() > 500) { sender.sendMessage("Note must be 500 characters or fewer."); return true; }
            int n = punishments.getInt(root + ".count", 0) + 1;
            String entry = root + ".entries." + n;
            punishments.set(entry + ".note", note);
            punishments.set(entry + ".actor", sender.getName());
            punishments.set(entry + ".time", Instant.now().toString());
            punishments.set(root + ".count", n);
            save(punishments, punishmentsFile);
            log(sender.getName(), "STAFF_NOTE", id.toString(), note);
            sender.sendMessage("§aStaff note added."); return true;
        }
        if (!args[1].equalsIgnoreCase("list") || args.length > 3) {
            sender.sendMessage("Usage: /staffnote <player> <list|add> [note or page]"); return true;
        }
        int page = 1;
        if (args.length == 3) {
            try { page = Integer.parseInt(args[2]); }
            catch (NumberFormatException ex) { sender.sendMessage("Invalid page."); return true; }
        }
        int count = punishments.getInt(root + ".count", 0);
        int pages = Math.max(1, (count + 4) / 5);
        if (page < 1 || page > pages) { sender.sendMessage("Invalid page. Total pages: " + pages); return true; }
        sender.sendMessage("§cStaff notes for " + args[0] + " §7(" + page + "/" + pages + ")");
        if (count == 0) sender.sendMessage("§7No notes.");
        for (int n = count - (page - 1) * 5; n > Math.max(0, count - page * 5); n--) {
            String entry = root + ".entries." + n;
            sender.sendMessage("§7#" + n + " " + punishments.getString(entry + ".actor", "Unknown")
                    + " §8| §7" + punishments.getString(entry + ".time", "") + " §f"
                    + punishments.getString(entry + ".note", ""));
        }
        return true;
    }

    private boolean historyCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "staff.audit.view")) {
            sender.sendMessage("You do not have permission to view player history.");
            return true;
        }
        if (args.length < 1 || args.length > 2) {
            sender.sendMessage("Usage: /history <player> [page]");
            return true;
        }
        int page = 1;
        if (args.length == 2) {
            try { page = Integer.parseInt(args[1]); }
            catch (NumberFormatException ex) { sender.sendMessage("Invalid page."); return true; }
            if (page < 1) { sender.sendMessage("Invalid page."); return true; }
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        UUID id = target.getUniqueId();
        String name = target.getName() == null ? args[0] : target.getName();
        String ban = "bans." + id;
        String mute = "mutes." + id;
        String warnings = "warnings." + id;
        long now = System.currentTimeMillis();
        long banExpiry = punishments.getLong(ban + ".expires", -1);
        long muteExpiry = punishments.getLong(mute + ".expires", -1);
        boolean banned = banExpiry == 0 || banExpiry > now;
        boolean muted = muteExpiry == 0 || muteExpiry > now;
        int count = punishments.getInt(warnings + ".count", 0);
        int pages = Math.max(1, (count + 7) / 8);
        if (page > pages) { sender.sendMessage("There are only " + pages + " pages."); return true; }
        sender.sendMessage("§c§lPlayer history: §f" + name + " §7(" + page + "/" + pages + ")");
        sender.sendMessage("§7Ban: " + (banned ? "§cActive - " + punishments.getString(ban + ".reason", "Unknown") : "§aNone"));
        sender.sendMessage("§7Mute: " + (muted ? "§cActive - " + punishments.getString(mute + ".reason", "Unknown") : "§aNone"));
        sender.sendMessage("§7Warnings: §f" + count);
        if (hasStaffPermission(sender, "staff.notes")) {
            int notes = punishments.getInt("staff-notes." + id + ".count", 0);
            sender.sendMessage("§7Private staff notes: §f" + notes + " §8(/staffnote " + name + " list)");
        }
        for (int n = count - (page - 1) * 8; n > Math.max(0, count - page * 8); n--) {
            String root = warnings + ".entries." + n;
            sender.sendMessage("§7#" + n + " §f" + punishments.getString(root + ".reason", "Unknown")
                    + " §8| §7" + punishments.getString(root + ".time", "Unknown"));
        }
        return true;
    }

    private boolean staffLogsCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "staff.audit.view")) {
            sender.sendMessage("You do not have permission to view staff audit logs."); return true;
        }
        int page = 1;
        if (args.length > 1) { sender.sendMessage("Usage: /stafflogs [page]"); return true; }
        if (args.length == 1) {
            try { page = Integer.parseInt(args[0]); }
            catch (NumberFormatException exception) { sender.sendMessage("Enter a valid page number."); return true; }
            if (page < 1) { sender.sendMessage("Page must be 1 or greater."); return true; }
        }
        var entries = audit.getConfigurationSection("entries");
        if (entries == null || entries.getKeys(false).isEmpty()) {
            sender.sendMessage("§7No staff audit entries have been recorded."); return true;
        }
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        for (String key : entries.getKeys(false)) {
            try { ids.add(Integer.parseInt(key)); } catch (NumberFormatException ignored) {}
        }
        ids.sort(java.util.Comparator.reverseOrder());
        int pageSize = 8;
        int pages = Math.max(1, (ids.size() + pageSize - 1) / pageSize);
        if (page > pages) { sender.sendMessage("There are only " + pages + " audit pages."); return true; }
        sender.sendMessage("§6§lBreezyStaff Audit §7(Page " + page + "/" + pages + ")");
        int start = (page - 1) * pageSize;
        for (int i = start; i < Math.min(start + pageSize, ids.size()); i++) {
            String root = "entries." + ids.get(i);
            String time = audit.getString(root + ".time", "Unknown time");
            String actor = audit.getString(root + ".actor", "Unknown");
            String action = audit.getString(root + ".action", "UNKNOWN");
            String target = audit.getString(root + ".target", "Unknown");
            String details = audit.getString(root + ".details", "");
            if (details.length() > 100) details = details.substring(0, 97) + "...";
            sender.sendMessage("§e#" + ids.get(i) + " §7" + time + " §f" + actor + " §8» §c" + action
                    + " §7→ §f" + target + (details.isBlank() ? "" : " §8— §7" + details));
        }
        return true;
    }

    private boolean reportViewCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "reports.review")) {
            sender.sendMessage("You do not have permission to view reports."); return true;
        }
        if (args.length != 1 || !args[0].matches("[0-9]{1,9}")) {
            sender.sendMessage("Usage: /reportview <id>"); return true;
        }
        String root = "entries." + args[0];
        if (!reports.contains(root + ".status")) {
            sender.sendMessage("That report does not exist."); return true;
        }
        sender.sendMessage("§6§lBreezy SMP Report #" + args[0]);
        sender.sendMessage("§7Status: §f" + reports.getString(root + ".status", "OPEN"));
        sender.sendMessage("§7Reporter: §f" + reports.getString(root + ".reporter-name", "Unknown")
                + " §8(" + reports.getString(root + ".reporter-uuid", "Unknown") + ")");
        sender.sendMessage("§7Target: §f" + reports.getString(root + ".target-name", "Unknown")
                + " §8(" + reports.getString(root + ".target-uuid", "Unknown") + ")");
        sender.sendMessage("§7Reason: §f" + reports.getString(root + ".reason", ""));
        sender.sendMessage("§7Submitted: §f" + reports.getString(root + ".created", "Unknown"));
        if (reports.getBoolean(root + ".evidence.target-online", false)) {
            sender.sendMessage("§7Target location: §f" + reports.getString(root + ".evidence.target-location.world", "Unknown")
                    + " " + reports.getDouble(root + ".evidence.target-location.x") + ", "
                    + reports.getDouble(root + ".evidence.target-location.y") + ", "
                    + reports.getDouble(root + ".evidence.target-location.z"));
        } else sender.sendMessage("§7Target location: §fTarget was offline when reported.");
        sender.sendMessage("§7Reporter location: §f" + reports.getString(root + ".evidence.reporter-location.world", "Unknown")
                + " " + reports.getDouble(root + ".evidence.reporter-location.x") + ", "
                + reports.getDouble(root + ".evidence.reporter-location.y") + ", "
                + reports.getDouble(root + ".evidence.reporter-location.z"));
        sender.sendMessage("§6Recent public chat (up to 5 minutes; private messages are not collected):");
        java.util.List<String> chat = reports.getStringList(root + ".evidence.recent-public-chat");
        if (chat.isEmpty()) sender.sendMessage("§7No recent public chat was captured.");
        else for (String line : chat) sender.sendMessage("§8• §7" + line);
        return true;
    }

    private boolean reportCloseCommand(CommandSender sender, String[] args) {
        if (!hasStaffPermission(sender, "reports.review")) {
            sender.sendMessage("You do not have permission to close reports."); return true;
        }
        if (args.length < 1) { sender.sendMessage("Usage: /reportclose <id> [resolution]"); return true; }
        if (!args[0].matches("[0-9]{1,9}")) { sender.sendMessage("Enter a valid report ID."); return true; }
        String root = "entries." + args[0];
        if (!reports.contains(root + ".status") || !"OPEN".equalsIgnoreCase(reports.getString(root + ".status"))) {
            sender.sendMessage("That report is not open."); return true;
        }
        String resolution = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "Reviewed by staff";
        String actorId = sender instanceof Player staff ? staff.getUniqueId().toString() : "CONSOLE";
        reports.set(root + ".status", "CLOSED");
        reports.set(root + ".closed-by", actorId);
        reports.set(root + ".closed-at", Instant.now().toString());
        reports.set(root + ".resolution", resolution);
        save(reports, reportsFile);
        log(sender.getName(), "REPORT_CLOSED", args[0], resolution);
        String reporterUuid = reports.getString(root + ".reporter-uuid", "");
        try {
            Player reporter = Bukkit.getPlayer(UUID.fromString(reporterUuid));
            if (reporter != null) reporter.sendMessage("§aYour report #" + args[0] + " was reviewed. §7" + resolution);
        } catch (IllegalArgumentException ignored) {
            getLogger().warning("Report #" + args[0] + " has an invalid reporter UUID.");
        }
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
