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
    private record Pending(String id, long time, UUID player) {}
    private UUID owner;
    private Path queue;

    public void onEnable() {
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
    private void say(String name,String message) {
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
            if(item.getOwner()!=null || (!FOOD.contains(type) &&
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
            tasks.remove(name);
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
            NAMES.forEach(n -> tasks.put(n,"stay"));
            s.sendMessage("Both companions holding position.");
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
                    " food="+p.getFoodLevel()+" "+tasks.getOrDefault(n,"guard"))+
                    " last death="+getConfig().getString("lastDeath."+n,"none"));
            } else if (a[0].equalsIgnoreCase(n) && a.length>1) {
                ask(n,String.join(" ",Arrays.copyOfRange(a,1,a.length)),s);
                return true;
            }
        }
        return a[0].equalsIgnoreCase("status");
    }
    private boolean safe(Location l) {
        var feet=l.getBlock();
        var floor=feet.getRelative(0,-1,0);
        return feet.getType().isAir() && feet.getRelative(0,1,0).getType().isAir()
            && floor.getType().isSolid() && floor.getType().isOccluding()
            && !Set.of(Material.MAGMA_BLOCK,Material.CACTUS,Material.CAMPFIRE).contains(floor.getType());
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
        if(p==null || waiting.containsKey(n)) {sender.sendMessage(n+" is offline or busy.");return;}
        if(prompt.length()>220){sender.sendMessage("Use 220 characters or fewer.");return;}
        var q=new JsonObject();
        q.addProperty("name",n);
        q.addProperty("message",prompt);
        q.addProperty("health",p.getHealth());
        q.addProperty("food",p.getFoodLevel());
        q.addProperty("position",coords(p.getLocation()));
        q.addProperty("job",tasks.getOrDefault(n,"guard"));
        q.addProperty("nearbyThreats",threats(p).size());
        q.addProperty("lastDeath",getConfig().getString("lastDeath."+n,"none"));
        for(String other:NAMES) if(bot(other)!=null) q.addProperty(other,coords(bot(other).getLocation()));
        String id=UUID.randomUUID().toString();
        try {
            Path tmp=queue.resolve(id+".writing");
            Files.writeString(tmp,q.toString());
            Files.move(tmp,queue.resolve(id+".ask"),StandardCopyOption.ATOMIC_MOVE);
            waiting.put(n,new Pending(id,System.currentTimeMillis(),p.getUniqueId()));
            sender.sendMessage(n+" is thinking...");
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
            if(Set.of("stay","guard","follow","gather").contains(action)) tasks.put(n,action);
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
            if(!safe(here.clone().add(step.clone().multiply(.5))) ||
               !safe(here.clone().add(step.clone().multiply(1.15)))) continue;
            p.setRotation(here.setDirection(step).getYaw(),0);
            p.setVelocity(step.multiply(.34));
            return;
        }
    }
    private void act(String n,Player p) {
        var danger=threats(p);
        String job=tasks.getOrDefault(n,"guard");
        if(!danger.isEmpty()) {
            Enemy m=danger.get(0);
            if(System.currentTimeMillis()-alerts.getOrDefault(n,0L)>30000) {
                alerts.put(n,System.currentTimeMillis());
                say(n,m.getType()+" near "+coords(p.getLocation())+"!");
            }
            if(m.getLocation().distanceSquared(p.getLocation())<81) {
                Location here=p.getLocation();
                walk(p,here.clone().add(here.toVector().subtract(m.getLocation().toVector())),0);
                return;
            }
        }
        if(p.hasActiveItem()) return;
        if(p.getFoodLevel()<=16 || (p.getHealth()<18 && p.getFoodLevel()<20)) {
            for(int i=0;i<9;i++){
                ItemStack item=p.getInventory().getItem(i);
                if(item!=null && FOOD.contains(item.getType().name())) {
                    p.getInventory().setHeldItemSlot(i);
                    p.startUsingItem(EquipmentSlot.HAND);
                    return;
                }
            }
        }
        Player leader=Bukkit.getPlayer(owner);
        if(job.equals("follow") && leader!=null) walk(p,leader.getLocation(),2.3);
        if(job.equals("gather")) p.getNearbyEntities(8,3,8).stream()
            .filter(Item.class::isInstance).map(Item.class::cast)
            .filter(i->i.getOwner()==null && (FOOD.contains(i.getItemStack().getType().name()) ||
                 i.getItemStack().getType().name().endsWith("_LOG")))
            .min(Comparator.comparingDouble(i->i.getLocation().distanceSquared(p.getLocation())))
            .ifPresent(i->walk(p,i.getLocation(),.6));
    }
}
