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
    private Animals prey;
    private int age, retry, pickup;
    private String phase="";
    Meals(Mineions plugin,String name){
        this.plugin=plugin;this.name=name;
        kitchen=new Gear(plugin,name,true);
        route=new Work(plugin,name);
    }
    private boolean active;
    String status(){return active?phase:"";}
    String obstacle(){return !active && retry>0?phase:"";}
    static boolean fed(Player p){
        for(ItemStack i:p.getInventory().getStorageContents())
            if(i!=null && Mineions.FOOD.contains(i.getType().name()))return true;
        return false;
    }
    void stop(){
        if(prey!=null)claims.remove(prey.getUniqueId(),name);
        active=false;prey=null;pickup=age=0;phase="";route.release();
    }
    private boolean blocked(String why){
        stop();retry=60;phase=why;return false;
    }
    private boolean wild(Animals a){
        if(!GAME.contains(a.getType()) || !a.isValid() || !a.isAdult() || a.isLeashed() ||
            a.customName()!=null || a.isLoveMode() || a.getBreedCause()!=null || a.getVehicle()!=null ||
            !a.getPassengers().isEmpty() || a instanceof Pig pig && pig.hasSaddle() ||
            a instanceof Sheep sheep && (sheep.isSheared() || sheep.getColor()!=DyeColor.WHITE))return false;
        Block at=a.getLocation().getBlock();
        Location home=plugin.home();
        if(at.getLightFromSky()<12 || !Work.safe(at) || home!=null && home.getWorld()==a.getWorld() &&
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
            prey=p.getNearbyEntities(24,8,24).stream().filter(Animals.class::isInstance)
                .map(Animals.class::cast).filter(a->!claims.containsKey(a.getUniqueId()))
                .sorted(Comparator.comparingDouble(a->a.getLocation().distanceSquared(p.getLocation())))
                .limit(10).filter(this::wild).findFirst().orElse(null);
            if(prey==null)return blocked("no wild game nearby");
            claims.put(prey.getUniqueId(),name);
        }
        if(prey.getWorld()!=p.getWorld() || prey.getLocation().distanceSquared(p.getLocation())>32*32)
            return blocked("lost game");
        phase="hunting "+prey.getType();
        if(prey.getLocation().distanceSquared(p.getLocation())>2.6*2.6 || !p.hasLineOfSight(prey)){
            if(!route.approach(p,prey.getLocation().getBlock(),1.5))return blocked("no safe hunting route");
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
        if(!cooking && (fed(p)||!requested && p.getFoodLevel()>17 && !raw)){
            stop();return false;
        }
        if(age++==0)work.release();
        if(age>240)return blocked("food run timed out");
        if(cooking || raw){
            if(prey!=null){claims.remove(prey.getUniqueId(),name);prey=null;}
            boolean working=kitchen.cook(p);
            phase=kitchen.status();
            if(working)return true;
            Block dest=kitchen.destination(p);
            if(dest!=null && route.approach(p,dest,1.6))return true;
            if(p.getHealth()>=14 && p.getFoodLevel()>12 && p.getWorld().getTime()<12000){
                if(kitchen.need(p).equals("stone") && route.gatherStone(p))return true;
                if((kitchen.need(p).equals("logs")||kitchen.need(p).equals("coal")) && route.gatherWood(p))return true;
            }
            return blocked(phase);
        }
        for(Entity e:p.getNearbyEntities(7,3,7))if(e instanceof Item drop && drop.getOwner()==null &&
            (RAW.contains(drop.getItemStack().getType())||COOKED.contains(drop.getItemStack().getType()))){
            phase="collecting meat";
            if(route.approach(p,drop.getLocation().getBlock(),.7))return true;
        }
        if(p.getWorld().getTime()>=12000)return blocked("waiting for daylight to hunt");
        if(p.getLocation().getBlock().getLightFromSky()<12){
            phase="climbing out to hunt";
            if(route.toDaylight(p))return true;
            return blocked("no safe route to daylight");
        }
        return hunt(p);
    }
}
