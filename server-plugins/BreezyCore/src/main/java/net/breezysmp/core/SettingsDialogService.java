package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Java-native settings screens. Bedrock clients are routed through the
 * existing Floodgate-compatible settings fallback in BreezyCorePlugin.
 */
public final class SettingsDialogService {
    public boolean isBedrock(Player player) {
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            Method check = api.getMethod("isFloodgatePlayer", UUID.class);
            return Boolean.TRUE.equals(check.invoke(instance, player.getUniqueId()));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    public void openMain(Player player, Predicate<String> enabled) {
        List<ActionButton> buttons = List.of(
                button("💬  CHAT & MESSAGES\nControl public chat", "/settings category chat"),
                button("🔔  NOTIFICATIONS\nChoose your alerts", "/settings category notifications"),
                button("⚔  PvP & TELEPORTS\nManage requests", "/settings category pvp"),
                button("✨  VISUALS\nCustomize your view", "/settings category visuals"),
                button("🔒  PRIVACY\nControl messages", "/settings category privacy"),
                button("📊  SCOREBOARD\nYour server stats", "/settings category scoreboard"),
                button("⚙  GAMEPLAY\nExtra preferences", "/settings category general")
        );
        player.showDialog(dialog("✦  BREEZY SMP  •  SETTINGS", "✦  YOUR SERVER. YOUR RULES.\nTune the way Breezy looks, sounds and plays. Changes save automatically.", buttons));
    }

    public void openCategory(Player player, String category, Predicate<String> enabled) {
        List<ActionButton> buttons = new ArrayList<>();
        switch (category.toLowerCase()) {
            case "chat" -> {
                buttons.add(toggle("Public Chat", "public-chat", enabled));
                
            }
            case "notifications" -> {
                buttons.add(toggle("Friend Join Alerts", "friend-alerts", enabled));
                buttons.add(toggle("Payment Alerts", "payment-alerts", enabled));
                buttons.add(toggle("Auction Alerts", "auction-alerts", enabled));
                buttons.add(toggle("Order Alerts", "order-alerts", enabled));
            }
            case "pvp" -> {
                buttons.add(toggle("Allow Teleport Requests", "tpa-enabled", enabled));
                buttons.add(toggle("Auto-Accept /tpa Requests", "tpauto", enabled));
            }
            case "visuals" -> buttons.add(toggle("Hide Other Players", "players-hidden", enabled));
            case "privacy" -> {
                buttons.add(toggle("Receive Private Messages", "pm-enabled", enabled));
            }
            case "scoreboard" -> buttons.add(toggle("Scoreboard Sidebar", "scoreboard-enabled", enabled));
            case "general" -> {
                buttons.add(toggle("Hostile Mob Spawning Preference", "hostile-spawning", enabled));
                buttons.add(toggle("Phantom Spawning Preference", "phantom-spawning", enabled));
            }
            default -> { openMain(player, enabled); return; }
        }
        buttons.add(button("⬅  Back to Settings", "/settings"));
        player.showDialog(dialog("✦  BREEZY SMP  •  " + title(category).toUpperCase(),
                "Tap a setting to switch it. Your choice saves automatically.", buttons));
    }

    private ActionButton toggle(String label, String key, Predicate<String> enabled) {
        String state = enabled.test(key) ? "ENABLED" : "DISABLED";
        return button((enabled.test(key) ? "🟢  " : "⚪  ") + label + "  •  " + state, "/settings toggle " + key + " " + keyCategory(key));
    }

    private String keyCategory(String key) {
        return switch (key) {
            case "public-chat" -> "chat";
            case "pm-enabled" -> "privacy";
            case "friend-alerts", "payment-alerts", "auction-alerts", "order-alerts" -> "notifications";
            case "tpa-enabled", "tpauto" -> "pvp";
            case "scoreboard-enabled" -> "scoreboard";
            case "players-hidden" -> "visuals";
            case "hostile-spawning", "phantom-spawning" -> "general";
            default -> "privacy";
        };
    }

    private String title(String category) {
        return switch (category.toLowerCase()) {
            case "chat" -> "Chat";
            case "notifications" -> "Notifications";
            case "pvp" -> "PvP & Teleports";
            case "visuals" -> "Visuals";
            case "privacy" -> "Privacy";
            case "scoreboard" -> "Scoreboard";
            case "general" -> "General";
            default -> "Settings";
        };
    }

    private ActionButton button(String label, String command) {
        return ActionButton.builder(Component.text(label))
                .action(DialogAction.staticAction(ClickEvent.runCommand(command.startsWith("/") ? command : "/" + command)))
                .build();
    }

    private Dialog dialog(String title, String description, List<ActionButton> buttons) {
        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text(description))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2)));
    }
}
