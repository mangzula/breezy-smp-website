package net.breezysmp.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import java.io.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class CrateService implements Listener, CommandExecutor {
    private final BreezyCorePlugin plugin;
    private File dataFile;
    private YamlConfiguration data, settings;
    private final Set<UUID> opening = new HashSet<>();
    private static final List<String> IDS = List.of("common", "rare", "legendary");
    public CrateService(BreezyCorePlugin plugin) { this.plugin = plugin; }
    public void enable() {
        load();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Objects.requireNonNull(plugin.getCommand("crate")).setExecutor(this);
        Objects.requireNonNull(plugin.getCommand("crates")).setExecutor(this);
    }
    public void save() {
        if (data == null) return;
        try { data.save(dataFile); } catch (IOException e) { plugin.getLogger().severe("Crate data save failed: " + e.getMessage()); }
    }
    private void load() {
        File config = new File(plugin.getDataFolder(), "crates.yml");
        if (!config.exists()) plugin.saveResource("crates.yml", false);
        settings = YamlConfiguration.loadConfiguration(config);
        dataFile = new File(plugin.getDataFolder(), "crate-data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
    }
    private boolean valid(String id) { return IDS.contains(id); }
    private int keys(UUID u, String id) { return Math.max(0, data.getInt("keys."+u+"."+id)); }
    private void keys(UUID u, String id, int n) { data.set("keys."+u+"."+id, Math.max(0,n)); }
    private String loc(Block b) { return b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ(); }
    private String at(Block b) {
        String key = loc(b);
        for (String id : IDS) if (key.equals(data.getString("locations."+id))) return id;
        return null;
    }
    private static class OddsHolder implements InventoryHolder {
        public Inventory getInventory() { return null; }
    }
    private List<ConfigurationSection> rewards(String id) {
        List<ConfigurationSection> out = new ArrayList<>();
        ConfigurationSection pool = settings.getConfigurationSection("crates."+id+".rewards");
        if (pool != null) for (String key : pool.getKeys(false)) {
            ConfigurationSection r = pool.getConfigurationSection(key);
            if (r != null && r.getInt("weight") > 0 && r.getInt("amount",1) > 0 && r.getInt("amount",1) <= 64) {
                Material m = Material.matchMaterial(r.getString("material",""));
                if (m != null && m.isItem() && !m.isAir()) out.add(r);
            }
        }
        return out;
    }
    private ItemStack item(ConfigurationSection r) {
        return new ItemStack(Objects.requireNonNull(Material.matchMaterial(r.getString("material",""))), r.getInt("amount",1));
    }
    private long total(List<ConfigurationSection> pool) {
        long n=0; for (ConfigurationSection r:pool) n+=r.getInt("weight"); return n;
    }
    private String name(String id) { return settings.getString("crates."+id+".name",id); }
    private void odds(Player p, String id) {
        List<ConfigurationSection> pool = rewards(id);
        long total=total(pool);
        if (total == 0) { p.sendMessage("§cNo rewards configured."); return; }
        if (pool.size()>54) { p.sendMessage("§cToo many rewards for odds menu."); return; }
        Inventory inv = Bukkit.createInventory(new OddsHolder(), Math.max(9, ((pool.size()+8)/9)*9), "Crate odds: "+id);
        for (ConfigurationSection r:pool) {
            ItemStack stack=item(r);
            var meta=stack.getItemMeta();
            meta.setLore(List.of("§7Chance: §f"+String.format(Locale.US,"%.2f",100.0*r.getInt("weight")/total)+"%"));
            stack.setItemMeta(meta); inv.addItem(stack);
        }
        p.openInventory(inv);
    }
    private void open(Player p, String id) {
        UUID u=p.getUniqueId();
        if (!opening.add(u)) return;
        try {
            if (keys(u,id)<1) { p.sendMessage("§cYou need a "+name(id)+" key."); return; }
            List<ConfigurationSection> pool=rewards(id);
            long total=total(pool);
            if (total==0) { p.sendMessage("§cThis crate has no rewards."); return; }
            long roll=ThreadLocalRandom.current().nextLong(total);
            ConfigurationSection chosen=null;
            for (ConfigurationSection r:pool) { roll-=r.getInt("weight"); if (roll<0) { chosen=r; break; } }
            if (chosen==null) return;
            ItemStack prize=item(chosen);
            if (p.getInventory().firstEmpty()==-1) { p.sendMessage("§cFree an inventory slot first."); return; }
            keys(u,id,keys(u,id)-1); save();
            p.getInventory().addItem(prize);
            p.sendMessage("§aYou won "+prize.getAmount()+"x "+prize.getType().name().toLowerCase(Locale.ROOT)+"!");
        } finally { opening.remove(u); }
    }
    @EventHandler public void interact(PlayerInteractEvent e) {
        if (e.getHand()!=EquipmentSlot.HAND || e.getAction()!=Action.RIGHT_CLICK_BLOCK || e.getClickedBlock()==null) return;
        String id=at(e.getClickedBlock()); if (id==null) return;
        e.setCancelled(true);
        if (e.getPlayer().isSneaking()) odds(e.getPlayer(),id); else open(e.getPlayer(),id);
    }
    @EventHandler public void protect(BlockBreakEvent e) { if (at(e.getBlock())!=null) e.setCancelled(true); }
    @EventHandler public void click(InventoryClickEvent e) { if (e.getInventory().getHolder() instanceof OddsHolder) e.setCancelled(true); }
    @EventHandler public void drag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof OddsHolder) e.setCancelled(true); }
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("crates") || a.length==0 || a[0].equalsIgnoreCase("list")) {
            for (String id:IDS) sender.sendMessage("§6"+id+" §7- "+name(id)+(sender instanceof Player p ? " §fKeys: "+keys(p.getUniqueId(),id) : ""));
            return true;
        }
        String sub=a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("odds") || sub.equals("open")) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
            if (a.length<2 || !valid(a[1])) { sender.sendMessage("§cUse common, rare or legendary."); return true; }
            if (sub.equals("odds")) odds(p,a[1]); else {
                // Opening requires interaction with the placed crate.
                sender.sendMessage("§eRight-click the placed crate to open it.");
            }
            return true;
        }
        if (!sender.hasPermission("breezycore.admin")) { sender.sendMessage("§cNo permission."); return true; }
        if (sub.equals("reload")) { settings=YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(),"crates.yml")); sender.sendMessage("§aCrate settings reloaded."); return true; }
        if (sub.equals("give") && a.length==4 && valid(a[2])) {
            Player target=Bukkit.getPlayerExact(a[1]); int amount;
            try { amount=Integer.parseInt(a[3]); } catch (NumberFormatException ex) { amount=0; }
            if (target==null || amount<1 || amount>100000 || keys(target.getUniqueId(),a[2])>Integer.MAX_VALUE-amount) { sender.sendMessage("§cInvalid player or amount."); return true; }
            UUID u=target.getUniqueId(); keys(u,a[2],keys(u,a[2])+amount); save(); sender.sendMessage("§aKeys granted."); return true;
        }
        if ((sub.equals("place") || sub.equals("remove")) && a.length==2 && valid(a[1]) && sender instanceof Player p) {
            if (sub.equals("remove")) { data.set("locations."+a[1],null); save(); sender.sendMessage("§aCrate unregistered."); return true; }
            Block b=p.getTargetBlockExact(6);
            if (b==null || b.getType().isAir()) { sender.sendMessage("§cLook at a block within 6 blocks."); return true; }
            String existing=at(b);
            if (existing!=null && !existing.equals(a[1])) { sender.sendMessage("§cBlock already registered."); return true; }
            data.set("locations."+a[1],loc(b)); save(); sender.sendMessage("§aCrate registered."); return true;
        }
        sender.sendMessage("§e/crate list | odds <id> | place <id> | remove <id> | give <player> <id> <amount> | reload");
        return true;
    }
}
