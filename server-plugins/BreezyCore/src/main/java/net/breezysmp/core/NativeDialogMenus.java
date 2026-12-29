package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;

/**
 * Native Java-client menus. Bedrock routing is handled separately by the
 * platform adapter so Java dialogs are never sent to Bedrock clients.
 */
public final class NativeDialogMenus {
    private NativeDialogMenus() {}

    private static ActionButton button(String label, String command) {
        return ActionButton.create(
                Component.text(label),
                null,
                220,
                DialogAction.commandTemplate(command)
        );
    }

    private static Dialog dialog(String title, List<ActionButton> buttons, int columns) {
        return Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(title))
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.multiAction(buttons, null, columns)));
    }

    public static void openMain(Player player) {
        player.showDialog(dialog("Breezy SMP", List.of(
                button("Settings", "settings"),
                button("Friends", "friend list"),
                button("Player Stats", "stats"),
                button("Homes", "home"),
                button("Close", "menu close")
        ), 2));
    }

    public static void openSettings(Player player) {
        player.showDialog(dialog("Breezy Settings", List.of(
                button("Chat", "settings chat"),
                button("Notifications", "settings notifications"),
                button("PvP", "settings pvp"),
                button("Visuals", "settings visuals"),
                button("Privacy", "settings privacy"),
                button("Scoreboard", "settings scoreboard"),
                button("Back to Menu", "menu")
        ), 2));
    }

    public static void openCategory(Player player, String category, Map<String, Boolean> states) {
        String normalized = category.toLowerCase();
        String title = switch (normalized) {
            case "chat" -> "Settings • Chat";
            case "notifications" -> "Settings • Notifications";
            case "pvp" -> "Settings • PvP";
            case "visuals" -> "Settings • Visuals";
            case "privacy" -> "Settings • Privacy";
            case "scoreboard" -> "Settings • Scoreboard";
            default -> "Breezy Settings";
        };
        String[] keys = switch (normalized) {
            case "chat" -> new String[]{"public-chat", "pm-enabled"};
            case "notifications" -> new String[]{"friend-alerts", "payment-alerts", "auction-alerts", "order-alerts"};
            case "pvp" -> new String[]{"tpa-enabled", "tpa-confirmation"};
            case "scoreboard" -> new String[]{"scoreboard-enabled"};
            default -> new String[]{};
        };
        List<ActionButton> actions = new ArrayList<>();
        for (String key : keys) {
            String label = key.replace('-', ' ');
            label = Character.toUpperCase(label.charAt(0)) + label.substring(1);
            actions.add(button(label + ": " + (states.getOrDefault(key, true) ? "ON" : "OFF"),
                    "settings toggle " + key + " " + normalized));
        }
        actions.add(button("Back to Settings", "settings"));
        actions.add(button("Back to Menu", "menu"));
        player.showDialog(dialog(title, actions, 1));
    }

    public static void openPvpSettings(Player player, boolean confirmationEnabled, boolean requestsEnabled) {
        player.showDialog(dialog("Settings • PvP", List.of(
                button("TPA Confirmation: " + (confirmationEnabled ? "ON" : "OFF"), "settings toggle tpa-confirmation pvp"),
                button("Teleport Requests: " + (requestsEnabled ? "ON" : "OFF"), "settings toggle tpa-enabled pvp"),
                button("Back to Settings", "settings")
        ), 1));
    }

    public static void openTpaRequest(Player target, String requesterName) {
        target.showDialog(dialog("Teleport Request • " + requesterName, List.of(
                button("Accept", "tpaccept"),
                button("Decline", "tpdeny")
        ), 2));
    }
}
