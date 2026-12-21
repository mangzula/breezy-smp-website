package net.breezysmp.core;

import net.breezysmp.core.economy.EconomyService;
import net.breezysmp.core.economy.YamlEconomyService;
import net.breezysmp.core.command.BalanceCommand;
import net.breezysmp.core.command.PayCommand;
import net.breezysmp.core.command.BaltopCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class BreezyCorePlugin extends JavaPlugin {
    private EconomyService economy;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.economy = new YamlEconomyService(this);
        getServer().getServicesManager().register(EconomyService.class, economy, this,
                org.bukkit.plugin.ServicePriority.Normal);

        getCommand("balance").setExecutor(new BalanceCommand(economy));
        getCommand("pay").setExecutor(new PayCommand(economy));
        getCommand("baltop").setExecutor(new BaltopCommand(economy));
        getLogger().info("BreezyCore economy foundation enabled.");
    }

    @Override
    public void onDisable() {
        if (economy != null) {
            economy.save();
            getServer().getServicesManager().unregister(EconomyService.class, economy);
        }
    }

    public EconomyService getEconomy() {
        return economy;
    }
}
