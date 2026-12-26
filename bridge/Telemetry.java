package world.mineions;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;

/** Capture only public survival state on the server thread. Write off-thread. */
final class Telemetry {
    private final Mineions plugin;
    private final AtomicBoolean writing=new AtomicBoolean();
    private final Path file;
    private final Gson json=new Gson();
    private long nextWarning;
    Telemetry(Mineions plugin){
        this.plugin=plugin;
        file=plugin.getDataFolder().toPath().resolve("dashboard.json");
    }
    private JsonObject point(Location l){
        var p=new JsonObject();
        p.addProperty("x",l.getBlockX());p.addProperty("y",l.getBlockY());p.addProperty("z",l.getBlockZ());
        p.addProperty("world",l.getWorld().getName());
        return p;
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
