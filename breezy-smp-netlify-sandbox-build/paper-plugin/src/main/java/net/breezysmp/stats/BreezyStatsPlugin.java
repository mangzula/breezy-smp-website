package net.breezysmp.stats;

import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

public final class BreezyStatsPlugin extends JavaPlugin implements Listener {
    private String statsUrl;
    private String statsToken;
    private long refreshTicks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        statsUrl = getConfig().getString("stats-url", "").trim();
        statsToken = getConfig().getString("stats-token", "").trim();
        long minutes = Math.max(1L, getConfig().getLong("refresh-minutes", 10L));
        refreshTicks = minutes * 60L * 20L;

        if (statsUrl.isBlank() || statsToken.isBlank() || statsToken.startsWith("CHANGE_ME")) {
            getLogger().warning("Stats endpoint/token is not configured. Registered-player count will not sync yet.");
        }

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskLater(this, this::queueCountReport, 100L);
        getServer().getScheduler().runTaskTimer(this, this::queueCountReport, refreshTicks, refreshTicks);
        getLogger().info("BreezyStats enabled. It reports only the registered-player total; no player names or UUIDs are sent.");
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        // Wait a tick so Bukkit's offline-player registry includes the joining player.
        getServer().getScheduler().runTaskLater(this, this::queueCountReport, 20L);
    }

    private void queueCountReport() {
        // Read Bukkit state on the server thread, then perform network I/O asynchronously.
        int registeredPlayers = Bukkit.getOfflinePlayers().length;
        getServer().getScheduler().runTaskAsynchronously(this, () -> sendCount(registeredPlayers));
    }

    private void sendCount(int registeredPlayers) {
        if (statsUrl.isBlank() || statsToken.isBlank() || statsToken.startsWith("CHANGE_ME")) return;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(statsUrl).toURL().openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("x-breezy-stats-token", statsToken);

            JsonObject body = new JsonObject();
            body.addProperty("registeredPlayers", registeredPlayers);
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
            }

            int status = connection.getResponseCode();
            if (status >= 200 && status < 300) {
                getLogger().fine("Registered-player total synced: " + registeredPlayers);
            } else {
                getLogger().warning("Could not sync registered-player total. Website returned HTTP " + status + ".");
            }
        } catch (Exception exception) {
            getLogger().warning("Could not reach the Breezy website stats endpoint: " + exception.getMessage());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
