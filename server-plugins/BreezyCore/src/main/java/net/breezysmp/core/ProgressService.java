package net.breezysmp.core;

import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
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
    public void blockBreak(BlockBreakEvent e) {
        if(e.isCancelled()) return;
        String root="players."+e.getPlayer().getUniqueId();
        data.set(root+".blocks-mined",data.getLong(root+".blocks-mined")+1L);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void mobKill(EntityDeathEvent e) {
        if(e.getEntity() instanceof Player) return;
        Player killer=e.getEntity().getKiller();
        if(killer==null) return;
        String root="players."+killer.getUniqueId();
        data.set(root+".mob-kills",data.getInt(root+".mob-kills")+1);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void death(PlayerDeathEvent e) {
        Player victim=e.getEntity(), killer=victim.getKiller();
        String v="players."+victim.getUniqueId();
        data.set(v+".deaths",data.getInt(v+".deaths")+1);
        data.set(v+".killstreak",0);
        if(killer!=null && !killer.equals(victim)) {
            String k="players."+killer.getUniqueId();
            data.set(k+".kills",data.getInt(k+".kills")+1);
            int streak=data.getInt(k+".killstreak")+1;
            data.set(k+".killstreak",streak);
            data.set(k+".highest-killstreak",Math.max(streak,data.getInt(k+".highest-killstreak")));
            String b="bounties."+victim.getUniqueId();
            BigDecimal reward=amount(data.getString(b,"0"));
            if(reward.signum()>0) {
                core.progressCredit(killer.getUniqueId(),reward);
                data.set(b,null);
                Bukkit.broadcastMessage("§6"+killer.getName()+" claimed a "+reward.toPlainString()+" Money bounty on "+victim.getName()+"!");
            }
        }
        save();
    }
    private BigDecimal amount(String s) {
        try { return new BigDecimal(s).setScale(2,RoundingMode.UNNECESSARY); }
        catch(RuntimeException e) { return BigDecimal.ZERO.setScale(2,RoundingMode.DOWN); }
    }
    private String duration(int minutes) {
        int days=minutes/1440, hours=(minutes%1440)/60, mins=minutes%60;
        if(days>0) return days+"d "+hours+"h "+mins+"m";
        if(hours>0) return hours+"h "+mins+"m";
        return mins+"m";
    }
    private UUID resolvePlayer(String name) {
        Player online=Bukkit.getPlayerExact(name);
        if(online!=null) return online.getUniqueId();
        OfflinePlayer offline=Bukkit.getOfflinePlayer(name);
        return offline.hasPlayedBefore()?offline.getUniqueId():null;
    }
    public boolean command(CommandSender sender,String cmd,String[] args,YamlConfiguration transactions) {
        if(!(sender instanceof Player p)) { sender.sendMessage("In-game only."); return true; }
        switch(cmd.toLowerCase(Locale.ROOT)) {
            case "stats" -> {
                UUID targetId=args.length==0?p.getUniqueId():resolvePlayer(args[0]);
                if(targetId==null) { p.sendMessage("§cThat player has not joined before."); return true; }
                OfflinePlayer target=Bukkit.getOfflinePlayer(targetId);
                String root="players."+targetId;
                int kills=data.getInt(root+".kills"), deaths=data.getInt(root+".deaths");
                double kd=deaths==0?kills:(double)kills/deaths;
                String name=target.getName()==null?"Unknown":target.getName();
                p.sendMessage("§6§lBreezy SMP Stats — "+name);
                p.sendMessage("§eKills: §f"+kills+" §8| §eDeaths: §f"+deaths+" §8| §eK/D: §f"+String.format(Locale.US,"%.2f",kd));
                p.sendMessage("§ePlaytime: §f"+duration(data.getInt(root+".minutes")));
                p.sendMessage("§eBlocks mined: §f"+data.getLong(root+".blocks-mined")+" §8| §eMob kills: §f"+data.getInt(root+".mob-kills"));
                p.sendMessage("§eKillstreak: §f"+data.getInt(root+".killstreak")+" §8| §eBest: §f"+data.getInt(root+".highest-killstreak"));
            }
            case "playtime" -> open(p);
            case "bounty", "bounties" -> {
                if(args.length==0 || args[0].equalsIgnoreCase("list")) { openBounties(p); return true; }
                int offset=args[0].equalsIgnoreCase("add")?1:0;
                if(args.length!=offset+2) {
                    p.sendMessage("§cUsage: /bounty add <player> <amount>");
                    return true;
                }
                UUID targetId=resolvePlayer(args[offset]);
                if(targetId==null) { p.sendMessage("§cThat player has not joined before."); return true; }
                BigDecimal a=amount(args[offset+1]);
                if(a.signum()<=0) { p.sendMessage("§cEnter a positive amount with up to two decimals."); return true; }
                if(!core.progressPay(p.getUniqueId(),a)) { p.sendMessage("§cNot enough earned Money."); return true; }
                String b="bounties."+targetId;
                BigDecimal total=amount(data.getString(b,"0")).add(a).setScale(2,RoundingMode.DOWN);
                data.set(b,total.toPlainString()); save();
                String targetName=Bukkit.getOfflinePlayer(targetId).getName();
                Bukkit.broadcastMessage("§6"+p.getName()+" added "+a.toPlainString()+" Money to the bounty on "+(targetName==null?args[offset]:targetName)+"! §eTotal: "+total.toPlainString());
            }
        }
        return true;
    }
    private static class Menu implements InventoryHolder { public Inventory getInventory(){return null;} }
    private ItemStack icon(Material mat,String name,String... lore) {
        ItemStack item=new ItemStack(mat); ItemMeta m=item.getItemMeta(); m.setDisplayName(name); m.setLore(Arrays.asList(lore)); item.setItemMeta(m); return item;
    }
    private void openBounties(Player p) {
        Inventory inv=Bukkit.createInventory(new Menu(),54,"§8Active Player Bounties");
        ConfigurationSection section=data.getConfigurationSection("bounties");
        List<Map.Entry<UUID,BigDecimal>> ranked=new ArrayList<>();
        if(section!=null) for(String id:section.getKeys(false)) {
            try {
                UUID uuid=UUID.fromString(id); BigDecimal value=amount(section.getString(id,"0"));
                if(value.signum()>0) ranked.add(Map.entry(uuid,value));
            } catch(IllegalArgumentException ignored) {}
        }
        ranked.sort(Map.Entry.<UUID,BigDecimal>comparingByValue().reversed());
        int slot=0,place=1;
        for(Map.Entry<UUID,BigDecimal> entry:ranked) {
            if(slot>=45) break;
            OfflinePlayer target=Bukkit.getOfflinePlayer(entry.getKey());
            ItemStack head=new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta=(SkullMeta)head.getItemMeta();
            if(target.getName()!=null) meta.setOwningPlayer(target);
            meta.setDisplayName("§e#"+place+++" §f"+(target.getName()==null?"Unknown":target.getName()));
            meta.setLore(List.of("§7Bounty: §a"+entry.getValue().toPlainString()+" Money","§7Status: "+(target.isOnline()?"§aOnline":"§7Offline")));
            head.setItemMeta(meta); inv.setItem(slot++,head);
        }
        if(ranked.isEmpty()) inv.setItem(22,icon(Material.PAPER,"§7No active bounties","§8Be the first to place one."));
        inv.setItem(49,icon(Material.GOLD_INGOT,"§6§lPLAYER BOUNTIES","§7Highest bounties appear first.","§7Rewards are paid in regular Money.","§7Use §f/bounty add <player> <amount>"));
        inv.setItem(53,icon(Material.WRITABLE_BOOK,"§e§lPLACE A BOUNTY","§7Command: §f/bounty add <player> <amount>"));
        p.openInventory(inv);
    }
    @EventHandler public void bountyClick(InventoryClickEvent e) {
        if(!(e.getInventory().getHolder() instanceof Menu) || !e.getView().getTitle().equals("§8Active Player Bounties")) return;
        e.setCancelled(true);
    }
    @EventHandler public void bountyDrag(InventoryDragEvent e) {
        if(e.getInventory().getHolder() instanceof Menu && e.getView().getTitle().equals("§8Active Player Bounties")) e.setCancelled(true);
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
        if(!(e.getInventory().getHolder() instanceof Menu) || !e.getView().getTitle().equals("§8Playtime Rewards")) return;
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
        if(e.getInventory().getHolder() instanceof Menu && e.getView().getTitle().equals("§8Playtime Rewards")) e.setCancelled(true);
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
