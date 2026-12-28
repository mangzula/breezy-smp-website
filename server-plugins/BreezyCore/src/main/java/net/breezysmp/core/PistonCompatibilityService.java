package net.breezysmp.core;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;

/**
 * Ensures piston movement is not left cancelled by another plugin.
 * Runs at MONITOR so ordinary protection and compatibility listeners have
 * already processed the event before BreezyCore applies the server's piston
 * compatibility override.
 */
public final class PistonCompatibilityService implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (event.isCancelled()) {
            event.setCancelled(false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.isCancelled()) {
            event.setCancelled(false);
        }
    }
}

