package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
                button("✉ CHAT & MESSAGES", "/settings category chat", NamedTextColor.AQUA),
                button("◆ NOTIFICATIONS", "/settings category notifications", NamedTextColor.GOLD),
                button("⚔ PVP & TELEPORTS", "/settings category pvp", NamedTextColor.RED),
                button("✦ VISUALS", "/settings category visuals", NamedTextColor.LIGHT_PURPLE),
                button("◆ PRIVACY", "/settings category privacy", NamedTextColor.GREEN),
                button("▤ SCOREBOARD", "/settings category scoreboard", NamedTextColor.YELLOW),
                button("☀ GAMEPLAY", "/settings category general", NamedTextColor.GOLD)
        );
        player.showDialog(dialog("☁  BREEZY SMP  •  SETTINGS",
                "YOUR GAME. YOUR RULES.\nChoose a category to personalize your experience.", buttons));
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
            case "scoreboard" -> {
                buttons.add(toggle("Scoreboard Sidebar", "scoreboard-enabled", enabled));
                buttons.add(toggle("Show Money", "scoreboard-money", enabled));
                buttons.add(toggle("Show Mangcoins", "scoreboard-mangcoins", enabled));
                buttons.add(toggle("Show Player Count", "scoreboard-players", enabled));
                buttons.add(toggle("Show Team", "scoreboard-team", enabled));
                buttons.add(toggle("Show Rank", "scoreboard-rank", enabled));
            }
            case "general" -> {
                buttons.add(toggle("MOB SPAWNS", "hostile-spawning", enabled));
                buttons.add(toggle("Phantom Spawning Preference", "phantom-spawning", enabled));
            }
            default -> { openMain(player, enabled); return; }
        }
        buttons.add(button("← BACK", "/settings", NamedTextColor.GRAY));
        player.showDialog(dialog("BREEZY  •  " + title(category).toUpperCase(),
                "Select a setting to change it.", buttons));
    }

    private ActionButton toggle(String label, String key, Predicate<String> enabled) {
        boolean active = enabled.test(key);
        Component text = Component.text(label.toUpperCase(java.util.Locale.ROOT), NamedTextColor.WHITE)
                .append(Component.text(active ? "   ● ON" : "   ○ OFF",
                        active ? NamedTextColor.GREEN : NamedTextColor.GRAY))
                .decoration(TextDecoration.BOLD, true);
        return ActionButton.builder(text)
                .action(DialogAction.staticAction(ClickEvent.runCommand("/settings toggle " + key + " " + keyCategory(key))))
                .build();
    }

    private String keyCategory(String key) {
        return switch (key) {
            case "public-chat" -> "chat";
            case "pm-enabled" -> "privacy";
            case "friend-alerts", "payment-alerts", "auction-alerts", "order-alerts" -> "notifications";
            case "tpa-enabled", "tpauto" -> "pvp";
            case "scoreboard-enabled", "scoreboard-money", "scoreboard-mangcoins", "scoreboard-players", "scoreboard-team", "scoreboard-rank" -> "scoreboard";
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

    private ActionButton button(String label, String command, NamedTextColor iconColor) {
        String icon = label.substring(0, 1);
        String text = label.length() > 1 ? label.substring(1).trim() : "";
        Component component = Component.text(icon + " ", iconColor)
                .append(Component.text(text, NamedTextColor.WHITE))
                .decoration(TextDecoration.BOLD, true);
        return ActionButton.builder(component)
                .action(DialogAction.staticAction(ClickEvent.runCommand(command.startsWith("/") ? command : "/" + command)))
                .build();
    }

    private Dialog dialog(String title, String description, List<ActionButton> buttons) {
        Component body = Component.text(description, NamedTextColor.GRAY);
        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title, NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(body)))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2)));
    }
}
