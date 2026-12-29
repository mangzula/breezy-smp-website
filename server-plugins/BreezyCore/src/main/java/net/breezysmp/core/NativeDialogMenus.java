package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.form.CustomForm;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Platform-specific Breezy menus: native Paper Dialogs for Java and Floodgate/Cumulus forms for Bedrock. */
public final class NativeDialogMenus {
    private NativeDialogMenus() {}

    private static ActionButton button(String label, String command) {
        return ActionButton.create(Component.text(label), null, 220, DialogAction.commandTemplate(command));
    }

    private static Dialog dialog(String title, List<ActionButton> buttons, int columns) {
        return Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(title)).canCloseWithEscape(true).build())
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

    private static boolean canOpenStaffMenu(Player player) {
        Plugin staff = Bukkit.getPluginManager().getPlugin("BreezyStaff");
        if (staff == null || !staff.isEnabled()) return false;
        try {
            Object allowed = staff.getClass().getMethod("canOpenStaffMenu", Player.class).invoke(staff, player);
            return Boolean.TRUE.equals(allowed);
        } catch (ReflectiveOperationException ignored) {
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

    private static void sendBedrock(Player player, SimpleForm form) {
        try {
            if (!FloodgateApi.getInstance().sendForm(player.getUniqueId(), form)) {
                player.sendMessage("§cCould not open the menu. Close another form and try again.");
            }
        } catch (Throwable ignored) {
            player.sendMessage("§cCould not open the menu right now.");
        }
    }

    public static void openMain(Player player) {
        boolean staffMenu = canOpenStaffMenu(player);
        if (isBedrock(player)) {
            SimpleForm.Builder form = SimpleForm.builder().title("Breezy SMP")
                    .content("Choose where you want to go.")
                    .button("Settings").button("Friends").button("Player Stats").button("Homes");
            if (staffMenu) form.button("Staff Menu");
            form.validResultHandler(response -> {
                switch (response.clickedButtonId()) {
                    case 0 -> bedrockCommand(player, "settings");
                    case 1 -> bedrockCommand(player, "friend list");
                    case 2 -> bedrockCommand(player, "stats");
                    case 3 -> bedrockCommand(player, "home");
                    case 4 -> { if (staffMenu) bedrockCommand(player, "staffmenu"); }
                    default -> { }
                }
            });
            sendBedrock(player, form.build());
            return;
        }
        List<ActionButton> actions = new ArrayList<>(List.of(
                button("Settings", "settings"),
                button("Friends", "friend list"),
                button("Player Stats", "stats"),
                button("Homes", "home")
        ));
        if (staffMenu) actions.add(button("Staff Menu", "staffmenu"));
        player.showDialog(dialog("Breezy SMP", actions, 2));
    }

    public static void openHomes(Player player, List<String> names, int page, int homeLimit) {
        if (!isBedrock(player)) {
            openJavaHomes(player, names, page, homeLimit);
            return;
        }
        int pageSize = 8;
        int pages = Math.max(1, (names.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(page, pages - 1));
        int start = safePage * pageSize;
        List<String> visible = new ArrayList<>(names.subList(start, Math.min(names.size(), start + pageSize)));
        boolean previous = safePage > 0;
        boolean next = safePage + 1 < pages;
        String newName = "home1";
        while (names.contains(newName)) {
            int suffix = Integer.parseInt(newName.substring(4)) + 1;
            newName = "home" + suffix;
        }
        String chosenName = newName;
        boolean canCreate = names.size() < homeLimit;
        SimpleForm.Builder form = SimpleForm.builder().title("Your Homes")
                .content("Homes: " + names.size() + "/" + homeLimit + " • Page " + (safePage + 1) + "/" + pages);
        visible.forEach(name -> form.button("§e" + name));
        if (previous) form.button("Previous Page");
        if (next) form.button("Next Page");
        if (canCreate) form.button("Create Home (" + chosenName + ")");
        form.button("Back to Menu");
        form.validResultHandler(response -> {
            int selected = response.clickedButtonId();
            if (selected < visible.size()) {
                openHomeActions(player, visible.get(selected));
                return;
            }
            int cursor = visible.size();
            if (previous) {
                if (selected == cursor++) { bedrockCommand(player, "home page " + (safePage - 1)); return; }
            }
            if (next) {
                if (selected == cursor++) { bedrockCommand(player, "home page " + (safePage + 1)); return; }
            }
            if (canCreate && selected == cursor) {
                bedrockCommand(player, "sethome " + chosenName);
                return;
            }
            if (selected == cursor + (canCreate ? 1 : 0)) bedrockCommand(player, "menu");
        });
        sendBedrock(player, form.build());
    }

    private static void openJavaHomes(Player player, List<String> names, int page, int homeLimit) {
        int pageSize = 8;
        int pages = Math.max(1, (names.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(page, pages - 1));
        int start = safePage * pageSize;
        List<String> visible = new ArrayList<>(names.subList(start, Math.min(names.size(), start + pageSize)));
        List<ActionButton> actions = new ArrayList<>();
        for (String name : visible) actions.add(button("§e" + name, "home manage " + name));
        if (safePage > 0) actions.add(button("Previous Page", "home page " + (safePage - 1)));
        if (safePage + 1 < pages) actions.add(button("Next Page", "home page " + (safePage + 1)));
        if (names.size() < homeLimit) actions.add(button("＋ Create Home", "home createform"));
        actions.add(button("Back to Menu", "menu"));
        Dialog homes = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("Your Homes"))
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "Homes: " + names.size() + "/" + homeLimit + " • Page " + (safePage + 1) + "/" + pages), 360)))
                        .canCloseWithEscape(true).build())
                .type(DialogType.multiAction(actions, null, 2)));
        player.showDialog(homes);
    }

    public static void openJavaHomeActions(Player player, String homeName) {
        player.showDialog(dialog("Home • " + homeName, List.of(
                button("Teleport", "home " + homeName),
                button("Rename", "home renameform " + homeName),
                button("Delete", "home deleteconfirm " + homeName),
                button("Back to Homes", "home")
        ), 2));
    }

    public static void openJavaRenameHome(Player player, String oldName) {
        Dialog rename = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("Rename Home"))
                        .body(List.of(DialogBody.plainMessage(Component.text("Choose a new name for '" + oldName + "'."), 360)))
                        .inputs(List.of(DialogInput.text("new_name", Component.text("New home name"))
                                .initial(oldName).maxLength(24).width(240).build()))
                        .canCloseWithEscape(true).build())
                .type(DialogType.multiAction(List.of(
                        ActionButton.create(Component.text("Save Name"), null, 220,
                                DialogAction.commandTemplate("home rename " + oldName + " $(new_name)")),
                        button("Cancel", "home")
                ), null, 1)));
        player.showDialog(rename);
    }

    public static void openJavaCreateHome(Player player, String defaultName) {
        Dialog create = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("Create Home"))
                        .body(List.of(DialogBody.plainMessage(Component.text("Enter a name for your new home."), 360)))
                        .inputs(List.of(DialogInput.text("new_name", Component.text("Home name"))
                                .initial(defaultName).maxLength(16).width(240).build()))
                        .canCloseWithEscape(true).build())
                .type(DialogType.multiAction(List.of(
                        ActionButton.create(Component.text("Create Home"), null, 220,
                                DialogAction.commandTemplate("sethome $(new_name)")),
                        button("Cancel", "home")
                ), null, 1)));
        player.showDialog(create);
    }

    public static void openJavaDeleteHome(Player player, String homeName) {
        Dialog confirm = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text("Delete Home"))
                        .body(List.of(DialogBody.plainMessage(Component.text("Delete '" + homeName + "'? This cannot be undone."), 360)))
                        .canCloseWithEscape(true).build())
                .type(DialogType.confirmation(button("Delete", "delhome " + homeName), button("Cancel", "home"))));
        player.showDialog(confirm);
    }

    private static void openHomeActions(Player player, String homeName) {
        sendBedrock(player, SimpleForm.builder().title("Home • " + homeName)
                .content("Choose an action for this home.")
                .button("Teleport")
                .button("Rename (use command)")
                .button("Delete")
                .button("Back to Homes")
                .validResultHandler(response -> {
                    switch (response.clickedButtonId()) {
                        case 0 -> bedrockCommand(player, "home " + homeName);
                        case 1 -> openRenameHome(player, homeName);
                        case 2 -> sendBedrock(player, SimpleForm.builder().title("Delete Home")
                                .content("Delete '" + homeName + "'? This cannot be undone.")
                                .button("Confirm Delete").button("Cancel")
                                .validResultHandler(confirm -> {
                                    if (confirm.clickedButtonId() == 0) bedrockCommand(player, "delhome " + homeName);
                                    else bedrockCommand(player, "home");
                                }).build());
                        case 3 -> bedrockCommand(player, "home");
                        default -> { }
                    }
                }).build());
    }

    private static void openRenameHome(Player player, String oldName) {
        CustomForm form = CustomForm.builder()
                .title("Rename Home")
                .label("Choose a new name for '" + oldName + "'.")
                .input("New home name", "Letters, numbers, _ or -", oldName)
                .validResultHandler(response -> {
                    String newName = response.asInput(0);
                    if (newName == null) return;
                    newName = newName.trim().toLowerCase(java.util.Locale.ROOT);
                    if (!newName.matches("[a-z0-9_-]{1,24}")) {
                        player.sendMessage("§cUse 1-24 letters, numbers, _ or -.");
                        return;
                    }
                    bedrockCommand(player, "home rename " + oldName + " " + newName);
                    bedrockCommand(player, "home");
                })
                .build();
        try {
            if (!FloodgateApi.getInstance().sendForm(player.getUniqueId(), form)) {
                player.sendMessage("§cCould not open the rename form. Close another form and try again.");
            }
        } catch (Throwable ignored) {
            player.sendMessage("§cCould not open the rename form right now.");
        }
    }

    public static void openInfo(Player player, String title, String content) {
        if (isBedrock(player)) {
            sendBedrock(player, SimpleForm.builder().title(title).content(content)
                    .button("Back to Menu")
                    .validResultHandler(response -> bedrockCommand(player, "menu"))
                    .build());
            return;
        }
        Dialog info = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(title))
                        .body(List.of(DialogBody.plainMessage(Component.text(content), 360)))
                        .canCloseWithEscape(true).build())
                .type(DialogType.multiAction(List.of(button("Back to Menu", "menu")), null, 1)));
        player.showDialog(info);
    }

    public static void openSettings(Player player) {
        if (isBedrock(player)) {
            sendBedrock(player, SimpleForm.builder().title("Breezy Settings")
                    .content("Select a settings category.")
                    .button("Chat").button("Notifications").button("PvP")
                    .button("Visuals").button("Privacy").button("Scoreboard").button("Back to Menu")
                    .validResultHandler(response -> {
                        String[] categories = {"chat", "notifications", "pvp", "visuals", "privacy", "scoreboard"};
                        int selected = response.clickedButtonId();
                        if (selected >= 0 && selected < categories.length) bedrockCommand(player, "settings " + categories[selected]);
                        else if (selected == 6) bedrockCommand(player, "menu");
                    }).build());
            return;
        }
        player.showDialog(dialog("Breezy Settings", List.of(
                button("Chat", "settings chat"), button("Notifications", "settings notifications"),
                button("PvP", "settings pvp"), button("Visuals", "settings visuals"),
                button("Privacy", "settings privacy"), button("Scoreboard", "settings scoreboard"),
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
            case "visuals" -> new String[]{"rank-tags", "nametags-visible"};
            case "privacy" -> new String[]{"friend-requests"};
            case "scoreboard" -> new String[]{"scoreboard-enabled", "scoreboard-money", "scoreboard-mangcoins",
                    "scoreboard-players", "scoreboard-rank", "scoreboard-footer"};
            default -> new String[]{};
        };
        if (isBedrock(player)) {
            SimpleForm.Builder form = SimpleForm.builder().title(title).content("Tap an option to change it.");
            for (String key : keys) {
                String label = key.replace('-', ' ');
                label = Character.toUpperCase(label.charAt(0)) + label.substring(1);
                form.button(label + ": " + (states.getOrDefault(key, true) ? "ON" : "OFF"));
            }
            form.button("Back to Settings").button("Back to Menu");
            form.validResultHandler(response -> {
                int selected = response.clickedButtonId();
                if (selected >= 0 && selected < keys.length) {
                    bedrockCommand(player, "settings toggle " + keys[selected] + " " + normalized);
                } else if (selected == keys.length) bedrockCommand(player, "settings");
                else if (selected == keys.length + 1) bedrockCommand(player, "menu");
            });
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
                    .button("TPA Confirmation: " + (confirmationEnabled ? "ON" : "OFF"))
                    .button("Teleport Requests: " + (requestsEnabled ? "ON" : "OFF"))
                    .button("Back to Settings")
                    .validResultHandler(response -> {
                        switch (response.clickedButtonId()) {
                            case 0 -> bedrockCommand(player, "settings toggle tpa-confirmation pvp");
                            case 1 -> bedrockCommand(player, "settings toggle tpa-enabled pvp");
                            case 2 -> bedrockCommand(player, "settings");
                            default -> { }
                        }
                    }).build());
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
                    .button("Accept").button("Decline")
                    .validResultHandler(response -> {
                        if (response.clickedButtonId() == 0) bedrockCommand(target, "tpaccept");
                        else if (response.clickedButtonId() == 1) bedrockCommand(target, "tpdeny");
                    }).build());
            return;
        }
        target.showDialog(dialog("Teleport Request • " + requesterName, List.of(
                button("Accept", "tpaccept"), button("Decline", "tpdeny")
        ), 2));
    }
}
