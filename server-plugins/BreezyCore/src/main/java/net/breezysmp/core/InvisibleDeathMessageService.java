package net.breezysmp.core;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.event.entity.PlayerDeathEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.potion.PotionEffectType;

/**
 * Masks invisible attackers' usernames in vanilla death messages.
 */
public final class InvisibleDeathMessageService implements Listener {
    private static final char[] GLITCH_SYMBOLS =
            "@#$%!&*?+=<>~^".toCharArray();

    private String scrambledKillerTag() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int length = random.nextInt(8, 13);
        StringBuilder result = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            result.append(GLITCH_SYMBOLS[random.nextInt(GLITCH_SYMBOLS.length)]);
        }
        return result.toString();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getPlayer();
        Player killer = victim.getKiller();
        if (killer == null) return;

        boolean invisible = killer.isInvisible()
                || killer.hasPotionEffect(PotionEffectType.INVISIBILITY);
        if (!invisible) return;

        // Never expose the invisible killer's username in the public death message.
        event.deathMessage(Component.text(
                victim.getName() + " was slain by " + scrambledKillerTag()));
    }
}
