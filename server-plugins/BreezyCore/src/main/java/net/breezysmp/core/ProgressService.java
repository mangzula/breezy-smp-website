package net.breezysmp.core;

import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import java.io.*;
import java.math.*;
import java.util.*;

public final class ProgressService implements Listener {
    private final BreezyCorePlugin core;
    private final File file;
    private final YamlConfiguration data;
    private static final int[] TIERS = {15,30,60,120,240,480};
    private static final int[] COINS = {1,2,3,5,8,15};
    public ProgressService(BreezyCorePlugin core) {
        this.core=core;
        file=new File(core.getDataFolder(),"progress.yml");
        data=YamlConfiguration.loadConfiguration(file);
    }
    public void save() {
        try { data.save(file); } catch(IOException e) { core.getLogger().severe("Progress save failed: "+e.getMessage()); }
    }
    public void minute() {
        for(Player p:Bukkit.getOnlinePlayers()) {
            String root="players."+p.getUniqueId();
            data.set(root+".minutes",data.getInt(root+".minutes")+1);
        }
        save();
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void death(PlayerDeathEvent e) {
        Player victim=e.getEntity(), killer=victim.getKiller();
        String v="players."+victim.getUniqueId();
        data.set(v+".deaths",data.getInt(v+".deaths")+1);
        if(killer!=null && !killer.equals(victim)) {
            String k="players."+killer.getUniqueId();
            data.set(k+".kills",data.getInt(k+".kills")+1);
            String b="bounties."+victim.getUniqueId();
            BigDecimal reward=amount(data.getString(b,"0"));
            if(reward.signum()>0) {
                core.progressCredit(killer.getUniqueId(),reward);
                data.set(b,null);
                Bukkit.broadcastMessage("§6"+killer.getName()+" claimed a "+reward+" Money bounty on "+victim.getName()+"!");
            }
        }
        save();
    }
    private BigDecimal amount(String s) {
        try { return new BigDecimal(s).setScale(2,RoundingMode.UNNECESSARY); }
        catch(RuntimeException e) { return BigDecimal.ZERO; }
    }
    public boolean command(CommandSender sender,String cmd,String[] args,YamlConfiguration transactions) {
        if(!(sender instanceof Player p)) { sender.sendMessage("In-game only."); return true; }
        switch(cmd.toLowerCase(Locale.ROOT)) {
            case "stats" -> openStats(p);
            case "playtime" -> open(p);
            case "bounties" -> {
                if(args.length==0 || args[0].equalsIgnoreCase("list")) {
                    p.sendMessage("§6§lActive bounties");
                    ConfigurationSection b=data.getConfigurationSection("bounties");
                    if(b==null) p.sendMessage("§7No active bounties.");
                    else for(String id:b.getKeys(false)) {
                        try { OfflinePlayer t=Bukkit.getOfflinePlayer(UUID.fromString(id)); p.sendMessage("§e"+t.getName()+" §7- §a"+b.getString(id)); }
                        catch(IllegalArgumentException ignored) {}
                    }
                    p.sendMessage("§7Place: /bounties <player> <amount>");
                    return true;
                }
                if(args.length!=2) { p.sendMessage("§cUsage: /bounties <player> <amount>"); return true; }
                OfflinePlayer target=Bukkit.getOfflinePlayer(args[0]);
                if(!target.hasPlayedBefore() && !target.isOnline()) { p.sendMessage("§cUnknown player."); return true; }
                if(target.getUniqueId().equals(p.getUniqueId())) { p.sendMessage("§cCannot bounty yourself."); return true; }
                BigDecimal a=amount(args[1]);
                if(a.signum()<=0) { p.sendMessage("§cEnter a positive amount."); return true; }
                if(!core.progressPay(p.getUniqueId(),a)) { p.sendMessage("§cNot enough earned Money."); return true; }
                String b="bounties."+target.getUniqueId();
                data.set(b,amount(data.getString(b,"0")).add(a).toPlainString()); save();
                Bukkit.broadcastMessage("§6"+p.getName()+" placed a "+a+" Money bounty on "+target.getName()+"!");
            }
        }
        return true;
    }
    private static class StatsMenu implements InventoryHolder { public Inventory getInventory(){return null;} }
    private ItemStack statsIcon(Material material, String title, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) { meta.setDisplayName(title); meta.setLore(Arrays.asList(lore)); item.setItemMeta(meta); }
        return item;
    }
    public void openStats(Player player) {
        String root = "players." + player.getUniqueId();
        int kills = data.getInt(root + ".kills");
        int deaths = data.getInt(root + ".deaths");
        int minutes = data.getInt(root + ".minutes");
        String kd = deaths == 0 ? String.format(Locale.ROOT, "%.2f", (double) kills)
                : String.format(Locale.ROOT, "%.2f", (double) kills / deaths);
        Inventory inv = Bukkit.createInventory(new StatsMenu(), 45, "§8✦ Player Profile");
        ItemStack filler = statsIcon(Material.BLACK_STAINED_GLASS_PANE, "§0 ");
        for (int i = 0; i < 45; i++) if (i < 9 || i >= 36 || i % 9 == 0 || i % 9 == 8) inv.setItem(i, filler);
        inv.setItem(4, statsIcon(Material.PLAYER_HEAD, "§b§l" + player.getName(),
                "§7Your Breezy SMP profile"));
        inv.setItem(10, statsIcon(Material.IRON_SWORD, "§c§lKILLS", "§f" + kills));
        inv.setItem(12, statsIcon(Material.SKELETON_SKULL, "§7§lDEATHS", "§f" + deaths));
        inv.setItem(14, statsIcon(Material.GOLDEN_SWORD, "§e§lK/D RATIO", "§f" + kd));
        inv.setItem(16, statsIcon(Material.CLOCK, "§a§lPLAYTIME",
                "§f" + (minutes / 60) + "h " + (minutes % 60) + "m"));
        inv.setItem(29, statsIcon(Material.GOLD_INGOT, "§6§lMONEY",
                "§f$" + core.progressBalance(player.getUniqueId()).setScale(2, RoundingMode.DOWN).toPlainString()));
        inv.setItem(31, statsIcon(Material.SUNFLOWER, "§e§lMANGCOINS",
                "§f" + core.mangcoinBalance(player.getUniqueId())));
        inv.setItem(33, statsIcon(Material.NAME_TAG, "§b§lRANK",
                "§f" + core.progressRank(player.getUniqueId())));
        inv.setItem(40, statsIcon(Material.BARRIER, "§c§lCLOSE", "§7Close your profile"));
        player.openInventory(inv);
    }
    private static class Menu implements InventoryHolder { public Inventory getInventory(){return null;} }
    private ItemStack icon(Material mat,String name,String... lore) {
        ItemStack item=new ItemStack(mat); ItemMeta m=item.getItemMeta(); m.setDisplayName(name); m.setLore(Arrays.asList(lore)); item.setItemMeta(m); return item;
    }
    private void open(Player p) {
        Inventory inv=Bukkit.createInventory(new Menu(),27,"§8Playtime Rewards");
        int minutes=data.getInt("players."+p.getUniqueId()+".minutes");
        for(int i=0;i<TIERS.length;i++) {
            boolean claimed=data.getBoolean("players."+p.getUniqueId()+".claimed."+i);
            inv.setItem(10+i,icon(claimed?Material.GRAY_DYE:minutes>=TIERS[i]?Material.LIME_DYE:Material.RED_DYE,
                "§e"+TIERS[i]+" minutes","§7Reward: "+COINS[i]+" Mangcoins",claimed?"§7Claimed":minutes>=TIERS[i]?"§aClick to claim":"§cLocked"));
        }
        inv.setItem(22,icon(Material.CLOCK,"§eYour playtime","§f"+minutes+" minutes"));
        p.openInventory(inv);
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof StatsMenu) {
            e.setCancelled(true);
            if (e.getWhoClicked() instanceof Player p && e.getRawSlot() == 40) p.closeInventory();
            return;
        }
        if(!(e.getInventory().getHolder() instanceof Menu)) return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)) return;
        int i=e.getRawSlot()-10;
        if(i<0||i>=TIERS.length) return;
        String root="players."+p.getUniqueId();
        if(data.getInt(root+".minutes")<TIERS[i]||data.getBoolean(root+".claimed."+i)) return;
        data.set(root+".claimed."+i,true); save(); core.progressCoins(p.getUniqueId(),COINS[i]);
        p.sendMessage("§aClaimed "+COINS[i]+" Mangcoins!"); open(p);
    }
    @EventHandler public void drag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu || e.getInventory().getHolder() instanceof StatsMenu) e.setCancelled(true);
    }
    public boolean auctionHistory(CommandSender sender,YamlConfiguration transactions) {
        if(!(sender instanceof Player p)) { sender.sendMessage("In-game only."); return true; }
        ConfigurationSection entries=transactions.getConfigurationSection("entries");
        p.sendMessage("§6§lAuction History");
        if(entries==null) { p.sendMessage("§7No auction history."); return true; }
        List<String> keys=new ArrayList<>(entries.getKeys(false));
        keys.sort((a,b)-> { try {return Integer.compare(Integer.parseInt(b),Integer.parseInt(a));} catch(NumberFormatException e){return b.compareTo(a);} });
        int count=0;
        for(String key:keys) {
            String root="entries."+key, type=transactions.getString(root+".type","");
            if(!type.equals("AH_BUY")) continue;
            boolean buy=p.getUniqueId().toString().equals(transactions.getString(root+".from"));
            boolean sell=p.getUniqueId().toString().equals(transactions.getString(root+".to"));
            if(!buy&&!sell) continue;
            p.sendMessage((buy?"§cBought ":"§aSold ")+"§f"+transactions.getString(root+".details","Auction")+" §7— §a"+transactions.getString(root+".amount","0")+" §7"+transactions.getString(root+".time",""));
            if(++count>=20) break;
        }
        if(count==0) p.sendMessage("§7No auction history.");
        return true;
    }
}
