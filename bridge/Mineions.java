package world.mineions;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

public final class Mineions extends JavaPlugin implements Listener {
    private static final List<String> NAMES = List.of("Alder","Willow");
    private static final Set<String> FOOD = Set.of("BREAD","APPLE","COOKED_BEEF","COOKED_CHICKEN",
        "BAKED_POTATO","CARROT","COOKED_PORKCHOP","COOKED_MUTTON","COOKED_COD","COOKED_SALMON");
    private static final Pattern ADDRESS = Pattern.compile("(?i)^@?(alder|willow)[,: ]+(.+)$");
    private final Map<String,String> tasks = new HashMap<>();
    private final Map<String,Long> alerts = new HashMap<>();
    private final Map<String,Pending> waiting = new HashMap<>();
    private record Pending(String id, long time, UUID player,boolean autonomous) {}
    private final Map<String,String> lastState=new HashMap<>(), notes=new HashMap<>();
    private final Map<String,Long> nextTurn=new HashMap<>();
    private final Map<String,Integer> turns=new HashMap<>();
    private void think(String n,Player p){
        Work w=workers.get(n);
        if(w==null || waiting.containsKey(n) || turns.getOrDefault(n,0)>=8 ||
           System.currentTimeMillis()<nextTurn.getOrDefault(n,0L)) return;
        String state=w.snapshot()+":"+p.getFoodLevel()+":"+(int)p.getHealth();
        if(state.equals(lastState.get(n)))return;
        lastState.put(n,state);
        turns.merge(n,1,Integer::sum);
        nextTurn.put(n,System.currentTimeMillis()+20000);
        ask(n,"",null);
    }
    private final Map<String,Work> workers=new HashMap<>();
    private boolean lab;
    private Location camp;
    boolean camp(org.bukkit.block.Block b){
        return camp!=null && b.getWorld()==camp.getWorld() && Math.abs(camp.getBlockX()-b.getX())<=3 &&
            Math.abs(camp.getBlockZ()-b.getZ())<=3 && Math.abs(camp.getBlockY()-b.getY())<=4;
    }
    private UUID owner;
    private final Set<String> placed=new HashSet<>();
    boolean placed(org.bukkit.block.Block b){return placed.contains(coords(b.getLocation()));}
    @EventHandler(ignoreCancelled=true,priority=EventPriority.MONITOR)
    public void placedBlock(org.bukkit.event.block.BlockPlaceEvent event){
        if(placed.add(coords(event.getBlock().getLocation()))){
            getConfig().set("placed",new ArrayList<>(placed));
            saveConfig();
        }
    }
    void job(String n,String task){
        Work w=workers.remove(n);
        if(w!=null) w.release();
        tasks.put(n,task);turns.remove(n);lastState.remove(n);nextTurn.remove(n);
    }
    static void equip(Player p,int i){
        var inv=p.getInventory();
        if(i<9)inv.setHeldItemSlot(i);
        else {
            ItemStack selected=inv.getItemInMainHand();
            inv.setItemInMainHand(inv.getItem(i));
            inv.setItem(i,selected);
        }
    }
    private Path queue;

    public void onEnable() {
        lab=getConfig().getBoolean("lab");
        var xyz=getConfig().getIntegerList("camp");
        if(xyz.size()==3)camp=new Location(Bukkit.getWorlds().get(0),xyz.get(0),xyz.get(1),xyz.get(2));
        placed.addAll(getConfig().getStringList("placed"));
        owner = UUID.fromString(getConfig().getString("owner","00000000-0000-0000-0000-000000000000"));
        queue = getDataFolder().toPath().resolve("queue");
        queue.toFile().mkdirs();
        Bukkit.getPluginManager().registerEvents(this,this);
        Bukkit.getScheduler().runTaskTimer(this,this::pulse,10,5);
    }
    private Player bot(String name) {
        Player p = Bukkit.getPlayerExact("NPC_"+name);
        return p != null && !p.isOp() && p.getGameMode()==GameMode.SURVIVAL && !p.isDead() ? p : null;
    }
    private String coords(Location l) {
        return l.getWorld().getName()+" "+l.getBlockX()+" "+l.getBlockY()+" "+l.getBlockZ();
    }
    void say(String name,String message) {
        String text = "["+name+"] "+message.replaceAll("[\\p{Cntrl}§]"," ");
        Bukkit.getOnlinePlayers().forEach(p -> p.sendMessage(text));
        getLogger().info(text);
    }
    @EventHandler(ignoreCancelled=true,priority=EventPriority.MONITOR)
    public void chat(AsyncPlayerChatEvent event) {
        if (!event.getPlayer().getUniqueId().equals(owner)) return;
        Matcher m = ADDRESS.matcher(event.getMessage());
        if (m.matches()) {
            String name = m.group(1).equalsIgnoreCase("alder") ? "Alder":"Willow";
            String prompt = m.group(2);
            Bukkit.getScheduler().runTask(this,()->ask(name,prompt,event.getPlayer()));
        }
    }
    @EventHandler
    public void joined(PlayerJoinEvent event) {
        Player p=event.getPlayer();
        if(!owner.equals(p.getUniqueId()) || !getConfig().getBoolean("firstJoin")) return;
        Bukkit.getScheduler().runTaskLater(this,()->{
            if(!p.isOnline() || p.getWorld().getEnvironment()!=World.Environment.NORMAL) return;
            getConfig().set("firstJoin",false);
            saveConfig();
            spawn(p,p);
            p.sendMessage("Try: Alder, follow me  |  Willow, stand guard  |  /mineions status");
        },60);
    }
    @EventHandler(ignoreCancelled=true)
    public void pickup(EntityPickupItemEvent event) {
        if(!(event.getEntity() instanceof Player p)) return;
        for(String n:NAMES) if(p.getName().equals("NPC_"+n)) {
            var item=event.getItem();
            String type=item.getItemStack().getType().name();
            boolean work="mine".equals(tasks.getOrDefault(n,"mine"));
            if(item.getOwner()!=null || (!FOOD.contains(type) &&
                !(work && (type.endsWith("_LOG") || type.equals("COBBLESTONE") || type.equals("COAL"))) &&
                !(type.endsWith("_LOG") && "gather".equals(tasks.get(n))))) event.setCancelled(true);
        }
    }
    @EventHandler
    public void death(PlayerDeathEvent event) {
        Player p = event.getEntity();
        for (String name:NAMES) if (p.getName().equals("NPC_"+name)) {
            String at = coords(p.getLocation());
            getConfig().set("lastDeath."+name,at);
            saveConfig();
            job(name,"stay");
            waiting.remove(name);
            String other = name.equals("Alder") ? "Willow":"Alder";
            say(bot(other)==null ? "Mineions" : other, name+" fell at "+at+". Death location saved.");
        }
    }
    public boolean onCommand(CommandSender s, Command c,String label,String[] a) {
        if (!(s instanceof ConsoleCommandSender || s instanceof RemoteConsoleCommandSender ||
              (s instanceof Player p && owner.equals(p.getUniqueId())))) return true;
        if (a.length==0) return false;
        if (a[0].equalsIgnoreCase("stop")) {
            waiting.clear();
            NAMES.forEach(n -> job(n,"stay"));
            s.sendMessage("Both companions holding position.");
            return true;
        }
        if (a[0].equalsIgnoreCase("mine")) {
            waiting.clear();
            NAMES.forEach(n -> job(n,"mine"));
            s.sendMessage("Starting a new mining shift.");
            return true;
        }
        if (a[0].equalsIgnoreCase("summon")) {
            Player p=Bukkit.getPlayer(owner);
            if (p==null || p.getWorld().getEnvironment()!=World.Environment.NORMAL) {
                s.sendMessage("Owner must be online in the Overworld."); return true;
            }
            spawn(p,s);
            return true;
        }
        for (String n:NAMES) {
            Player p=bot(n);
            if (a[0].equalsIgnoreCase("status")) {
                s.sendMessage(n+" "+(p==null?"offline":coords(p.getLocation())+" hp="+p.getHealth()+
                    " food="+p.getFoodLevel()+" "+tasks.getOrDefault(n,"mine"))+
                    (workers.containsKey(n)?" "+workers.get(n).status():"")+" last death="+getConfig().getString("lastDeath."+n,"none"));
            } else if (a[0].equalsIgnoreCase(n) && a.length>1) {
                ask(n,String.join(" ",Arrays.copyOfRange(a,1,a.length)),s);
                return true;
            }
        }
        return a[0].equalsIgnoreCase("status");
    }
    private boolean safe(Location l) {
        return Work.safe(l.getBlock());
    }
    private void spawn(Player ownerPlayer,CommandSender s) {
        List<Location> spots=new ArrayList<>();
        for(int r=2;r<=5;r++) for(int x=-r;x<=r;x++) for(int z=-r;z<=r;z++) {
            if(Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            for(int y:new int[]{0,1,-1}) {
                Location l=ownerPlayer.getLocation().getBlock().getLocation().add(x+.5,y,z+.5);
                if(safe(l) && l.getWorld().getNearbyEntities(l,1,2,1).isEmpty()
                   && spots.stream().noneMatch(t->t.distanceSquared(l)<4)) spots.add(l);
            }
        }
        for(String name:NAMES) {
            if(Bukkit.getPlayerExact("NPC_"+name)!=null) continue;
            if(spots.isEmpty()){s.sendMessage("Need clear ground nearby.");break;}
            Location l=spots.remove(0);
            String line="fp spawn "+name+" minecraft:overworld "+l.getX()+" "+l.getY()+" "+l.getZ();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),line);
            s.sendMessage("Requested "+name+" at "+coords(l));
        }
    }
    private List<Enemy> threats(Player p) {
        return p.getNearbyEntities(12,6,12).stream().filter(Enemy.class::isInstance)
            .map(Enemy.class::cast).filter(p::hasLineOfSight)
            .sorted(Comparator.comparingDouble(m->m.getLocation().distanceSquared(p.getLocation()))).toList();
    }
    private void ask(String n,String prompt,CommandSender sender) {
        Player p=bot(n);
        if(sender!=null && waiting.containsKey(n) && waiting.get(n).autonomous())waiting.remove(n);
        if(p==null || waiting.containsKey(n)) {if(sender!=null)sender.sendMessage(n+" is offline or busy.");return;}
        if(prompt.length()>220){sender.sendMessage("Use 220 characters or fewer.");return;}
        var q=new JsonObject();
        q.addProperty("name",n);
        q.addProperty("message",prompt);
        q.addProperty("autonomous",sender==null);
        q.addProperty("dayTick",p.getWorld().getTime());
        JsonObject inventory=new JsonObject(), terrain=new JsonObject();
        for(ItemStack stack:p.getInventory().getStorageContents()) if(stack!=null)
            inventory.addProperty(stack.getType().name(),stack.getAmount()+
                (inventory.has(stack.getType().name())?inventory.get(stack.getType().name()).getAsInt():0));
        q.add("inventory",inventory);
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)for(int y=-1;y<=3;y++){
            var b=p.getLocation().getBlock().getRelative(x,y,z);
            String type=b.getType().name();
            if(type.equals("STONE") || type.endsWith("_LOG") || type.endsWith("_ORE") ||
                Set.of("WATER","LAVA","CRAFTING_TABLE","FIRE","MAGMA_BLOCK").contains(type)){
                if(!terrain.has(type))terrain.addProperty(type,coords(b.getLocation()));
            }
        }
        q.add("nearbySamplesNotNecessarilyReachable",terrain);
        for(String other:NAMES)if(notes.containsKey(other)) q.addProperty(other+"LastReport",notes.get(other));
        if(Bukkit.getPlayer(owner)!=null)q.addProperty("ownerPosition",coords(Bukkit.getPlayer(owner).getLocation()));
        q.addProperty("health",p.getHealth());
        q.addProperty("food",p.getFoodLevel());
        q.addProperty("position",coords(p.getLocation()));
        if(workers.containsKey(n))q.addProperty("progress",workers.get(n).status());
        q.addProperty("job",tasks.getOrDefault(n,"mine"));
        q.addProperty("nearbyThreats",threats(p).size());
        q.addProperty("lastDeath",getConfig().getString("lastDeath."+n,"none"));
        for(String other:NAMES) if(bot(other)!=null) q.addProperty(other,coords(bot(other).getLocation()));
        String id=UUID.randomUUID().toString();
        try {
            Path tmp=queue.resolve(id+".writing");
            Files.writeString(tmp,q.toString());
            Files.move(tmp,queue.resolve(id+".ask"),StandardCopyOption.ATOMIC_MOVE);
            waiting.put(n,new Pending(id,System.currentTimeMillis(),p.getUniqueId(),sender==null));
            if(sender!=null)sender.sendMessage(n+" is thinking...");
        } catch(Exception e) {getLogger().warning(e.toString());}
    }
    private void receive(String n,Player p) {
        Pending pend=waiting.get(n);
        if(pend==null) return;
        if(System.currentTimeMillis()-pend.time()>100000 || p==null || !pend.player().equals(p.getUniqueId())) {
            waiting.remove(n);return;
        }
        Path path=queue.resolve(pend.id()+".reply");
        if(!Files.isRegularFile(path)) return;
        waiting.remove(n);
        try {
            var q=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            Files.delete(path);
            String action=q.get("action").getAsString(), message=q.get("say").getAsString();
            if(pend.autonomous()){
                if(!lab && Bukkit.getPlayer(owner)==null)return;
                Work worker=workers.get(n);
                if(worker==null)return;
                worker.decision(action);
                getLogger().info("Opus "+n+" chose "+action);
            }else if(Set.of("stay","guard","follow","gather","mine").contains(action)) job(n,action);
            if(message.isBlank())return;
            notes.put(n,message);
            if(message.length()<=150) say(n,message);
        } catch(Exception e){getLogger().warning(e.toString());}
    }
    private void pulse() {
        for(String n:NAMES) {
            Player p=bot(n);
            receive(n,p);
            if(p!=null) {
                if (!p.isSleepingIgnored()) p.setSleepingIgnored(true);
                act(n,p);
            }
        }
    }
    private void walk(Player p,Location to,double stop) {
        Location here=p.getLocation();
        if(here.getWorld()!=to.getWorld() || here.distanceSquared(to)>24*24) return;
        Vector d=to.toVector().subtract(here.toVector()).setY(0);
        if(d.lengthSquared()<=stop*stop || !p.isOnGround()) return;
        d.normalize();
        for(double turn:new double[]{0,.55,-.55}) {
            Vector step=d.clone().rotateAroundY(turn);
            if(!Work.safe(here.clone().add(step.clone().multiply(.5)).getBlock()) ||
               !safe(here.clone().add(step.clone().multiply(1.15)))) continue;
            p.setRotation(here.setDirection(step).getYaw(),0);
            p.setVelocity(step.multiply(.34));
            return;
        }
    }
    private void act(String n,Player p) {
        var danger=threats(p);
        String job=tasks.getOrDefault(n,"mine");
        if(!danger.isEmpty()) {
            Enemy m=danger.get(0);
            if(System.currentTimeMillis()-alerts.getOrDefault(n,0L)>30000) {
                alerts.put(n,System.currentTimeMillis());
                say(n,m.getType()+" near "+coords(p.getLocation())+"!");
            }
            if(m.getLocation().distanceSquared(p.getLocation())<81) {
                Location here=p.getLocation();
                if(m instanceof Mob mob && p.equals(mob.getTarget()) && !(m instanceof Creeper)
                    && here.distanceSquared(m.getLocation())<7 && p.getAttackCooldown()>.93){
                    p.swingMainHand();
                    p.attack(mob);
                }
                walk(p,here.clone().add(here.toVector().subtract(m.getLocation().toVector())),0);
                return;
            }
        }
        if(p.hasActiveItem()) return;
        if(p.getFoodLevel()<=16 || (p.getHealth()<18 && p.getFoodLevel()<20)) {
            for(int i=0;i<36;i++){
                ItemStack item=p.getInventory().getItem(i);
                if(item!=null && FOOD.contains(item.getType().name())) {
                    equip(p,i);
                    p.startUsingItem(EquipmentSlot.HAND);
                    return;
                }
            }
        }
        Player leader=Bukkit.getPlayer(owner);
        if(job.equals("mine") && (lab || leader!=null) && danger.isEmpty()){
            workers.computeIfAbsent(n,k->new Work(this,k)).work(p);
            think(n,p);
        }
        if(job.equals("follow") && leader!=null) walk(p,leader.getLocation(),2.3);
        if(job.equals("gather")) p.getNearbyEntities(8,3,8).stream()
            .filter(Item.class::isInstance).map(Item.class::cast)
            .filter(i->i.getOwner()==null && (FOOD.contains(i.getItemStack().getType().name()) ||
                 i.getItemStack().getType().name().endsWith("_LOG")))
            .min(Comparator.comparingDouble(i->i.getLocation().distanceSquared(p.getLocation())))
            .ifPresent(i->walk(p,i.getLocation(),.6));
    }
}
