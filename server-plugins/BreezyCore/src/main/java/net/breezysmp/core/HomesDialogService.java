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

import java.util.ArrayList;
import java.util.List;

/** Java Edition homes flow built with native Minecraft dialogs. */
public final class HomesDialogService {
    public record HomeEntry(String name, String world, double x, double y, double z, boolean subscription) {}

    public void open(Player player, List<HomeEntry> homes, int limit, int permanentLimit, int subscriptionSlots) {
        List<ActionButton> buttons = new ArrayList<>();
        for (HomeEntry home : homes) {
            String slot = home.subscription() ? "✦ BREEZY+ SLOT" : "PERMANENT SLOT";
            String label = "🏡  " + home.name()
                    + "\n" + dimension(home.world()) + "  •  "
                    + (int)Math.floor(home.x()) + "  " + (int)Math.floor(home.y()) + "  "
                    + (int)Math.floor(home.z()) + "  •  " + slot;
            buttons.add(button(label, "/home manage " + home.name()));
        }

        buttons.add(button(homes.size() < limit
                        ? "＋  CREATE A HOME\nSave your current location"
                        : "🔒  HOME SLOTS FULL  •  " + homes.size() + " / " + limit,
                homes.size() < limit ? "/sethome" : "/homeshop"));
        buttons.add(button("✦  HOME UPGRADES\nIncrease your permanent home slots", "/homeshop"));

        String description = homes.size() + " / " + limit + " HOME SLOTS USED\n"
                + permanentLimit + " permanent  •  " + subscriptionSlots + " Breezy+ bonus\n\n"
                + (homes.isEmpty()
                    ? "You have no saved homes yet. Create your first home below."
                    : "Select any home to open its details. From there you can teleport, rename, or delete it.");
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("☁  BREEZY SMP  •  YOUR HOMES",
                                NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text(description, NamedTextColor.GRAY))))
                        .build())
                // One full-width action per home makes every saved name easy to spot and select.
                .type(DialogType.multiAction(buttons, null, 1))));
    }

    public void openDetails(Player player, HomeEntry home) {
        String description = "WORLD  •  " + dimension(home.world()) + "\n"
                + "COORDINATES  •  " + (int)Math.floor(home.x()) + ", "
                + (int)Math.floor(home.y()) + ", " + (int)Math.floor(home.z()) + "\n"
                + "SLOT  •  " + (home.subscription() ? "Breezy+ bonus" : "Permanent")
                + "\n\nChoose an action for " + home.name() + ".";
        List<ActionButton> buttons = List.of(
                button("✦  TELEPORT\nTravel to this home", "/home " + home.name()),
                button("✎  RENAME\nChange this home's name", "/home renameprompt " + home.name()),
                button("✕  DELETE\nRemove this home", "/home deleteconfirm " + home.name()),
                button("←  BACK TO HOMES\nReturn to your saved homes", "/home")
        );
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("🏡  " + home.name(),
                                NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text(description, NamedTextColor.GRAY))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2))));
    }

    public void openDeleteConfirmation(Player player, String homeName) {
        List<ActionButton> buttons = List.of(
                button("✕  YES, DELETE " + homeName.toUpperCase(), "/delhome " + homeName),
                button("←  NO, KEEP THIS HOME", "/home manage " + homeName)
        );
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("DELETE HOME?",
                                NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text("This permanently removes '" + homeName
                                        + "'. This cannot be undone.", NamedTextColor.GRAY))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2))));
    }

    private ActionButton button(String label, String command) {
        return ActionButton.builder(Component.text(label))
                .action(DialogAction.staticAction(ClickEvent.runCommand(command)))
                .build();
    }

    private String dimension(String world) {
        String value = world.toLowerCase();
        if (value.contains("nether")) return "NETHER";
        if (value.contains("the_end") || value.endsWith("_end")) return "THE END";
        return "OVERWORLD";
    }
}
