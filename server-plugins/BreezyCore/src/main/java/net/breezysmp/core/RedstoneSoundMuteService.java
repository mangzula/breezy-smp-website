package net.breezysmp.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Mutes only the vanilla sound effects produced by common redstone components.
 * Redstone behavior and block updates are left untouched.
 */
public final class RedstoneSoundMuteService implements Listener {
    private static final double LISTENER_RADIUS = 32.0;

    private final JavaPlugin plugin;

    public RedstoneSoundMuteService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPistonExtend(BlockPistonExtendEvent event) {
        muteNear(event.getBlock().getLocation());
    }

    @EventHandler
    public void onPistonRetract(BlockPistonRetractEvent event) {
        muteNear(event.getBlock().getLocation());
    }

    @EventHandler
    public void onRedstoneChange(BlockRedstoneEvent event) {
        muteNear(event.getBlock().getLocation());
    }

    @EventHandler
    public void onBlockPhysics(BlockPhysicsEvent event) {
        switch (event.getBlock().getType()) {
            case OBSERVER, REPEATER, COMPARATOR -> muteNear(event.getBlock().getLocation());
            default -> {
            }
        }
    }

    private void muteNear(Location location) {
        Location soundLocation = location.clone();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player player : soundLocation.getWorld().getPlayers()) {
                if (player.getLocation().distanceSquared(soundLocation) > LISTENER_RADIUS * LISTENER_RADIUS) {
                    continue;
                }
                player.stopSound("minecraft:block.piston.extend");
                player.stopSound("minecraft:block.piston.contract");
                player.stopSound("minecraft:block.observer.click");
                player.stopSound("minecraft:block.repeater.click");
                player.stopSound("minecraft:block.comparator.click");
            }
        }, 1L);
    }
}
