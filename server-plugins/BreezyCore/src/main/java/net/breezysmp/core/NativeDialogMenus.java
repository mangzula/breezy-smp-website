package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.cumulus.form.SimpleForm;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;

/**
 * Platform-specific Breezy menus: native Paper Dialogs for Java and
 * Floodgate/Cumulus forms for Bedrock clients.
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

    public static boolean isBedrock(Player player) {
        Plugin floodgate = Bukkit.getPluginManager().getPlugin("Floodgate");
        if (floodgate == null || !floodgate.isEnabled()) return false;
        try {
            return FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void bedrockCommand(Player player, String command) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("BreezyCore");
        if (plugin == null || !plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) player.performCommand(command);
        });
    }

    private static boolean sendBedrock(Player player, SimpleForm form) {
        try {
            return FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void openMain(Player player) {
        if (isBedrock(player)) {
            sendBedrock(player, SimpleForm.builder().title("Breezy SMP")
                    .content("Choose where you want to go.")
                    .button("Settings", null, response -> bedrockCommand(player, "settings"))
                    .button("Friends", null, response -> bedrockCommand(player, "friend list"))
                    .button("Player Stats", null, response -> bedrockCommand(player, "stats"))
                    .button("Homes", null, response -> bedrockCommand(player, "home"))
                    .build());
            return;
        }
        player.showDialog(dialog("Breezy SMP", List.of(
                button("Settings", "settings"),
                button("Friends", "friend list"),
                button("Player Stats", "stats"),
                button("Homes", "home")
        ), 2));
    }

    public static void openHomes(Player player, List<String> names, int page, int homeLimit) {
        if (!isBedrock(player)) return;
        int pageSize = 8;
        int pages = Math.max(1, (names.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(page, pages - 1));
        SimpleForm.Builder form = SimpleForm.builder()
                .title("Your Homes")
                .content("Homes: " + names.size() + "/" + homeLimit + " • Page " + (safePage + 1) + "/" + pages);
        int start = safePage * pageSize;
        for (int i = start; i < Math.min(names.size(), start + pageSize); i++) {
            String homeName = names.get(i);
            form.button("§e" + homeName, null, response -> openHomeActions(player, homeName));
        }
        if (safePage > 0) {
            form.button("Previous Page", null, response -> bedrockCommand(player, "home page " + (safePage - 1)));
        }
        if (safePage + 1 < pages) {
            form.button("Next Page", null, response -> bedrockCommand(player, "home page " + (safePage + 1)));
        }
        if (names.size() < homeLimit) {
            String newName = "home1";
            while (names.contains(newName)) {
                int suffix = Integer.parseInt(newName.substring(4)) + 1;
                newName = "home" + suffix;
            }
            String chosenName = newName;
            form.button("Create Home (" + chosenName + ")", null, response -> bedrockCommand(player, "sethome " + chosenName));
        }
        form.button("Back to Menu", null, response -> bedrockCommand(player, "menu"));
        sendBedrock(player, form.build());
    }

    private static void openHomeActions(Player player, String homeName) {
        sendBedrock(player, SimpleForm.builder().title("Home • " + homeName)
                .content("Choose an action for this home.")
                .button("Teleport", null, response -> bedrockCommand(player, "home " + homeName))
                .button("Rename", null, response -> player.sendMessage("§eRename this home with: /home rename " + homeName + " <new-name>"))
                .button("Delete", null, response -> sendBedrock(player, SimpleForm.builder()
                        .title("Delete Home")
                        .content("Delete '" + homeName + "'? This cannot be undone.")
                        .button("Confirm Delete", null, confirm -> bedrockCommand(player, "delhome " + homeName))
                        .button("Cancel", null, cancel -> bedrockCommand(player, "home"))
                        .build()))
                .button("Back to Homes", null, response -> bedrockCommand(player, "home"))
                .build());
    }

    public static void openSettings(Player player) {
        if (isBedrock(player)) {
            sendBedrock(player, SimpleForm.builder().title("Breezy Settings")
                    .content("Select a settings category.")
                    .button("Chat", null, response -> bedrockCommand(player, "settings chat"))
                    .button("Notifications", null, response -> bedrockCommand(player, "settings notifications"))
                    .button("PvP", null, response -> bedrockCommand(player, "settings pvp"))
                    .button("Visuals", null, response -> bedrockCommand(player, "settings visuals"))
                    .button("Privacy", null, response -> bedrockCommand(player, "settings privacy"))
                    .button("Scoreboard", null, response -> bedrockCommand(player, "settings scoreboard"))
                    .button("Back to Menu", null, response -> bedrockCommand(player, "menu"))
                    .build());
            return;
        }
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
            case "scoreboard" -> new String[]{"scoreboard-enabled", "scoreboard-money",
                    "scoreboard-mangcoins", "scoreboard-players", "scoreboard-rank", "scoreboard-footer"};
            default -> new String[]{};
        };
        if (isBedrock(player)) {
            SimpleForm.Builder form = SimpleForm.builder().title(title).content("Tap an option to change it.");
            for (String key : keys) {
                String label = key.replace('-', ' ');
                label = Character.toUpperCase(label.charAt(0)) + label.substring(1);
                form.button(label + ": " + (states.getOrDefault(key, true) ? "ON" : "OFF"), null,
                        response -> bedrockCommand(player, "settings toggle " + key + " " + normalized));
            }
            form.button("Back to Settings", null, response -> bedrockCommand(player, "settings"));
            form.button("Back to Menu", null, response -> bedrockCommand(player, "menu"));
            sendBedrock(player, form.build());
            return;
        }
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
        if (isBedrock(player)) {
            sendBedrock(player, SimpleForm.builder().title("Settings • PvP")
                    .content("Teleport request preferences.")
                    .button("TPA Confirmation: " + (confirmationEnabled ? "ON" : "OFF"), null,
                            response -> bedrockCommand(player, "settings toggle tpa-confirmation pvp"))
                    .button("Teleport Requests: " + (requestsEnabled ? "ON" : "OFF"), null,
                            response -> bedrockCommand(player, "settings toggle tpa-enabled pvp"))
                    .button("Back to Settings", null, response -> bedrockCommand(player, "settings"))
                    .build());
            return;
        }
        player.showDialog(dialog("Settings • PvP", List.of(
                button("TPA Confirmation: " + (confirmationEnabled ? "ON" : "OFF"), "settings toggle tpa-confirmation pvp"),
                button("Teleport Requests: " + (requestsEnabled ? "ON" : "OFF"), "settings toggle tpa-enabled pvp"),
                button("Back to Settings", "settings")
        ), 1));
    }

    public static void openTpaRequest(Player target, String requesterName) {
        if (isBedrock(target)) {
            sendBedrock(target, SimpleForm.builder().title("Teleport Request")
                    .content(requesterName + " wants to teleport to you.")
                    .button("Accept", null, response -> bedrockCommand(target, "tpaccept"))
                    .button("Decline", null, response -> bedrockCommand(target, "tpdeny"))
                    .build());
            return;
        }
        target.showDialog(dialog("Teleport Request • " + requesterName, List.of(
                button("Accept", "tpaccept"),
                button("Decline", "tpdeny")
        ), 2));
    }
}
