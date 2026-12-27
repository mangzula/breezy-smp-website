package net.breezysmp.core;

import io.papermc.paper.event.player.PlayerDeathEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.potion.PotionEffectType;

/**
 * Keeps invisible attackers' names readable in vanilla death messages.
 * Uses the account username, never a formatted or obfuscated display name.
 */
public final class InvisibleDeathMessageService implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getPlayer();
        Player killer = victim.getKiller();
        if (killer == null) return;

        boolean invisible = killer.isInvisible()
                || killer.hasPotionEffect(PotionEffectType.INVISIBILITY);
        if (!invisible) return;

        event.deathMessage(Component.text(victim.getName() + " was slain by " + killer.getName()));
    }
}
