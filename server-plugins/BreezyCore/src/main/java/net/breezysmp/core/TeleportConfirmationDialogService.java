package net.breezysmp.core;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.entity.Player;

import java.util.List;

/** Native Minecraft confirmation screen for incoming teleport requests. */
public final class TeleportConfirmationDialogService {
    public void open(Player target, String requesterName, boolean requesterTeleports) {
        String action = requesterTeleports
                ? requesterName + " wants to teleport to you."
                : "You have been asked to teleport to " + requesterName + ".";
        List<ActionButton> buttons = List.of(
                button("Accept", "/tpaccept confirm"),
                button("Deny", "/tpdeny")
        );
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("Teleport Request"))
                        .canCloseWithEscape(true)
                        .body(List.of(io.papermc.paper.registry.data.dialog.body.DialogBody.plainMessage(
                                Component.text(action + " Accepting starts the normal 3-second teleport delay."))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 2)));
        target.showDialog(dialog);
    }

    private ActionButton button(String label, String command) {
        return ActionButton.builder(Component.text(label))
                .action(DialogAction.staticAction(ClickEvent.runCommand(command.startsWith("/") ? command : "/" + command)))
                .build();
    }
}
