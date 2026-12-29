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

/** Vanilla-style Java Edition Breezy hub. Bedrock clients use the compatible inventory fallback. */
public final class MainMenuDialogService {
    public void open(Player player) {
        List<ActionButton> buttons = new ArrayList<>(List.of(
                button("⚙  SETTINGS", "/settings", NamedTextColor.AQUA),
                button("♧  FRIENDS", "/friend list", NamedTextColor.GREEN),
                button("▤  PLAYER STATS", "/stats", NamedTextColor.GOLD),
                button("⌂  HOMES", "/home", NamedTextColor.YELLOW)
        ));
        if (player.hasPermission("breezystaff.menu") || player.hasPermission("breezycore.staffmessages")) {
            buttons.add(button("✦  STAFF MENU", "/staffmenu", NamedTextColor.RED));
        }
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("☁  BREEZY SMP", NamedTextColor.AQUA)
                                .decoration(TextDecoration.BOLD, true))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text("YOUR SERVER. YOUR ADVENTURE.\nChoose where you want to go.",
                                        NamedTextColor.GRAY))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2)));
        player.showDialog(dialog);
    }

    private ActionButton button(String label, String command, NamedTextColor color) {
        return ActionButton.builder(Component.text(label, color).decoration(TextDecoration.BOLD, true))
                .action(DialogAction.staticAction(ClickEvent.runCommand(command)))
                .build();
    }
}
