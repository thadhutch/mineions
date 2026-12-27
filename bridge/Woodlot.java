package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import static org.bukkit.Material.*;

final class Woodlot {
    private final Mineions plugin;
    private static final Set<Material> SEEDS=EnumSet.of(OAK_SAPLING,BIRCH_SAPLING,SPRUCE_SAPLING,ACACIA_SAPLING,CHERRY_SAPLING,JUNGLE_SAPLING);
    private final Map<String,Integer> limit=new HashMap<>();
    Woodlot(Mineions plugin){this.plugin=plugin;}
    private boolean site(Block b,Material type){
        if(!b.getType().isAir()||!b.canPlace(type.createBlockData())||b.getLightFromSky()<12||
            plugin.camp(b)||plugin.placed(b)||plugin.placed(b.getRelative(0,-1,0)))return false;
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<=5;y++){
            Block c=b.getRelative(x,y,z);
            if(plugin.reserved(c)||plugin.placed(c)||!c.isPassable()||Tag.SAPLINGS.isTagged(c.getType()))return false;
        }
        return true;
    }
    void tick(String name,Player p,Work w){
        int logs=0;
        Material seed=null;
        for(var i:p.getInventory().getStorageContents())if(i!=null&&!i.hasItemMeta()){
            if(Tag.LOGS.isTagged(i.getType()))logs+=i.getAmount();
            if(SEEDS.contains(i.getType()))seed=i.getType();
        }
        if(w.felling()){w.gatherWood(p);return;}
        if(seed!=null){
            Block feet=p.getLocation().getBlock();
            for(int r=1;r<=3;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
                if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
                for(int y=-1;y<=1;y++){
                    Block b=feet.getRelative(x,y,z);
                    if(!site(b,seed)||!plugin.placeOwned(p,b,seed))continue;
                    var cfg=plugin.getConfig();
                    List<Object> records=new ArrayList<>(cfg.getList("homestead.trees",List.of()));
                    if(records.size()>=128)records.removeFirst();
                    records.add(b.getLocation());cfg.set("homestead.trees",records);plugin.saveConfig();
                    limit.remove(name);
                    plugin.complete(name,"Planted "+seed+" with "+logs+" logs in my pack.");return;
                }
            }
        }
        for(var e:p.getNearbyEntities(10,5,10))if(e instanceof Item item&&item.getOwner()==null&&
                SEEDS.contains(item.getItemStack().getType())&&Work.safe(e.getLocation().getBlock())&&
                w.approach(p,e.getLocation().getBlock(),.7)){
            plugin.progress(name,"Collecting a sapling");return;
        }
        if(logs>=12 || !w.gatherWood(p)){
            int now=Bukkit.getCurrentTick();
            if(now<limit.computeIfAbsent(name,k->now+300)){plugin.progress(name,"Waiting for sapling drops");return;}
            limit.remove(name);plugin.finish(name,"No reachable planting site or sapling. Carrying "+logs+" logs.");return;
        }
        plugin.progress(name,"Harvesting timber, "+logs+" logs");
    }
}
