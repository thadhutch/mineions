package world.mineions;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.block.Block;
import org.bukkit.inventory.*;

/** Capture only public survival state on the server thread. Write off-thread. */
final class Telemetry implements Listener {
    private final Mineions plugin;
    private final AtomicBoolean writing=new AtomicBoolean();
    private final Path file;
    private final Gson json=new Gson();
    private long nextWarning;
    Telemetry(Mineions plugin){
        this.plugin=plugin;
        Bukkit.getPluginManager().registerEvents(this,plugin);
        file=plugin.getDataFolder().toPath().resolve("dashboard.json");
    }
    private JsonObject point(Location l){
        var p=new JsonObject();
        p.addProperty("x",l.getBlockX());p.addProperty("y",l.getBlockY());p.addProperty("z",l.getBlockZ());
        p.addProperty("world",l.getWorld().getName());
        return p;
    }
    private final Set<Integer> swung=new HashSet<>();
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void animation(org.bukkit.event.player.PlayerAnimationEvent e){swung.add(e.getPlayer().getEntityId());}
    private final Map<Block,Long> changes=new LinkedHashMap<>();
    private void changed(Block b){
        if(b.getWorld()!=Bukkit.getWorlds().getFirst())return;
        changes.put(b,System.currentTimeMillis());
        if(changes.size()>384)changes.remove(changes.keySet().iterator().next());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void broken(BlockBreakEvent e){swung.add(e.getPlayer().getEntityId());changed(e.getBlock());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void placed(BlockPlaceEvent e){changed(e.getBlock());}

    private JsonArray edits(){
        JsonArray out=new JsonArray();
        changes.values().removeIf(time->System.currentTimeMillis()-time>360000);
        for(Block b:changes.keySet()){
            if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4))continue;
            JsonArray cell=new JsonArray();
            cell.add(b.getX());cell.add(b.getY());cell.add(b.getZ());cell.add(b.getType().name());
            out.add(cell);
        }
        return out;
    }
    private JsonArray actors(World w){
        // Sample loaded mobs around players only. Don't publish entity UUIDs, names or NBT.
        JsonArray out=new JsonArray();
        Set<Integer> seen=new HashSet<>();
        for(Player p:w.getPlayers()){
            if(p.isDead() || p.getGameMode()==GameMode.SPECTATOR)continue;
            String label=p.equals(plugin.leader())?"You":p.equals(plugin.bot("Alder"))?"Alder":
                p.equals(plugin.bot("Willow"))?"Willow":"Player";
            out.add(actor(p,label));
        }
        for(Player p:w.getPlayers()){
            if(out.size()>=160)break;
            for(Entity e:p.getNearbyEntities(48,48,48)){
                if(!(e instanceof Mob mob)||mob.isDead()||!seen.add(e.getEntityId()))continue;
                out.add(actor(mob,null));
                if(out.size()>=160)break;
            }
        }
        return out;
    }
    private JsonElement slot(ItemStack item){
        if(item==null || item.isEmpty())return JsonNull.INSTANCE;
        JsonObject slot=new JsonObject();
        slot.addProperty("id",item.getType().name());
        slot.addProperty("count",item.getAmount());
        int max=item.getType().getMaxDurability();
        if(max>0 && item.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable d && d.hasDamage())
            slot.addProperty("remaining",Math.max(0,1.0-d.getDamage()/(double)max));
        return slot;
    }
    private void survivalHud(Player player,JsonObject a){
        var inv=player.getInventory();
        JsonArray slots=new JsonArray();
        for(int i=0;i<9;i++)slots.add(slot(inv.getItem(i)));
        a.add("hotbar",slots);
        a.addProperty("selectedSlot",inv.getHeldItemSlot());
        a.add("offhand",slot(inv.getItemInOffHand()));
        a.addProperty("food",player.getFoodLevel());
        a.addProperty("xp",player.getExp());
        a.addProperty("level",player.getLevel());
        var armor=player.getAttribute(org.bukkit.attribute.Attribute.ARMOR);
        a.addProperty("armor",armor==null?0:Math.floor(armor.getValue()));
        if(player.getRemainingAir()<player.getMaximumAir())
            a.addProperty("air",Math.max(0,player.getRemainingAir())/(double)Math.max(1,player.getMaximumAir()));
        a.addProperty("light",player.getEyeLocation().getBlock().getLightLevel());
    }
    private JsonObject actor(LivingEntity e,String label){
        Location l=e.getLocation();
        JsonObject a=new JsonObject();
        a.addProperty("id",e.getEntityId());
        a.addProperty("type",e.getType().name());
        if(label!=null)a.addProperty("label",label);
        a.addProperty("kind",e instanceof Player?"player":e instanceof Enemy?"hostile":
            e instanceof Villager || e instanceof WanderingTrader?"villager":"wildlife");
        a.addProperty("x",Math.round(l.getX()*100)/100.0);
        a.addProperty("y",Math.round(l.getY()*100)/100.0);
        a.addProperty("z",Math.round(l.getZ()*100)/100.0);
        a.addProperty("yaw",Math.round(l.getYaw()));
        a.addProperty("pitch",Math.round(l.getPitch()));
        a.addProperty("eyeHeight",Math.round(e.getEyeHeight()*100)/100.0);
        a.addProperty("health",Math.round(e.getHealth()*10)/10.0);
        if(e instanceof Ageable animal && !animal.isAdult())a.addProperty("small",true);
        if(e.getFireTicks()>0)a.addProperty("burning",true);
        if(e instanceof Player player){
            a.addProperty("held",player.getInventory().getItemInMainHand().getType().name());
            a.addProperty("swing",swung.contains(player.getEntityId()));
            if("You".equals(label)||"Willow".equals(label)||"Alder".equals(label))survivalHud(player,a);
        }
        return a;
    }
    private JsonObject snapshot(){
        World w=Bukkit.getWorlds().getFirst();
        JsonObject state=new JsonObject();
        state.addProperty("at",System.currentTimeMillis());
        state.addProperty("day",w.getFullTime()/24000+1);
        state.addProperty("ticks",w.getTime());
        state.addProperty("weather",w.isThundering()?"Thunder":w.hasStorm()?"Rain":"Clear");
        state.addProperty("world",w.getName());
        if(plugin.home()!=null)state.add("home",point(plugin.home()));
        var camp=plugin.getConfig().getIntegerList("camp");
        if(camp.size()==3)state.add("camp",point(new Location(w,camp.get(0),camp.get(1),camp.get(2))));
        Player owner=plugin.leader();
        if(owner!=null)state.add("player",point(owner.getLocation()));
        JsonObject bots=new JsonObject();
        for(String n:List.of("Alder","Willow")){
            Player p=plugin.bot(n);
            JsonObject entry=plugin.dashboard(n);
            entry.addProperty("online",p!=null);
            entry.addProperty("death",plugin.getConfig().getString("lastDeath."+n,""));
            Location saved=plugin.getConfig().getLocation("logout."+n);
            if(saved!=null && saved.isWorldLoaded())entry.add("pos",point(saved));
            if(p!=null){
                entry.add("pos",point(p.getLocation()));
                entry.addProperty("health",p.getHealth());
                entry.addProperty("food",p.getFoodLevel());
                var inv=p.getInventory();
                var items=new TreeMap<String,Integer>();
                for(ItemStack i:inv.getStorageContents())if(i!=null&&!i.isEmpty())
                    items.merge(i.getType().name(),i.getAmount(),Integer::sum);
                entry.add("inventory",json.toJsonTree(items));
                JsonObject equipment=new JsonObject();
                for(EquipmentSlot slot:List.of(EquipmentSlot.HAND,EquipmentSlot.OFF_HAND,EquipmentSlot.HEAD,
                    EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)){
                    ItemStack item=inv.getItem(slot);
                    if(item!=null&&!item.isEmpty())equipment.addProperty(slot.name(),item.getType().name());
                }
                entry.add("equipment",equipment);
            }
            bots.add(n,entry);
        }
        state.add("actors",actors(w));swung.clear();
        state.add("edits",edits());
        state.add("bots",bots);
        return state;
    }
    void tick(){
        if(writing.get())return;
        JsonObject state=snapshot();
        writing.set(true);
        Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
            try{
                Path tmp=file.resolveSibling("dashboard.tmp");
                Files.writeString(tmp,json.toJson(state));
                Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }catch(Exception e){
                if(System.currentTimeMillis()>nextWarning){
                    plugin.getLogger().warning("Dashboard snapshot failed: "+e);
                    nextWarning=System.currentTimeMillis()+60000;
                }
            }finally{writing.set(false);}
        });
    }
}
