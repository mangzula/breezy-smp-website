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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Compact Java Edition homes grid built with native Minecraft dialog buttons. */
public final class HomesDialogService {
    public record HomeEntry(String name, String world, double x, double y, double z, boolean subscription) {}

    public void open(Player player, List<HomeEntry> homes, int limit, int permanentLimit, int subscriptionSlots) {
        List<ActionButton> buttons = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        for (HomeEntry home : homes) usedNames.add(home.name().toLowerCase(Locale.ROOT));

        int homeIndex = 1;
        for (int slot = 0; slot < Math.max(3, limit); slot++) {
            if (slot < homes.size()) {
                HomeEntry home = homes.get(slot);
                buttons.add(homeButton(home.name(), "/home manage " + home.name()));
                continue;
            }

            String newName;
            do {
                newName = "home" + homeIndex++;
            } while (usedNames.contains(newName));
            usedNames.add(newName);
            buttons.add(homeButton("New Home", "/sethome " + newName));
        }

        String description = homes.size() + " / " + limit + " homes used";
        if (permanentLimit != limit || subscriptionSlots > 0) {
            description += "  •  " + permanentLimit + " permanent";
            if (subscriptionSlots > 0) description += "  •  " + subscriptionSlots + " Breezy+";
        }

        final String descriptionText = description;
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("YOUR HOMES", NamedTextColor.WHITE)
                                .decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text(descriptionText, NamedTextColor.GRAY))))
                        .build())
                // Three small rectangular home buttons per row.
                .type(DialogType.multiAction(buttons, null, 3))));
    }

    public void openDetails(Player player, HomeEntry home) {
        String description = "WORLD  •  " + dimension(home.world()) + "\n"
                + "COORDINATES  •  " + (int)Math.floor(home.x()) + ", "
                + (int)Math.floor(home.y()) + ", " + (int)Math.floor(home.z()) + "\n"
                + "SLOT  •  " + (home.subscription() ? "Breezy+ bonus" : "Permanent");
        List<ActionButton> buttons = List.of(
                button("TELEPORT", "/home " + home.name()),
                button("RENAME", "/home renameprompt " + home.name()),
                button("DELETE", "/home deleteconfirm " + home.name()),
                button("BACK", "/home")
        );
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(home.name(), NamedTextColor.WHITE)
                                .decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text(description, NamedTextColor.GRAY))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2))));
    }

    public void openDeleteConfirmation(Player player, String homeName) {
        List<ActionButton> buttons = List.of(
                button("DELETE", "/delhome " + homeName),
                button("CANCEL", "/home manage " + homeName)
        );
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("DELETE HOME?", NamedTextColor.RED)
                                .decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text("This permanently removes '" + homeName
                                        + "'. This cannot be undone.", NamedTextColor.GRAY))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2))));
    }

    private ActionButton homeButton(String label, String command) {\n        return ActionButton.builder(Component.text(label))\n                .width(100)\n                .action(DialogAction.staticAction(ClickEvent.runCommand(command)))\n                .build();\n    }\n\n    private ActionButton button(String label, String command) {
        return ActionButton.builder(Component.text(label))
                .action(DialogAction.staticAction(ClickEvent.runCommand(command)))
                .build();
    }

    private String dimension(String world) {
        String value = world.toLowerCase(Locale.ROOT);
        if (value.contains("nether")) return "NETHER";
        if (value.contains("the_end") || value.endsWith("_end")) return "THE END";
        return "OVERWORLD";
    }
}
