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
    private static final List<String> IDS = List.of("combat", "elite", "breeze");
    public CrateService(BreezyCorePlugin plugin) { this.plugin = plugin; }
    public void enable() {
        load();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Objects.requireNonNull(plugin.getCommand("crate")).setExecutor(this);
        Objects.requireNonNull(plugin.getCommand("crates")).setExecutor(this);
        Objects.requireNonNull(plugin.getCommand("crateshop")).setExecutor(this);
        Bukkit.getScheduler().runTaskLater(plugin, this::rebuildModels, 20L);
    }
    public boolean save() {
        if (data == null) return false;
        try { data.save(dataFile); return true; }
        catch (IOException e) { plugin.getLogger().severe("Crate data save failed: " + e.getMessage()); return false; }
    }

    public void rollPlaytimeKeyDrop(Player player) {
        int chance = Math.max(0, Math.min(100, settings.getInt("key-drops.chance-per-active-interval", 5)));
        if (chance == 0 || ThreadLocalRandom.current().nextInt(100) >= chance) return;
        int combat = Math.max(0, settings.getInt("key-drops.weights.combat", 70));
        int elite = Math.max(0, settings.getInt("key-drops.weights.elite", 25));
        int breeze = Math.max(0, settings.getInt("key-drops.weights.breeze", 5));
        int total = combat + elite + breeze;
        if (total <= 0) return;
        int roll = ThreadLocalRandom.current().nextInt(total);
        String id = roll < combat ? "combat" : roll < combat + elite ? "elite" : "breeze";
        UUID uuid = player.getUniqueId();
        int previous = keys(uuid, id);
        if (previous == Integer.MAX_VALUE) return;
        keys(uuid, id, previous + 1);
        if (!save()) { keys(uuid, id, previous); return; }
        player.sendMessage("§6§lBREEZY §eLucky drop! You found a §f" + name(id) + " Key§e!");
    }
    private void load() {
        File config = new File(plugin.getDataFolder(), "crates.yml");
        if (!config.exists()) plugin.saveResource("crates.yml", false);
        settings = YamlConfiguration.loadConfiguration(config);
        try (InputStreamReader defaults = new InputStreamReader(Objects.requireNonNull(plugin.getResource("crates.yml")), java.nio.charset.StandardCharsets.UTF_8)) {
            settings.setDefaults(YamlConfiguration.loadConfiguration(defaults));
        } catch (IOException e) { plugin.getLogger().warning("Could not load crate defaults: " + e.getMessage()); }
        dataFile = new File(plugin.getDataFolder(), "crate-data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
    }
    private NamespacedKey crateKey() { return new NamespacedKey(plugin, "crate_type"); }
    private Material icon(String id) {
        return switch(id) { case "combat" -> Material.RED_SHULKER_BOX; case "elite" -> Material.PURPLE_SHULKER_BOX; default -> Material.CYAN_SHULKER_BOX; };
    }
    private ItemStack crateItem(String id, int amount) {
        ItemStack stack = new ItemStack(icon(id), amount);
        var meta = stack.getItemMeta();
        meta.setDisplayName("§r" + name(id));
        meta.setLore(List.of("§7Place to set up a crate."));
        meta.getPersistentDataContainer().set(crateKey(), org.bukkit.persistence.PersistentDataType.STRING, id);
        stack.setItemMeta(meta); return stack;
    }
    private String itemId(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        String id=stack.getItemMeta().getPersistentDataContainer().get(crateKey(), org.bukkit.persistence.PersistentDataType.STRING);
        return id != null && valid(id) ? id : null;
    }
    private static class MenuHolder implements InventoryHolder {
        final String id;
        MenuHolder(String id) { this.id=id; }
        public Inventory getInventory() { return null; }
    }
    private void menu(Player p, String id) {
        Inventory inv=Bukkit.createInventory(new MenuHolder(id),27,"§8"+name(id));
        ItemStack preview=crateItem(id,1);
        inv.setItem(11,preview);
        ItemStack key=new ItemStack(Material.TRIPWIRE_HOOK);
        var km=key.getItemMeta(); km.setDisplayName("§eOpen crate");
        km.setLore(List.of("§7Keys: §f"+keys(p.getUniqueId(),id))); key.setItemMeta(km); inv.setItem(13,key);
        ItemStack book=new ItemStack(Material.BOOK); var bm=book.getItemMeta(); bm.setDisplayName("§eReward chances"); book.setItemMeta(bm); inv.setItem(15,book);
        p.openInventory(inv);
    }
    private boolean valid(String id) { return IDS.contains(id); }
    private int keys(UUID u, String id) { return Math.max(0, data.getInt("keys."+u+"."+id)); }
    private void keys(UUID u, String id, int n) { data.set("keys."+u+"."+id, Math.max(0,n)); }
    private String loc(Block b) { return b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ(); }

    private Material modelMaterial(String id) {
        return switch (id) {
            case "combat" -> Material.CHEST;
            case "elite" -> Material.TRAPPED_CHEST;
            default -> Material.ENDER_CHEST;
        };
    }

    private Location parseLocation(String value) {
        if (value == null) return null;
        String[] parts = value.split(":");
        if (parts.length != 4) return null;
        try {
            World world = Bukkit.getWorld(UUID.fromString(parts[0]));
            if (world == null) return null;
            return new Location(world, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private void removeModel(Location blockLocation) {
        if (blockLocation == null || blockLocation.getWorld() == null) return;
        Location center = blockLocation.clone().add(0.5, 0.5, 0.5);
        for (org.bukkit.entity.Entity entity : center.getWorld().getNearbyEntities(center, 0.9, 1.1, 0.9)) {
            if (entity.getScoreboardTags().contains("breezy_crate_model")
                    || entity.getScoreboardTags().contains("breezy_crate_hitbox")) entity.remove();
        }
    }

    private void spawnModel(Location blockLocation, String id) {
        if (blockLocation == null || blockLocation.getWorld() == null || !valid(id)) return;
        removeModel(blockLocation);
        World world = blockLocation.getWorld();
        world.spawn(blockLocation.clone(), org.bukkit.entity.BlockDisplay.class, display -> {
            display.setBlock(Bukkit.createBlockData(modelMaterial(id)));
            display.setPersistent(true);
            display.setInvulnerable(true);
            display.setGravity(false);
            display.setViewRange(1.5f);
            display.addScoreboardTag("breezy_crate_model");
            display.addScoreboardTag("breezy_crate_" + id);
        });
        world.spawn(blockLocation.clone().add(0.5, 0, 0.5), org.bukkit.entity.Interaction.class, hitbox -> {
            hitbox.setInteractionWidth(1.0f);
            hitbox.setInteractionHeight(1.0f);
            hitbox.setResponsive(true);
            hitbox.setPersistent(true);
            hitbox.setInvulnerable(true);
            hitbox.setGravity(false);
            hitbox.addScoreboardTag("breezy_crate_hitbox");
            hitbox.addScoreboardTag("breezy_crate_" + id);
        });
    }

    private void rebuildModels() {
        for (String id : IDS) {
            Location location = parseLocation(data.getString("locations." + id));
            if (location == null) continue;
            Material current = location.getBlock().getType();
            if (current == icon(id) || current == modelMaterial(id)) {
                location.getBlock().setType(Material.AIR, false);
            }
            spawnModel(location, id);
        }
    }

    private String modelId(org.bukkit.entity.Entity entity) {
        for (String id : IDS) {
            if (entity.getScoreboardTags().contains("breezy_crate_" + id)) return id;
        }
        return null;
    }

    @EventHandler
    public void interactModel(org.bukkit.event.player.PlayerInteractAtEntityEvent event) {
        org.bukkit.entity.Entity clicked = event.getRightClicked();
        if (!clicked.getScoreboardTags().contains("breezy_crate_hitbox")) return;
        String id = modelId(clicked);
        if (id == null) return;
        event.setCancelled(true);
        if (event.getPlayer().isSneaking()) odds(event.getPlayer(), id);
        else menu(event.getPlayer(), id);
    }
    private String at(Block b) {
        String key = loc(b);
        for (String id : IDS) if (key.equals(data.getString("locations."+id))) return id;
        return null;
    }
    private static class LobbyHolder implements InventoryHolder {
        public Inventory getInventory() { return null; }
    }
    private void lobby(Player p) {
        Inventory inv=Bukkit.createInventory(new LobbyHolder(),27,"§8Breezy Crates");
        int[] slots={11,13,15};
        for(int i=0;i<IDS.size();i++) {
            String id=IDS.get(i);
            ItemStack item=crateItem(id,1);
            var meta=item.getItemMeta();
            meta.setLore(List.of("§7Keys: §f"+keys(p.getUniqueId(),id),"§eClick to view crate"));
            item.setItemMeta(meta); inv.setItem(slots[i],item);
        }
        p.openInventory(inv);
    }
    private static class CrateShopHolder implements InventoryHolder {
        final String id; final boolean confirm;
        CrateShopHolder(String id, boolean confirm) { this.id=id; this.confirm=confirm; }
        public Inventory getInventory() { return null; }
    }
    private static final List<String> SHOP_IDS=List.of("combat","elite","breeze");
    private static final int[] SHOP_PRICES={25,50,100};
    private static final int[] SHOP_SLOTS={11,13,15};
    public boolean shopCommand(CommandSender sender) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        openCrateShop(p); return true;
    }
    private void openCrateShop(Player p) {
        Inventory inv=Bukkit.createInventory(new CrateShopHolder("",false),27,"§8Mangcoin Crate Shop");
        ItemStack balance=new ItemStack(Material.SUNFLOWER); var bm=balance.getItemMeta();
        bm.setDisplayName("§6Your Mangcoins: §e"+plugin.mangcoinBalance(p.getUniqueId()));
        bm.setLore(List.of("§7Spend Mangcoins to buy crate keys.")); balance.setItemMeta(bm); inv.setItem(4,balance);
        for(int i=0;i<SHOP_IDS.size();i++) {
            String id=SHOP_IDS.get(i); ItemStack item=crateItem(id,1); var meta=item.getItemMeta();
            meta.setLore(List.of("§6Price: §e"+SHOP_PRICES[i]+" Mangcoins","§7Your keys: §f"+keys(p.getUniqueId(),id),"§eClick to review purchase"));
            item.setItemMeta(meta); inv.setItem(SHOP_SLOTS[i],item);
        }
        p.openInventory(inv);
    }
    private void confirmCrateKeyPurchase(Player p,String id) {
        int i=SHOP_IDS.indexOf(id); if(i<0)return;
        Inventory inv=Bukkit.createInventory(new CrateShopHolder(id,true),27,"§8Confirm "+name(id)+" Key");
        ItemStack info=crateItem(id,1); var meta=info.getItemMeta();
        meta.setLore(List.of("§7Cost: §e"+SHOP_PRICES[i]+" Mangcoins","§7Current balance: §f"+plugin.mangcoinBalance(p.getUniqueId())));
        info.setItemMeta(meta); inv.setItem(13,info);
        ItemStack yes=new ItemStack(Material.LIME_WOOL); var ym=yes.getItemMeta(); ym.setDisplayName("§aConfirm purchase"); yes.setItemMeta(ym); inv.setItem(11,yes);
        ItemStack no=new ItemStack(Material.RED_WOOL); var nm=no.getItemMeta(); nm.setDisplayName("§cCancel"); no.setItemMeta(nm); inv.setItem(15,no);
        p.openInventory(inv);
    }
    private void purchaseCrateKey(Player p,String id) {
        int i=SHOP_IDS.indexOf(id); if(i<0)return; UUID uuid=p.getUniqueId();
        int oldKeys=keys(uuid,id); if(oldKeys==Integer.MAX_VALUE){p.sendMessage("§cYou cannot hold any more keys.");return;}
        int price=SHOP_PRICES[i];
        if(plugin.mangcoinBalance(uuid)<price){p.sendMessage("§cYou need "+price+" Mangcoins.");return;}
        if(!plugin.spendMangcoins(uuid,price)){p.sendMessage("§cPurchase failed; your Mangcoins were not changed.");return;}
        keys(uuid,id,oldKeys+1);
        if(!save()){keys(uuid,id,oldKeys);plugin.creditMangcoins(uuid,price);p.sendMessage("§cPurchase failed; your Mangcoins were refunded.");return;}
        p.sendMessage("§aPurchased 1 "+name(id)+" Key for "+price+" Mangcoins!"); openCrateShop(p);
    }
    @EventHandler public void crateShopClick(InventoryClickEvent e) {
        if(!(e.getInventory().getHolder() instanceof CrateShopHolder h))return;
        e.setCancelled(true); if(!(e.getWhoClicked() instanceof Player p)||!e.isLeftClick())return;
        int slot=e.getRawSlot(); if(slot<0||slot>=e.getInventory().getSize())return;
        if(!h.confirm){for(int i=0;i<SHOP_SLOTS.length;i++)if(slot==SHOP_SLOTS[i]){confirmCrateKeyPurchase(p,SHOP_IDS.get(i));return;}}
        else if(slot==11)purchaseCrateKey(p,h.id); else if(slot==15)openCrateShop(p);
    }
    @EventHandler public void crateShopDrag(InventoryDragEvent e){if(e.getInventory().getHolder() instanceof CrateShopHolder)e.setCancelled(true);}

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
        int rows = Math.max(3, (pool.size()+6)/7 + 2);
        rows = Math.min(6, rows);
        Inventory inv = Bukkit.createInventory(new OddsHolder(), rows*9, "Crate odds: "+id);
        ItemStack border = new ItemStack(switch(id) { case "combat" -> Material.RED_STAINED_GLASS_PANE; case "elite" -> Material.PURPLE_STAINED_GLASS_PANE; default -> Material.CYAN_STAINED_GLASS_PANE; });
        var borderMeta = border.getItemMeta(); borderMeta.setDisplayName(" "); border.setItemMeta(borderMeta);
        for (int slot=0; slot<rows*9; slot++) inv.setItem(slot,border);
        for (int i=0; i<pool.size(); i++) {
            ConfigurationSection r=pool.get(i);
            ItemStack stack=item(r);
            var meta=stack.getItemMeta();
            meta.setLore(List.of("§7Chance: §f"+String.format(Locale.US,"%.2f",100.0*r.getInt("weight")/total)+"%"));
            stack.setItemMeta(meta);
            int row=i/7, col=i%7, count=Math.min(7,pool.size()-row*7);
            int offset=(7-count)/2;
            inv.setItem((row+1)*9+1+offset+col,stack);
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
        if (e.getPlayer().isSneaking()) odds(e.getPlayer(),id); else menu(e.getPlayer(),id);
    }
    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void place(org.bukkit.event.block.BlockPlaceEvent e) {
        String id=itemId(e.getItemInHand()); if (id==null) return;
        if (!e.getPlayer().hasPermission("breezycore.admin") || data.contains("locations."+id)) {
            e.setCancelled(true); e.getPlayer().sendMessage("§cNo permission or crate already placed."); return;
        }
        Location modelLocation = e.getBlockPlaced().getLocation();
        String previous = data.getString("locations." + id);
        data.set("locations." + id, loc(e.getBlockPlaced()));
        if (!save()) {
            data.set("locations." + id, previous);
            e.setCancelled(true);
            e.getPlayer().sendMessage("§cCould not save this crate location.");
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (modelLocation.getWorld() == null) return;
            modelLocation.getBlock().setType(Material.AIR, false);
            spawnModel(modelLocation, id);
        });
        e.getPlayer().sendMessage("§aCrate placed.");
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void protect(BlockBreakEvent e) {
        String id = at(e.getBlock());
        if (id == null) return;
        Player player = e.getPlayer();
        if (player.isOp() || player.hasPermission("breezycore.admin")) {
            String previous = data.getString("locations." + id);
            data.set("locations." + id, null);
            if (!save()) {
                data.set("locations." + id, previous);
                e.setCancelled(true);
                player.sendMessage("§cCould not unregister this crate; it was left protected.");
                return;
            }
            removeModel(e.getBlock().getLocation());
            player.sendMessage("§aCrate removed.");
            return;
        }
        e.setCancelled(true);
    }
    @EventHandler public void click(InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof LobbyHolder) {
            e.setCancelled(true);
            if(e.getWhoClicked() instanceof Player p) {
                int slot=e.getRawSlot();
                if(slot==11) menu(p,"combat");
                if(slot==13) menu(p,"elite");
                if(slot==15) menu(p,"breeze");
            }
            return;
        }
        if (e.getInventory().getHolder() instanceof OddsHolder) { e.setCancelled(true); return; }
        if (e.getInventory().getHolder() instanceof MenuHolder h) {
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player p) || e.getRawSlot()>=27) return;
            if (e.getRawSlot()==15) odds(p,h.id);
            if (e.getRawSlot()==13) { p.closeInventory(); open(p,h.id); }
        }
    }
    @EventHandler public void drag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof LobbyHolder || e.getInventory().getHolder() instanceof OddsHolder || e.getInventory().getHolder() instanceof MenuHolder) e.setCancelled(true); }
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (a.length == 1 && a[0].equalsIgnoreCase("testkeys") && sender instanceof Player p) {
            plugin.showSandboxTestKeys(p); return true;
        }
        if (cmd.getName().equalsIgnoreCase("crateshop")) return shopCommand(sender);
        if ((cmd.getName().equalsIgnoreCase("crates") || a.length==0) && sender instanceof Player p) { lobby(p); return true; }
        if (cmd.getName().equalsIgnoreCase("crates") || a.length==0 || a[0].equalsIgnoreCase("list")) {
            for (String id:IDS) sender.sendMessage("§6"+id+" §7- "+name(id)+(sender instanceof Player p ? " §fKeys: "+keys(p.getUniqueId(),id) : ""));
            return true;
        }
        String sub=a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("odds") || sub.equals("open")) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
            if (a.length<2 || !valid(a[1])) { sender.sendMessage("§cUse combat, elite or breeze."); return true; }
            if (sub.equals("odds")) odds(p,a[1]); else {
                // Opening requires interaction with the placed crate.
                sender.sendMessage("§eRight-click the placed crate to open it.");
            }
            return true;
        }
        if (!sender.hasPermission("breezycore.admin")) { sender.sendMessage("§cNo permission."); return true; }
        if (sub.equals("item") && a.length>=2 && valid(a[1]) && sender instanceof Player p) {
            if (p.getInventory().firstEmpty()==-1) { sender.sendMessage("§cFree an inventory slot first."); return true; }
            p.getInventory().addItem(crateItem(a[1],1)); sender.sendMessage("§aCrate item given."); return true;
        }
        if (sub.equals("reload")) { load(); sender.sendMessage("§aCrate settings reloaded."); return true; }
        if (sub.equals("give") && a.length==4 && valid(a[2])) {
            Player target=Bukkit.getPlayerExact(a[1]); int amount;
            try { amount=Integer.parseInt(a[3]); } catch (NumberFormatException ex) { amount=0; }
            if (target==null || amount<1 || amount>100000 || keys(target.getUniqueId(),a[2])>Integer.MAX_VALUE-amount) { sender.sendMessage("§cInvalid player or amount."); return true; }
            UUID u=target.getUniqueId(); keys(u,a[2],keys(u,a[2])+amount); save(); sender.sendMessage("§aKeys granted."); return true;
        }
        if ((sub.equals("place") || sub.equals("remove")) && a.length==2 && valid(a[1]) && sender instanceof Player p) {
            if (sub.equals("remove")) {
                String key = "locations." + a[1];
                String previous = data.getString(key);
                Location oldLocation = parseLocation(previous);
                data.set(key, null);
                if (!save()) {
                    data.set(key, previous);
                    sender.sendMessage("§cCould not unregister this crate.");
                    return true;
                }
                removeModel(oldLocation);
                if (oldLocation != null && (oldLocation.getBlock().getType() == icon(a[1])
                        || oldLocation.getBlock().getType() == modelMaterial(a[1]))) {
                    oldLocation.getBlock().setType(Material.AIR, false);
                }
                sender.sendMessage("§aCrate unregistered.");
                return true;
            }
            Block b=p.getTargetBlockExact(6);
            if (b==null || b.getType().isAir()) { sender.sendMessage("§cLook at a block within 6 blocks."); return true; }
            String existing=at(b);
            if (existing!=null && !existing.equals(a[1])) { sender.sendMessage("§cBlock already registered."); return true; }
            String key = "locations." + a[1];
            String previous = data.getString(key);
            Location previousLocation = parseLocation(previous);
            Location newLocation = b.getLocation();
            data.set(key, loc(b));
            if (!save()) {
                data.set(key, previous);
                sender.sendMessage("§cCould not save this crate location.");
                return true;
            }
            removeModel(previousLocation);
            newLocation.getBlock().setType(Material.AIR, false);
            spawnModel(newLocation, a[1]);
            sender.sendMessage("§a3D crate registered.");
            return true;
        }
        sender.sendMessage("§e/crate list | item <id> | odds <id> | place <id> | remove <id> | give <player> <id> <amount> | reload");
        return true;
    }
}
