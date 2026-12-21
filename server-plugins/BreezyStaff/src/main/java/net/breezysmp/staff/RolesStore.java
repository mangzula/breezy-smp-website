package net.breezysmp.staff;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

public final class RolesStore {
    private final BreezyStaffPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    public RolesStore(BreezyStaffPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "roles.yml");
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            throw new IllegalStateException("Could not create BreezyStaff data folder.");
        }
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public synchronized String getRole(UUID playerId) {
        return data.getString("players." + playerId, "member").toLowerCase(Locale.ROOT);
    }

    public synchronized void setRole(UUID playerId, String role) {
        data.set("players." + playerId, role.toLowerCase(Locale.ROOT));
        save();
    }

    public synchronized void save() {
        try {
            data.save(file);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save roles.yml: " + exception.getMessage());
        }
    }
}
