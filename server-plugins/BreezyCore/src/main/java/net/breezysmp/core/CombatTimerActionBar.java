package net.breezysmp.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToLongFunction;

/** Shows remaining combat-tag time in the action bar at the bottom of the HUD. */
public final class CombatTimerActionBar implements Runnable {
    private final ToLongFunction<Player> expiry;
    private final Set<UUID> showing = new HashSet<>();

    public CombatTimerActionBar(ToLongFunction<Player> expiry) {
        this.expiry = expiry;
    }

    @Override
    public void run() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            long until = expiry.applyAsLong(player);
            if (until > now) {
                long seconds = Math.max(1L, (until - now + 999L) / 1000L);
                player.sendActionBar(Component.text("⚔  §cCOMBAT TAG  §f•  §e" + seconds + "s"));
                showing.add(player.getUniqueId());
            } else if (showing.remove(player.getUniqueId())) {
                player.sendActionBar(Component.empty());
            }
        }
    }
}