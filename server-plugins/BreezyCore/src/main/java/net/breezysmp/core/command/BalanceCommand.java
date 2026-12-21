package net.breezysmp.core.command;

import net.breezysmp.core.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;

public final class BalanceCommand implements CommandExecutor {
    private static final DecimalFormat FORMAT = new DecimalFormat("#,##0.00");
    private final EconomyService economy;

    public BalanceCommand(EconomyService economy) { this.economy = economy; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Usage: /balance <player>");
                return true;
            }
            sender.sendMessage(ChatColor.GREEN + "Your Money: $" + FORMAT.format(economy.getBalance(player.getUniqueId())));
            return true;
        }
        if (!sender.hasPermission("breezycore.balance.others")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission.");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "That player must be online.");
            return true;
        }
        sender.sendMessage(ChatColor.GREEN + target.getName() + "'s Money: $" +
                FORMAT.format(economy.getBalance(target.getUniqueId())));
        return true;
    }
}
