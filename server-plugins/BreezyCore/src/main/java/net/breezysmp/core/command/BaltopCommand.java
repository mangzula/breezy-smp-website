package net.breezysmp.core.command;

import net.breezysmp.core.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.text.DecimalFormat;
import java.util.Map;
import java.util.UUID;

public final class BaltopCommand implements CommandExecutor {
    private static final DecimalFormat FORMAT = new DecimalFormat("#,##0.00");
    private final EconomyService economy;

    public BaltopCommand(EconomyService economy) { this.economy = economy; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        sender.sendMessage(ChatColor.GOLD + "==== Breezy SMP Richest Players ====");
        int rank = 1;
        for (Map.Entry<UUID, Double> entry : economy.topBalances(10).entrySet()) {
            OfflinePlayer player = Bukkit.getOfflinePlayer(entry.getKey());
            String name = player.getName() == null ? entry.getKey().toString().substring(0, 8) : player.getName();
            sender.sendMessage(ChatColor.YELLOW + "#" + rank++ + " " + name + ChatColor.GRAY +
                    " - " + ChatColor.GREEN + "$" + FORMAT.format(entry.getValue()));
        }
        return true;
    }
}
