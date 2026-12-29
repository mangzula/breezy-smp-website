package net.breezysmp.deliveries;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.breezysmp.core.BreezyCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BreezyDeliveriesPlugin extends JavaPlugin {
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();
    private final AtomicBoolean polling = new AtomicBoolean(false);
    private BreezyCorePlugin core;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        org.bukkit.plugin.Plugin dependency = Bukkit.getPluginManager().getPlugin("BreezyCore");
        if (!(dependency instanceof BreezyCorePlugin breezyCore)) {
            getLogger().severe("BreezyCore API is unavailable; disabling BreezyDeliveries.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        core = breezyCore;
        long interval = Math.max(20L, getConfig().getLong("poll-seconds", 60L) * 20L);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::pollQueue, 40L, interval);
        if (deliveryToken().isBlank()) {
            getLogger().warning("No delivery token configured. Set the breezy_store_token environment variable.");
        }
        getLogger().info("BreezyDeliveries enabled. Poll interval: " + (interval / 20L) + " seconds.");
    }

    private String deliveryToken() {
        String env = System.getenv("breezy_store_token");
        if (env == null || env.isBlank()) env = System.getenv("BREEZY_STORE_DELIVERY_TOKEN");
        if (env != null && !env.isBlank()) return env.trim();
        return getConfig().getString("delivery-token", "").trim();
    }

    private String apiBase() {
        return getConfig().getString("api-base-url", "https://breezy-smp.pages.dev")
                .trim().replaceAll("/+$", "");
    }

    private void pollQueue() {
        if (!polling.compareAndSet(false, true)) return;
        try {
            String token = deliveryToken();
            String base = apiBase();
            if (token.isBlank() || base.isBlank()) return;
            int limit = Math.max(1, Math.min(50, getConfig().getInt("batch-limit", 20)));
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(base + "/api/store/deliveries?limit=" + limit))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                getLogger().warning("Store delivery queue returned HTTP " + response.statusCode() + ".");
                return;
            }
            JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
            JsonArray deliveries = root.has("deliveries") && root.get("deliveries").isJsonArray()
                    ? root.getAsJsonArray("deliveries") : new JsonArray();
            for (JsonElement element : deliveries) {
                if (!element.isJsonObject()) continue;
                processLeasedDelivery(token, base, element.getAsJsonObject());
            }
        } catch (Exception exception) {
            getLogger().warning("Could not poll store deliveries: " + exception.getClass().getSimpleName());
        } finally {
            polling.set(false);
        }
    }

    private void processLeasedDelivery(String token, String base, JsonObject delivery) {
        String id = stringField(delivery, "delivery_id");
        if (!id.matches("[A-Za-z0-9:_-]{8,180}")) {
            getLogger().warning("A leased store delivery had an invalid ID; it will expire and retry.");
            return;
        }
        String uuid = stringField(delivery, "minecraft_uuid");
        String product = stringField(delivery, "product_id");
        int quantity = intField(delivery, "quantity", -1);

        CompletableFuture<String> result = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(this, () -> {
            try {
                result.complete(grantProduct(id, uuid, product, quantity));
            } catch (Throwable throwable) {
                result.completeExceptionally(throwable);
            }
        });

        final String status;
        try {
            status = result.get(25, TimeUnit.SECONDS);
        } catch (Exception exception) {
            getLogger().warning("Delivery " + id + " did not finish in time; its lease will expire for retry.");
            return;
        }
        if (!"DELIVERED".equals(status) && !"NEEDS_MANUAL_REVIEW".equals(status)) {
            getLogger().warning("Delivery " + id + " returned an unknown status; leaving it leased for retry.");
            return;
        }
        acknowledge(token, base, id, status);
    }

    private String grantProduct(String deliveryId, String rawUuid, String productId, int quantity) {
        if (quantity < 1 || quantity > 10) return "NEEDS_MANUAL_REVIEW";
        UUID uuid = parseUuid(rawUuid);
        if (uuid == null || productId == null || productId.isBlank()) return "NEEDS_MANUAL_REVIEW";

        String testType = switch (productId) {
            case "test-combat" -> "combat";
            case "test-elite" -> "elite";
            case "test-breeze" -> "breeze";
            default -> null;
        };
        if (testType != null) return core.grantSandboxTestKeys(deliveryId, uuid, testType, quantity);

        String rank = switch (productId) {
            case "rank-breeze-perm" -> "breeze";
            case "rank-gust-perm" -> "gust";
            case "rank-storm-perm" -> "storm";
            default -> null;
        };
        if (rank != null) {
            if (quantity != 1) return "NEEDS_MANUAL_REVIEW";
            return core.grantStoreRank(deliveryId, uuid, rank);
        }

        int perPack = switch (productId) {
            case "mc-starter" -> 500;
            case "mc-silver" -> 1200;
            case "mc-gold" -> 2800;
            case "mc-diamond" -> 6000;
            case "mc-mega" -> 13000;
            default -> 0;
        };
        if (perPack == 0) return "NEEDS_MANUAL_REVIEW";
        try {
            return core.grantStoreMangcoins(deliveryId, uuid, Math.multiplyExact(perPack, quantity));
        } catch (ArithmeticException exception) {
            return "NEEDS_MANUAL_REVIEW";
        }
    }

    private UUID parseUuid(String rawUuid) {
        if (rawUuid == null) return null;
        String compact = rawUuid.replace("-", "").toLowerCase(Locale.ROOT);
        if (!compact.matches("[0-9a-f]{32}")) return null;
        String canonical = compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-"
                + compact.substring(12, 16) + "-" + compact.substring(16, 20) + "-"
                + compact.substring(20, 32);
        try { return UUID.fromString(canonical); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private String stringField(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull() || !object.get(key).isJsonPrimitive()) return "";
        try { return object.get(key).getAsString(); }
        catch (RuntimeException ignored) { return ""; }
    }

    private int intField(JsonObject object, String key, int fallback) {
        if (!object.has(key) || object.get(key).isJsonNull() || !object.get(key).isJsonPrimitive()) return fallback;
        try { return object.get(key).getAsInt(); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private void acknowledge(String token, String base, String deliveryId, String status) {
        try {
            JsonObject payload = new JsonObject();
            payload.addProperty("deliveryId", deliveryId);
            payload.addProperty("status", status);
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/store/deliveries/ack"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                getLogger().warning("Acknowledgement for delivery " + deliveryId
                        + " returned HTTP " + response.statusCode() + "; Core's durable ledger prevents duplicate grants.");
            }
        } catch (Exception exception) {
            getLogger().warning("Could not acknowledge delivery " + deliveryId
                    + "; Core's durable ledger prevents duplicate grants.");
        }
    }

    private void requeueDelivery(CommandSender sender, String deliveryId) {
        String token = deliveryToken();
        String base = apiBase();
        if (token.isBlank() || base.isBlank()) {
            sender.sendMessage("§cDelivery token or API URL is missing.");
            return;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("deliveryId", deliveryId);
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/store/deliveries/requeue"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                .build();
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            String message;
            try {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                message = response.statusCode() == 200
                        ? "§aDelivery " + deliveryId + " returned to PENDING."
                        : "§cRequeue failed (HTTP " + response.statusCode() + "): " + response.body();
            } catch (Exception exception) {
                message = "§cCould not requeue delivery: " + exception.getClass().getSimpleName();
            }
            String finalMessage = message;
            Bukkit.getScheduler().runTask(this, () -> sender.sendMessage(finalMessage));
        });
        sender.sendMessage("§7Requeue request sent for " + deliveryId + "...");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("breezydeliveries.admin")) {
            sender.sendMessage("§cYou do not have permission.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("§6BreezyDeliveries §7» §f" + (deliveryToken().isBlank() ? "Token missing" : "Token configured"));
            sender.sendMessage("§7API: §f" + apiBase());
            sender.sendMessage("§7Poll interval: §f" + getConfig().getLong("poll-seconds", 60L) + "s");
            sender.sendMessage("§7Polling: §f" + (polling.get() ? "in progress" : "idle"));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("poll")) {
            Bukkit.getScheduler().runTaskAsynchronously(this, this::pollQueue);
            sender.sendMessage("§aDelivery poll requested.");
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("requeue")) {
            if (!args[1].matches("[A-Za-z0-9:_-]{8,180}")) {
                sender.sendMessage("§cInvalid delivery ID.");
                return true;
            }
            requeueDelivery(sender, args[1]);
            return true;
        }
        sender.sendMessage("§eUsage: /breezydeliveries <status|poll|requeue <deliveryId>>");
        return true;
    }
}
