package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Java-native settings screens. Floodgate players retain the inventory fallback
 * so Bedrock clients never receive Java-only Dialog packets.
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

    public void openMain(Player player) {
        List<ActionButton> buttons = List.of(
                button("Chat Settings", "/settings category chat"),
                button("Notifications", "/settings category notifications"),
                button("PvP", "/settings category pvp"),
                button("Visuals", "/settings category visuals"),
                button("Privacy", "/settings category privacy"),
                button("Scoreboard", "/settings category scoreboard")
        );
        player.showDialog(dialog("Breezy SMP • Settings", "Choose a settings category.", buttons));
    }

    public void openCategory(Player player, String category) {
        List<ActionButton> buttons = new ArrayList<>();
        switch (category.toLowerCase()) {
            case "chat" -> {
                buttons.add(button("Toggle Public Chat", "/settings toggle public-chat"));
                buttons.add(button("Toggle Private Messages", "/settings toggle pm-enabled"));
            }
            case "notifications" -> {
                buttons.add(button("Friend Join Alerts", "/settings toggle friend-alerts"));
                buttons.add(button("Payment Alerts", "/settings toggle payment-alerts"));
                buttons.add(button("Auction Alerts", "/settings toggle auction-alerts"));
                buttons.add(button("Order Alerts", "/settings toggle order-alerts"));
            }
            case "pvp" -> buttons.add(button("Allow Teleport Requests", "/settings toggle tpa-enabled"));
            case "gameplay" -> {
                buttons.add(button("Hostile Mob Spawning", "/settings toggle hostile-spawning"));
                buttons.add(button("Phantom Spawning", "/settings toggle phantom-spawning"));
            }
            case "visuals" -> buttons.add(button("Visual preferences are being added", "/settings"));
            case "privacy" -> {
                buttons.add(button("Private Messages", "/settings toggle pm-enabled"));
                buttons.add(button("Public Chat", "/settings toggle public-chat"));
            }
            case "scoreboard" -> buttons.add(button("Scoreboard", "/settings toggle scoreboard-enabled"));
            default -> { openMain(player); return; }
        }
        buttons.add(button("Back to Settings", "/settings"));
        player.showDialog(dialog("Breezy SMP • " + title(category), "Select an option to toggle it.", buttons));
    }

    private String title(String category) {
        return switch (category.toLowerCase()) {
            case "chat" -> "Chat";
            case "notifications" -> "Notifications";
            case "gameplay" -> "Gameplay";
            case "pvp" -> "PvP";
            case "visuals" -> "Visuals";
            case "privacy" -> "Privacy";
            case "scoreboard" -> "Scoreboard";
            default -> "Settings";
        };
    }

    private ActionButton button(String label, String command) {
        return ActionButton.builder(Component.text(label))
                .action(DialogAction.commandTemplate(command))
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
