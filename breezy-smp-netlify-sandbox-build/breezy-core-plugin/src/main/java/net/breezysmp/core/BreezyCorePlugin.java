package net.breezysmp.core;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public final class BreezyCorePlugin extends JavaPlugin implements Listener {
    private final Map<UUID, BigDecimal> balances = new LinkedHashMap<>();
    private File balancesFile;
    private YamlConfiguration balancesConfig;
    private BigDecimal startingBalance;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        startingBalance = money(getConfig().getString("economy.starting-balance", "0.00"));
        loadBalances();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("BreezyCore economy foundation enabled. No external economy dependency is used.");
    }

    @Override
    public void onDisable() {
        saveBalances();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (!balances.containsKey(uuid)) {
            balances.put(uuid, startingBalance);
            saveBalances();
        }
    }

    private BigDecimal money(String input) {
        try {
            return new BigDecimal(input).setScale(2, RoundingMode.DOWN);
        } catch (NumberFormatException exception) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.DOWN);
        }
    }

    private BigDecimal balance(UUID uuid) {
        return balances.computeIfAbsent(uuid, ignored -> startingBalance);
    }

    private void loadBalances() {
        balancesFile = new File(getDataFolder(), getConfig().getString("storage.balances-file", "balances.yml"));
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().severe("Could not create plugin data directory; economy storage is unavailable.");
            return;
        }
        balancesConfig = YamlConfiguration.loadConfiguration(balancesFile);
        ConfigurationSection section = balancesConfig.getConfigurationSection("balances");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            try {
                balances.put(UUID.fromString(key), money(String.valueOf(section.get(key))));
            } catch (IllegalArgumentException exception) {
                getLogger().warning("Skipping invalid balance UUID: " + key);
            }
        }
    }

    private void saveBalances() {
        if (balancesConfig == null || balancesFile == null) return;
        balancesConfig.set("balances", null);
        for (Map.Entry<UUID, BigDecimal> entry : balances.entrySet()) {
            balancesConfig.set("balances." + entry.getKey(), entry.getValue().toPlainString());
        }
        try {
            balancesConfig.save(balancesFile);
        } catch (IOException exception) {
            getLogger().severe("Could not save economy balances: " + exception.getMessage());
        }
    }

    private String format(BigDecimal amount) {
        return "$" + amount.setScale(2, RoundingMode.DOWN).toPlainString();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase()) {
            case "money" -> moneyCommand(sender);
            case "pay" -> payCommand(sender, args);
            case "baltop" -> baltopCommand(sender);
            default -> false;
        };
    }

    private boolean moneyCommand(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        sender.sendMessage("Your balance: " + format(balance(player.getUniqueId())));
        return true;
    }

    private boolean payCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player payer)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }
        if (args.length != 2) {
            sender.sendMessage("Usage: /pay <player> <amount>");
            return true;
        }
        Player recipient = Bukkit.getPlayerExact(args[0]);
        if (recipient == null) {
            sender.sendMessage("That player must be online to receive payment right now.");
            return true;
        }
        if (recipient.getUniqueId().equals(payer.getUniqueId())) {
            sender.sendMessage("You cannot pay yourself.");
            return true;
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(args[1]).setScale(2, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException exception) {
            sender.sendMessage("Enter a valid amount with up to two decimal places.");
            return true;
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            sender.sendMessage("The amount must be greater than zero.");
            return true;
        }
        BigDecimal maximum = money(getConfig().getString("economy.max-pay-amount", "0"));
        if (maximum.signum() > 0 && amount.compareTo(maximum) > 0) {
            sender.sendMessage("That payment exceeds the configured limit.");
            return true;
        }

        BigDecimal payerBalance = balance(payer.getUniqueId());
        if (payerBalance.compareTo(amount) < 0) {
            sender.sendMessage("You do not have enough Money.");
            return true;
        }

        balances.put(payer.getUniqueId(), payerBalance.subtract(amount));
        balances.put(recipient.getUniqueId(), balance(recipient.getUniqueId()).add(amount));
        saveBalances();
        payer.sendMessage("You paid " + recipient.getName() + " " + format(amount) + ".");
        recipient.sendMessage("You received " + format(amount) + " from " + payer.getName() + ".");
        return true;
    }

    private boolean baltopCommand(CommandSender sender) {
        int limit = Math.max(1, getConfig().getInt("economy.baltop-size", 10));
        var ranked = balances.entrySet().stream()
                .filter(entry -> entry.getValue().signum() > 0)
                .sorted(Map.Entry.<UUID, BigDecimal>comparingByValue(Comparator.reverseOrder()))
                .limit(limit)
                .collect(Collectors.toList());

        sender.sendMessage("§6§lBreezy SMP — Richest Players");
        if (ranked.isEmpty()) {
            sender.sendMessage("§7No balances have been recorded yet.");
            return true;
        }
        int position = 1;
        for (Map.Entry<UUID, BigDecimal> entry : ranked) {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(entry.getKey());
            String name = offline.getName() == null ? "Unknown" : offline.getName();
            sender.sendMessage("§e#" + position++ + " §f" + name + " §7— §a" + format(entry.getValue()));
        }
        return true;
    }
}
