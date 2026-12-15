package net.breezysmp.link;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BreezyLinkPlugin extends JavaPlugin {
    private HttpClient http;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        getLogger().info("BreezyLink enabled. Website: " + getConfig().getString("api-url"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("breezylink")) return false;
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use this command.");
            return true;
        }
        String base = getConfig().getString("api-url", "").replaceAll("/+$", "");
        String token = getConfig().getString("plugin-token", "");
        if (base.isBlank() || token.isBlank() || token.equals("CHANGE_ME")) {
            player.sendMessage(ChatColor.RED + "Website linking is not configured. Ask an administrator.");
            return true;
        }
        player.sendMessage(ChatColor.GRAY + "Generating your one-time website login code...");
        UUID uuid = player.getUniqueId();
        String username = player.getName();
        String payload = "{\"uuid\":\"" + uuid + "\",\"username\":\"" + username + "\"}";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/api/link/create"))
                .timeout(Duration.ofSeconds(12))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() < 200 || response.statusCode() >= 300) return null;
                Matcher matcher = Pattern.compile("\"code\"\\s*:\\s*\"([A-HJ-NP-Z2-9]{8})\"").matcher(response.body());
                return matcher.find() ? matcher.group(1) : null;
            } catch (Exception ex) {
                getLogger().warning("Could not reach the Breezy website link API: " + ex.getMessage());
                return null;
            }
        }).thenAccept(code -> getServer().getScheduler().runTask(this, () -> {
            if (!player.isOnline()) return;
            if (code == null) {
                player.sendMessage(ChatColor.RED + "Could not create a login code. Please try again later.");
                return;
            }
            player.sendMessage(ChatColor.GREEN + "Your Breezy website login code:");
            player.sendMessage(ChatColor.GOLD + "" + ChatColor.BOLD + code);
            player.sendMessage(ChatColor.YELLOW + "Enter this code on the website. It expires in 5 minutes and works once.");
            player.sendMessage(ChatColor.GRAY + "Never share this code with anyone.");
        }));
        return true;
    }
}
