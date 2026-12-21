package net.breezysmp.core.economy;

import net.breezysmp.core.BreezyCorePlugin;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public final class YamlEconomyService implements EconomyService {
    private final BreezyCorePlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    public YamlEconomyService(BreezyCorePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "economy.yml");
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            throw new IllegalStateException("Could not create BreezyCore data folder.");
        }
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    private String path(UUID id) {
        return "accounts." + id;
    }

    @Override
    public synchronized double getBalance(UUID id) {
        return Math.max(0.0, data.getDouble(path(id) + ".balance", 0.0));
    }

    @Override
    public synchronized boolean hasEarnedMoney(UUID id) {
        return data.getBoolean(path(id) + ".hasEarnedMoney", false);
    }

    @Override
    public synchronized boolean deposit(UUID id, double amount) {
        if (!valid(amount)) return false;
        String base = path(id);
        data.set(base + ".balance", getBalance(id) + amount);
        data.set(base + ".hasEarnedMoney", true);
        save();
        return true;
    }

    @Override
    public synchronized boolean withdraw(UUID id, double amount) {
        if (!valid(amount) || getBalance(id) < amount) return false;
        data.set(path(id) + ".balance", getBalance(id) - amount);
        save();
        return true;
    }

    @Override
    public synchronized boolean transfer(UUID from, UUID to, double amount) {
        if (from.equals(to) || !valid(amount) || !hasEarnedMoney(from) || getBalance(from) < amount) {
            return false;
        }
        data.set(path(from) + ".balance", getBalance(from) - amount);
        String target = path(to);
        data.set(target + ".balance", getBalance(to) + amount);
        data.set(target + ".hasEarnedMoney", true);
        save();
        return true;
    }

    @Override
    public synchronized Map<UUID, Double> topBalances(int limit) {
        Map<UUID, Double> result = new LinkedHashMap<>();
        if (data.getConfigurationSection("accounts") == null) return result;
        data.getConfigurationSection("accounts").getKeys(false).stream()
                .map(key -> {
                    try { return UUID.fromString(key); }
                    catch (IllegalArgumentException ignored) { return null; }
                })
                .filter(id -> id != null)
                .map(id -> Map.entry(id, getBalance(id)))
                .sorted(Map.Entry.<UUID, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(Math.max(1, limit))
                .forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }

    private boolean valid(double amount) {
        return Double.isFinite(amount) && amount > 0.0;
    }

    @Override
    public synchronized void save() {
        try {
            data.save(file);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save economy.yml: " + exception.getMessage());
        }
    }
}
