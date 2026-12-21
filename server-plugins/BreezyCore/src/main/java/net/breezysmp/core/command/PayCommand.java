package net.breezysmp.core.command;

import net.breezysmp.core.economy.EconomyService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;

public final class PayCommand implements CommandExecutor {
    private static final DecimalFormat FORMAT = new DecimalFormat("#,##0.00");
    private final EconomyService economy;

    public PayCommand(EconomyService economy) { this.economy = economy; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (args.length != 2) {
            player.sendMessage(ChatColor.RED + "Usage: /pay <player> <amount>");
            return true;
        }
        if (!economy.hasEarnedMoney(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "You must earn Money before you can pay players.");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            player.sendMessage(ChatColor.RED + "That player is not online.");
            return true;
        }
        final double amount;
        try {
            amount = Double.parseDouble(args[1]);
        } catch (NumberFormatException exception) {
            player.sendMessage(ChatColor.RED + "Enter a valid amount.");
            return true;
        }
        if (!Double.isFinite(amount) || amount <= 0 || !economy.transfer(player.getUniqueId(), target.getUniqueId(), amount)) {
            player.sendMessage(ChatColor.RED + "Payment failed. Check your balance and amount.");
            return true;
        }
        player.sendMessage(ChatColor.GREEN + "You paid " + target.getName() + " $" + FORMAT.format(amount) + ".");
        target.sendMessage(ChatColor.GREEN + player.getName() + " paid you $" + FORMAT.format(amount) + ".");
        return true;
    }
}
