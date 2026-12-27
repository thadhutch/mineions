package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityEnterLoveModeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.*;
import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/** Grow cane by division and feed pairs of adult cattle near the home marker. */
final class StarterFarm {
    private static final String WHEAT_TOTAL="homestead.wheatHarvests", CANE_TOTAL="homestead.caneHarvests";
    FarmGrowth growth(){
        var config=plugin.getConfig();
        return new FarmGrowth(config.getInt(WHEAT_TOTAL),config.getInt(CANE_TOTAL));
    }
    void harvested(Material crop){
        String key=crop==WHEAT?WHEAT_TOTAL:CANE_TOTAL;
        var config=plugin.getConfig();
        config.set(key,config.getInt(key)+1);
        plugin.saveConfig();
    }
    private final Mineions plugin;
    private final Map<String,Integer> nextShift=new HashMap<>();
    private final Map<String,Integer> nextSurvey=new HashMap<>();
    private final Map<Block,Integer> blocked=new HashMap<>();
    private final Map<String,Block> destinations=new HashMap<>();
    StarterFarm(Mineions plugin){this.plugin=plugin;}

    boolean due(String name,Player p){
        if(!Progression.armored(p) || !plugin.getConfig().getBoolean("starterFarm",true)
            || Bukkit.getCurrentTick()<nextShift.getOrDefault(name,0))return false;
        if(plugin.current(plugin.partner(name)).equals(name.equals("Alder")?"woodlot":"farm"))return false;
        Location home=plugin.home();
        if(home==null||!home.isWorldLoaded()||home.getWorld()!=p.getWorld()||
            home.distanceSquared(p.getLocation())>20*20||p.getLocation().getBlock().getLightFromSky()<12)return false;
        nextShift.put(name,Bukkit.getCurrentTick()+6000);
        return true;
    }
    record Row(int roots,Block cutting,Block site){}
    private boolean clear(Block b){
        return !plugin.placed(b)&&!plugin.camp(b)&&!plugin.reserved(b)&&b.getWorld().getWorldBorder().isInside(b.getLocation());
    }
    Row survey(Location home,Player p){
        blocked.values().removeIf(t->t<=Bukkit.getCurrentTick());
        Block origin=home.getBlock(),cut=null,site=null;
        int roots=0;
        double dc=Double.MAX_VALUE,ds=Double.MAX_VALUE;
        for(int x=-14;x<=14;x++)for(int z=-14;z<=14;z++){
            Block col=origin.getRelative(x,0,z);
            if(!col.getWorld().isChunkLoaded(col.getX()>>4,col.getZ()>>4))continue;
            for(int y=-4;y<=4;y++){
                Block b=col.getRelative(0,y,0);
                if(b.getType()==SUGAR_CANE){
                    if(b.getRelative(DOWN).getType()==SUGAR_CANE||!clear(b))continue;
                    roots++;
                    Block top=b.getRelative(UP);
                    if(top.getType()!=SUGAR_CANE||!clear(top))continue;
                    while(top.getRelative(UP).getType()==SUGAR_CANE)top=top.getRelative(UP);
                    double d=top.getLocation().distanceSquared(p.getLocation());
                    if(d<dc&&clear(top)&&!blocked.containsKey(top)){dc=d;cut=top;}
                }else if(b.getType()==WATER){
                    for(var side:List.of(NORTH,SOUTH,EAST,WEST)){
                        Block ground=b.getRelative(side);
                        if(!b.getWorld().isChunkLoaded(ground.getX()>>4,ground.getZ()>>4))continue;
                        Block root=ground.getRelative(UP);
                        double d=root.getLocation().distanceSquared(p.getLocation());
                        if(d>=ds||blocked.containsKey(root)||!root.getType().isAir()||!root.getRelative(UP).getType().isAir()||
                            !root.getRelative(0,2,0).getType().isAir()||!clear(ground)||!clear(root)||
                            !root.canPlace(SUGAR_CANE.createBlockData())||p.getLocation().getBlock().equals(root))continue;
                        ds=d;site=root;
                    }
                }
            }
        }
        return new Row(roots,cut,site);
    }
    Block nextCane(String name,Location home,Player p){
        if(Bukkit.getCurrentTick()<nextSurvey.getOrDefault(name,0))return null;
        Block goal=destinations.get(name);
        if(goal!=null&&goal.getWorld()==home.getWorld()&&goal.getLocation().distanceSquared(home)<24*24&&
            goal.getWorld().isChunkLoaded(goal.getX()>>4,goal.getZ()>>4)&&
            (goal.getType()==SUGAR_CANE&&goal.getRelative(DOWN).getType()==SUGAR_CANE||
            goal.getType().isAir()&&p.getInventory().containsAtLeast(new ItemStack(SUGAR_CANE),1)))return goal;
        Row row=survey(home,p);
        goal=row.site!=null&&growth().addCane(row.roots,Homestead.count(p.getInventory(),SUGAR_CANE))?
            row.site:p.getInventory().firstEmpty()>=0?row.cutting:null;
        if(goal!=null){destinations.put(name,goal);return goal;}
        nextSurvey.put(name,Bukkit.getCurrentTick()+200);
        return null;
    }
    void reset(String name){destinations.remove(name);}
    boolean tend(String name,Player p,Block b){
        reset(name);
        boolean ok=apply(p,b);
        if(!ok)blocked.put(b,Bukkit.getCurrentTick()+1200);
        return ok;
    }
    private boolean apply(Player p,Block b){
        if(!clear(b)||!p.hasLineOfSight(b.getLocation().toCenterLocation()))return false;
        if(b.getType()==SUGAR_CANE){
            Block base=b;
            while(base.getRelative(DOWN).getType()==SUGAR_CANE)base=base.getRelative(DOWN);
            if(base.equals(b)||!clear(base)||b.getRelative(UP).getType()==SUGAR_CANE||!p.breakBlock(b))return false;
            harvested(SUGAR_CANE);
            return true;
        }
        // Recheck after walking. A partner may have planted or taken a stack.
        if(!growth().addCane(survey(plugin.home(),p).roots(),Homestead.count(p.getInventory(),SUGAR_CANE)))return false;
        return b.getType().isAir()&&clear(b.getRelative(DOWN))&&b.canPlace(SUGAR_CANE.createBlockData())&&plugin.placeOwned(p,b,SUGAR_CANE);
    }
    List<Animals> herd(Location home,EntityType species){
        return home.getWorld().getNearbyEntities(home,16,6,16).stream()
            .filter(Animals.class::isInstance).map(Animals.class::cast)
            .filter(c->c.getType()==species&&c.isValid()&&!c.isLeashed()&&
                c.customName()==null&&c.getVehicle()==null&&c.getPassengers().isEmpty()).toList();
    }
    List<Animals> pair(Location home,Player p,int planted,EntityType species,Material food){
        var herd=herd(home,species);
        int stock=Homestead.count(p.getInventory(),food);
        int pending=(int)herd.stream().filter(Animals::isLoveMode).count();
        if(species==EntityType.COW){
            if(!growth().breed(herd.size(),pending,planted,stock))return List.of();
        }else if(herd.size()+(pending+1)/2>=8||stock<(species==EntityType.CHICKEN?6:5))return List.of();
        var ready=herd.stream().filter(c->c.isAdult()&&c.canBreed()&&!c.isLoveMode())
            .sorted(Comparator.comparingDouble(c->c.getLocation().distanceSquared(p.getLocation()))).toList();
        for(Animals a:ready)for(Animals b:ready)
            if(a!=b&&a.getLocation().distanceSquared(b.getLocation())<9)return List.of(a,b);
        return List.of();
    }
    boolean reachable(Player p,Animals c){
        return p.getEyeLocation().distanceSquared(c.getEyeLocation())<=9&&p.hasLineOfSight(c);
    }
    boolean feed(Player p,List<Animals> pair,Material food){
        var bag=p.getInventory();
        if(pair.size()!=2||!bag.containsAtLeast(new ItemStack(food),2))return false;
        for(Animals c:pair){
            if(!c.isBreedItem(food)||!reachable(p,c)||!c.isValid()||!c.canBreed()||c.isLoveMode())return false;
            int slot=-1;
            for(int i=0;i<36;i++){
                ItemStack stack=bag.getItem(i);
                if(stack!=null&&stack.isSimilar(new ItemStack(food))){slot=i;break;}
            }
            if(slot<0)return false;
            Mineions.equip(p,slot);
            if(!new PlayerInteractEntityEvent(p,c,EquipmentSlot.HAND).callEvent())return false;
            var love=new EntityEnterLoveModeEvent(c,p,600);
            if(!love.callEvent()||love.getTicksInLove()<=0||!c.isValid()||!c.canBreed()||c.isLoveMode()||
                !bag.removeItem(new ItemStack(food)).isEmpty())return false;
            c.setBreedCause(p.getUniqueId());c.setLoveModeTicks(love.getTicksInLove());p.swingMainHand();
        }
        return true;
    }
}
