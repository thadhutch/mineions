package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import static org.bukkit.Material.*;

/** One food run at a time. No synthetic drops, instant cooking or borrowed containers. */
final class Meals {
    static final Set<Material> RAW=Set.of(BEEF,PORKCHOP,MUTTON,CHICKEN);
    static final Set<Material> COOKED=Set.of(COOKED_BEEF,COOKED_PORKCHOP,COOKED_MUTTON,COOKED_CHICKEN);
    private static final Set<EntityType> GAME=Set.of(EntityType.COW,EntityType.PIG,EntityType.CHICKEN,EntityType.SHEEP);
    private static final Map<UUID,String> claims=new HashMap<>();
    private final Mineions plugin;
    private final String name;
    private final Gear kitchen;
    private final Work route;
    private final Map<UUID,Integer> unreachable=new HashMap<>();
    private Animals prey;
    private int age, retry, pickup, nextPatrol, nextScan;
    private boolean searching;
    private static final int RESERVE_LIMIT=160;
    private int reserveTicks;
    private String phase="";
    Meals(Mineions plugin,String name){
        this.plugin=plugin;this.name=name;
        kitchen=new Gear(plugin,name,true);
        route=new Work(plugin,name);
    }
    private boolean active;
    String status(){return active?phase:"";}
    String obstacle(){return !active && retry>0?phase:"";}
    static Rations rations(Player p){
        var food=new Rations(p.getFoodLevel(),p.getHealth());
        var items=p.getInventory().getStorageContents();
        for(int i=0;i<items.length;i++){
            var item=items[i];
            if(item==null || !Mineions.FOOD.contains(item.getType().name()))continue;
            var properties=item.getData(io.papermc.paper.datacomponent.DataComponentTypes.FOOD);
            if(properties!=null)food.add(i,properties.nutrition(),item.getAmount());
        }
        return food;
    }
    static boolean fed(Player p){
        for(ItemStack i:p.getInventory().getStorageContents())
            if(i!=null && Mineions.FOOD.contains(i.getType().name()))return true;
        return false;
    }
    void stop(){
        if(prey!=null)claims.remove(prey.getUniqueId(),name);
        active=false;searching=false;prey=null;pickup=age=0;phase="";route.release();
    }
    private boolean blocked(String why){
        stop();retry=60;phase=why;plugin.getLogger().info(name+" food run: "+why);return false;
    }
    static boolean outdoors(Block at){
        return at.getLightFromSky()>=12 || at.getWorld().getHighestBlockYAt(
            at.getX(),at.getZ(),HeightMap.MOTION_BLOCKING_NO_LEAVES)<at.getY();
    }
    private boolean wild(Animals a){
        if(!GAME.contains(a.getType()) || !a.isValid() || !a.isAdult() || a.isLeashed() ||
            a.customName()!=null || a.isLoveMode() || a.getBreedCause()!=null || a.getVehicle()!=null ||
            !a.getPassengers().isEmpty() || a instanceof Pig pig && pig.hasSaddle() ||
            a instanceof Sheep sheep && (sheep.isSheared() || sheep.getColor()!=DyeColor.WHITE))return false;
        Block at=a.getLocation().getBlock();
        Location home=plugin.home();
        if(!outdoors(at) || !Work.safe(at) || home!=null && home.getWorld()==a.getWorld() &&
            home.distanceSquared(a.getLocation())<24*24)return false;
        for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++)for(int y=-1;y<=2;y++){
            Block b=at.getRelative(x,y,z);
            if(!b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4))return false;
            String m=b.getType().name();
            if(plugin.camp(b)||plugin.placed(b)||plugin.reserved(b)||m.contains("FENCE")||m.contains("WALL")||
                m.contains("DOOR")||m.contains("GLASS")||m.contains("PLANKS")||b.getType()==FARMLAND||
                b.getState(false) instanceof TileState)return false;
        }
        return true;
    }
    private boolean hunt(Player p){
        if(prey!=null && !prey.isValid()){
            claims.remove(prey.getUniqueId(),name);prey=null;pickup=20;
        }
        if(pickup>0){pickup--;phase="collecting meat";return true;}
        if(prey==null){
            if(p.getTicksLived()>=nextScan){
                nextScan=p.getTicksLived()+25;
                unreachable.values().removeIf(t->t<=p.getTicksLived());
                prey=p.getNearbyEntities(64,20,64).stream().filter(Animals.class::isInstance)
                .map(Animals.class::cast).filter(a->!claims.containsKey(a.getUniqueId()) && !unreachable.containsKey(a.getUniqueId()))
                .sorted(Comparator.comparingDouble(a->a.getLocation().distanceSquared(p.getLocation())))
                .filter(a->a.getLocation().distanceSquared(p.getLocation())<=64*64)
                .limit(12).filter(this::wild).findFirst().orElse(null);
            }
            if(prey==null){
                // Give the forager a longer sweep. Leave time for surface mining
                // when local wildlife is scarce, then retry in a new sector.
                if(!searching && p.getTicksLived()>=nextPatrol && p.getHealth()>=14){
                    searching=true;
                    nextPatrol=p.getTicksLived()+400;
                }
                if(searching && age<160 && route.forageWalk(p)){
                    phase="scouting for food";return true;
                }
                return blocked("no wild game nearby");
            }
            if(searching){route.release();searching=false;}
            claims.put(prey.getUniqueId(),name);
        }
        if(prey.getWorld()!=p.getWorld() || prey.getLocation().distanceSquared(p.getLocation())>68*68)
            return blocked("lost game");
        phase="hunting "+prey.getType();
        if(prey.getLocation().distanceSquared(p.getLocation())>2.6*2.6 || !p.hasLineOfSight(prey)){
            if(!route.approach(p,prey.getLocation().getBlock(),1.5)){
                unreachable.put(prey.getUniqueId(),p.getTicksLived()+1200);
                return blocked("no safe hunting route");
            }
            return true;
        }
        if(p.getAttackCooldown()<.95)return true;
        if(!wild(prey))return blocked("leaving livestock alone");
        // Keep sweeping attacks away from bystanders.
        for(Entity other:prey.getNearbyEntities(1.8,1.5,1.8))
            if(other instanceof LivingEntity && !other.equals(p))return true;
        int slot=Equipment.best(p,"AXE");
        if(slot<0)slot=Equipment.best(p,"SWORD");
        if(slot>=0)Mineions.equip(p,slot);
        if(p.getAttackCooldown()>=.95){
            Location eye=p.getEyeLocation();
            eye.setDirection(prey.getEyeLocation().subtract(eye).toVector());
            p.setRotation(eye.getYaw(),eye.getPitch());
            p.swingMainHand();p.attack(prey);
        }
        return true;
    }
    boolean onTask(){return prey!=null || pickup>0 || active && !searching;}
    boolean tick(Player p,Work work,boolean requested){
        active=advance(p,work,requested);
        return active;
    }
    private boolean advance(Player p,Work work,boolean requested){
        if(retry>0){retry--;return false;}
        if(p.getWorld().getEnvironment()!=World.Environment.NORMAL || p.getFireTicks()>0 ||
            p.isInWater() || p.getFreezeTicks()>0 || p.getInventory().firstEmpty()<0)return false;
        boolean raw=RAW.stream().anyMatch(m->p.getInventory().containsAtLeast(new ItemStack(m),1));
        boolean cooking=kitchen.hasMeal(p);
        boolean second=raw && rations(p).needsCooking();
        if(!cooking && (fed(p) && !second || !requested && !searching && prey==null && p.getFoodLevel()>17 && !raw)){
            stop();return false;
        }
        if(age++==0)work.release();
        if(age>240){
            if(prey!=null)unreachable.put(prey.getUniqueId(),p.getTicksLived()+1200);
            return blocked("food run timed out");
        }
        if(cooking || raw){
            if(prey!=null){claims.remove(prey.getUniqueId(),name);prey=null;}
            boolean working=kitchen.cook(p);
            phase=kitchen.status();
            if(working)return true;
            Block dest=kitchen.destination(p);
            if(dest!=null && route.approach(p,dest,1.6))return true;
            if(p.getHealth()>=14 && p.getFoodLevel()>12 && !NightShift.outside(p)){
                if(kitchen.need(p).equals("stone") && route.cookingStone(p))return true;
                if((kitchen.need(p).equals("logs")||kitchen.need(p).equals("coal")) && route.gatherWood(p))return true;
            }
            return blocked(phase);
        }
        for(Entity e:p.getNearbyEntities(7,3,7))if(e instanceof Item drop && drop.getOwner()==null &&
            (RAW.contains(drop.getItemStack().getType())||COOKED.contains(drop.getItemStack().getType()))){
            phase="collecting meat";
            if(route.approach(p,drop.getLocation().getBlock(),.7))return true;
        }
        if(NightShift.outside(p))return blocked("too exposed to hunt");
        if(p.getHealth()<14)return blocked("too hurt to hunt; need a delivery");
        // Keep the cobble near the starter outcrop before following prey.
        // Skip this detour for urgent hunger and when no nearby stone is accessible.
        if(requested && reserveTicks<RESERVE_LIMIT && p.getFoodLevel()>=18 && prey==null && !searching &&
            pickup==0 && kitchen.cookingStation(p)==null){
            var bag=new Progression(p);
            if(bag.workingPicks()>0 && bag.plain(FURNACE)==0 &&
                bag.plain(COBBLESTONE)+bag.plain(COBBLED_DEEPSLATE)<8){
                if(++reserveTicks<RESERVE_LIMIT && route.gatherStone(p)){phase="packing furnace stone";return true;}
            }
            reserveTicks=RESERVE_LIMIT;
            route.release();
            age=1;
        }
        if(!outdoors(p.getLocation().getBlock()) && !searching && prey==null){
            phase="climbing out to hunt";
            if(route.toDaylight(p))return true;
            return blocked("no safe route to daylight");
        }
        return hunt(p);
    }
}
