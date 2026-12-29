package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Native Java Edition homes menu. Bedrock clients use the existing inventory GUI. */
public final class HomesDialogService {
    public record HomeEntry(String name, String world, double x, double y, double z, boolean subscription) {}

    public void open(Player player, List<HomeEntry> homes, int limit, int permanentLimit, int subscriptionSlots) {
        List<ActionButton> buttons = new ArrayList<>();
        for (HomeEntry home : homes) {
            String dimension = dimension(home.world());
            String slot = home.subscription() ? " ✦ PLUS SLOT" : " • PERMANENT";
            String label = "🏡  " + home.name() + "  •  " + dimension
                    + "\n📍  " + (int)Math.floor(home.x()) + ", " + (int)Math.floor(home.y()) + ", "
                    + (int)Math.floor(home.z()) + slot;
            buttons.add(button(label, "/home " + home.name()));
        }
        if (homes.size() < limit) {
            buttons.add(button("➕  SET A HOME\nSave your current location", "/sethome"));
        } else {
            buttons.add(button("🔒  HOME SLOTS FULL\n" + homes.size() + " / " + limit + " slots used", "/homeshop"));
        }
        buttons.add(button("🛒  HOME UPGRADES\nView permanent slot upgrades", "/homeshop"));
        if (buttons.isEmpty()) buttons.add(button("🏡  CREATE YOUR FIRST HOME", "/sethome"));

        String description = "☁  YOUR PLACES, READY WHEN YOU ARE\n"
                + "✦  " + homes.size() + " / " + limit + " total slots"
                + "     •     " + permanentLimit + " permanent"
                + "     •     " + subscriptionSlots + " Breezy+ bonus\n"
                + (homes.isEmpty()
                    ? "You have no saved homes yet. Set one to create your first destination."
                    : "Select a destination to begin your 3-second teleport. Teleports cancel if combat starts.");
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("☁  BREEZY SMP  •  YOUR HOMES"))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text(description))))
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
