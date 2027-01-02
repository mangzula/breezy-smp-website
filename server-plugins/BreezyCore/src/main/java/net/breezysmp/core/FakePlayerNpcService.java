package net.breezysmp.core;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

final class FakePlayerNpcService implements Listener {
    private static final AtomicInteger ENTITY_IDS = new AtomicInteger(1_500_000_000);
    private final JavaPlugin plugin;
    private final ProtocolManager protocol;
    private final List<Npc> npcs = new ArrayList<>();

    FakePlayerNpcService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.protocol = ProtocolLibrary.getProtocolManager();
    }

    void spawn(Location location, Player skinSource) {
        UUID uuid = UUID.randomUUID();
        String name = "BreezyNPC" + String.format("%05d", ThreadLocalRandom.current().nextInt(100000));
        WrappedGameProfile profile = new WrappedGameProfile(uuid, name);
        WrappedGameProfile sourceProfile = WrappedGameProfile.fromPlayer(skinSource);
        profile.getProperties().putAll(sourceProfile.getProperties());
        Npc npc = new Npc(ENTITY_IDS.getAndDecrement(), uuid, name, profile, location.clone());
        npcs.add(npc);
        for (Player viewer : Bukkit.getOnlinePlayers()) show(npc, viewer);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        showTo(event.getPlayer());
    }

    void showTo(Player viewer) {
        if (viewer == null || !viewer.isOnline()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!viewer.isOnline()) return;
            for (Npc npc : List.copyOf(npcs)) show(npc, viewer);
        }, 10L);
    }

    private void show(Npc npc, Player viewer) {
        try {
            PacketContainer info = protocol.createPacket(PacketType.Play.Server.PLAYER_INFO);
            info.getPlayerInfoActions().write(0, EnumSet.of(
                    EnumWrappers.PlayerInfoAction.ADD_PLAYER,
                    EnumWrappers.PlayerInfoAction.UPDATE_LISTED
            ));
            PlayerInfoData data = new PlayerInfoData(
                    npc.uuid, 0, true, EnumWrappers.NativeGameMode.SURVIVAL,
                    npc.profile, WrappedChatComponent.fromText(npc.name)
            );
            info.getPlayerInfoDataLists().write(0, List.of(data));
            protocol.sendServerPacket(viewer, info);

            PacketContainer spawn = protocol.createPacket(PacketType.Play.Server.SPAWN_ENTITY);
            spawn.getModifier().writeDefaults();
            spawn.getIntegers().write(0, npc.entityId);
            spawn.getUUIDs().write(0, npc.uuid);
            spawn.getEntityTypeModifier().write(0, EntityType.PLAYER);
            spawn.getDoubles().write(0, npc.location.getX());
            spawn.getDoubles().write(1, npc.location.getY());
            spawn.getDoubles().write(2, npc.location.getZ());
            byte yaw = (byte) (npc.location.getYaw() * 256.0F / 360.0F);
            byte pitch = (byte) (npc.location.getPitch() * 256.0F / 360.0F);
            spawn.getBytes().write(0, pitch);
            spawn.getBytes().write(1, yaw);
            spawn.getBytes().write(2, yaw);
            spawn.getIntegers().write(1, 0);
            protocol.sendServerPacket(viewer, spawn);

            PacketContainer headRotation = protocol.createPacket(PacketType.Play.Server.ENTITY_HEAD_ROTATION);
            headRotation.getIntegers().write(0, npc.entityId);
            headRotation.getBytes().write(0, yaw);
            protocol.sendServerPacket(viewer, headRotation);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!viewer.isOnline()) return;
                try {
                    PacketContainer remove = protocol.createPacket(PacketType.Play.Server.PLAYER_INFO_REMOVE);
                    remove.getUUIDLists().write(0, List.of(npc.uuid));
                    protocol.sendServerPacket(viewer, remove);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Could not hide fake player from tab list: " + ex.getMessage());
                }
            }, 2L);
        } catch (Exception ex) {
            plugin.getLogger().severe("Could not spawn fake player NPC for " + viewer.getName() + ": " + ex.getMessage());
            ex.printStackTrace();
        }
    }

    void removeAll() {
        for (Npc npc : npcs) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                try {
                    PacketContainer destroy = protocol.createPacket(PacketType.Play.Server.ENTITY_DESTROY);
                    destroy.getIntLists().write(0, List.of(npc.entityId));
                    protocol.sendServerPacket(viewer, destroy);
                    PacketContainer remove = protocol.createPacket(PacketType.Play.Server.PLAYER_INFO_REMOVE);
                    remove.getUUIDLists().write(0, List.of(npc.uuid));
                    protocol.sendServerPacket(viewer, remove);
                } catch (Exception ex) {
                    plugin.getLogger().fine("Could not remove fake player NPC: " + ex.getMessage());
                }
            }
        }
        npcs.clear();
    }

    private record Npc(int entityId, UUID uuid, String name, WrappedGameProfile profile, Location location) {}
}
