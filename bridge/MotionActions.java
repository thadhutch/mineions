package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.*;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Gate;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** Player-scale movement and interactions. The step never authorizes a world edit on its own. */
final class MotionActions {
    private final Mineions plugin;
    private final String name;
    private Block goal;
    private Deque<Block> approaches;
    private int ticks,sneakGeneration;
    private double startY;
    private boolean airborne;

    MotionActions(Mineions plugin,String name){this.plugin=plugin;this.name=name;}
    void reset(){goal=null;approaches=null;ticks=0;airborne=false;}

    String tick(Player p,Work w,JsonObject step){
        if(++ticks>240)return "Movement timed out";
        String action=step.get("action").getAsString();
        switch(action){
            case "jump":return jump(p);
            case "sneak":return sneak(p,step.get("enabled").getAsBoolean());
            case "climb":return climb(p,step.get("vertical").getAsString().equals("up")?1:-1,step.get("height").getAsInt());
            case "attack":return ticks>12?"Weapon not ready":attack(p,UUID.fromString(step.get("entity").getAsString()));
        }
        var pos=step.getAsJsonArray("position");
        int x=pos.get(0).getAsInt(),y=pos.get(1).getAsInt(),z=pos.get(2).getAsInt();
        World world=p.getWorld();
        Location at=new Location(world,x+.5,y+.5,z+.5);
        if(y<=world.getMinHeight() || y>=world.getMaxHeight()-1 || !world.isChunkLoaded(x>>4,z>>4)
            || !world.getWorldBorder().isInside(at) || p.getLocation().distanceSquared(at)>41*41)
            return "Need a loaded target within 40 blocks";
        Block target=at.getBlock();
        return switch(action){
            case "walk_to" -> walk(p,w,target);
            case "approach_block" -> approach(p,w,target);
            case "look_at" -> {face(p,at);yield "OK Facing "+plugin.coords(at);}
            case "interact" -> interact(p,target);
            case "use_item" -> use(p,target,Material.matchMaterial(step.get("item").getAsString()));
            default -> "Unknown movement action";
        };
    }

    private static void face(Player p,Location at){
        Location eye=p.getEyeLocation();
        Vector ray=at.toVector().subtract(eye.toVector());
        if(ray.lengthSquared()<.0001)return;
        eye.setDirection(ray);p.setRotation(eye.getYaw(),eye.getPitch());
    }
    private static RayTraceResult hit(Location eye,Block b){
        for(double y:new double[]{.5,.15,.85}){
            Vector ray=b.getLocation().add(.5,y,.5).subtract(eye).toVector();
            if(ray.lengthSquared()<.001 || ray.lengthSquared()>4.5*4.5)continue;
            var result=b.getWorld().rayTraceBlocks(eye,ray,4.5,FluidCollisionMode.SOURCE_ONLY,false);
            if(result!=null && b.equals(result.getHitBlock()))return result;
        }
        return null;
    }
    private String walk(Player p,Work w,Block b){
        if(!Work.safe(b))return "Need safe, clear ground at the requested feet block";
        if(p.getLocation().getBlock().equals(b) && p.isOnGround())return "OK Reached "+plugin.coords(b.getLocation());
        return w.walkToSite(p,b)?null:"No safe walking route";
    }
    private String approach(Player p,Work w,Block target){
        if(target.getType().isAir())return "No block at this position";
        if(hit(p.getEyeLocation(),target)!=null)return "OK In reach of "+plugin.coords(target.getLocation());
        if(approaches==null){
            List<Block> spots=new ArrayList<>();
            for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++)for(int dy=-4;dy<=2;dy++){
                Block b=target.getRelative(dx,dy,dz);
                if(b.getY()<=b.getWorld().getMinHeight() || b.getY()+1>=b.getWorld().getMaxHeight() ||
                   !b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4) ||
                   !b.getWorld().getWorldBorder().isInside(b.getLocation()) || !Work.safe(b))continue;
                if(hit(b.getLocation().add(.5,p.getEyeHeight(),.5),target)!=null)spots.add(b);
            }
            Location here=p.getLocation();
            spots.sort(Comparator.comparingDouble(b->b.getLocation().add(.5,0,.5).distanceSquared(here)));
            approaches=new ArrayDeque<>(spots.subList(0,Math.min(spots.size(),6)));
        }
        if(goal==null)goal=approaches.poll();
        if(goal==null)return "No safe approach with a clear line of sight";
        if(goal.equals(p.getLocation().getBlock()) || !w.walkToSite(p,goal)){w.release();goal=null;}
        return null;
    }
    private String jump(Player p){
        if(ticks==1){
            Block feet=p.getLocation().getBlock();
            if(!p.isOnGround() || !Work.safe(feet) || !Work.clear(feet.getRelative(0,2,0)) ||
                    !Work.clear(feet.getRelative(0,3,0)))return "Jump needs a safe landing and headroom";
            startY=p.getLocation().getY();
            p.setVelocity(new Vector(0,.42,0));
        }else if(p.getLocation().getY()>startY+.2)airborne=true;
        else if(airborne && p.isOnGround())return "OK Jumped and landed";
        return ticks>8?"Jump obstructed":null;
    }
    private String sneak(Player p,boolean enabled){
        if(p.isSneaking()!=enabled && !new PlayerToggleSneakEvent(p,enabled).callEvent())return "Crouch denied";
        p.setSneaking(enabled);
        int generation=++sneakGeneration;
        if(enabled)Bukkit.getScheduler().runTaskLater(plugin,()->{
            if(generation==sneakGeneration && p.isOnline() && p.equals(plugin.bot(name)))p.setSneaking(false);
        },200);
        return enabled?"OK Crouching for up to ten seconds":"OK Stood up";
    }
    private static boolean rung(Block b){
        return b.getType()==Material.LADDER && !((Waterlogged)b.getBlockData()).isWaterlogged();
    }
    private String climb(Player p,int direction,int height){
        Block here=p.getLocation().getBlock();
        if(ticks>36 || !rung(here))return "Need a continuous dry ladder at my feet";
        if(goal==null){
            goal=here.getRelative(0,direction*height,0);
            if(goal.getY()<=p.getWorld().getMinHeight()||goal.getY()+1>=p.getWorld().getMaxHeight())return "Invalid ladder endpoint";
            if(p.isSneaking() && !sneak(p,false).startsWith("OK "))return "Cannot release ladder hold";
        }
        if(here.getWorld()!=goal.getWorld() || here.getX()!=goal.getX() || here.getZ()!=goal.getZ())
            return "Moved away from ladder";
        int remaining=(goal.getY()-here.getY())*direction;
        if(remaining<0 || remaining>height)return "Lost ladder position";
        for(int i=0;i<=remaining;i++){
            Block b=here.getRelative(0,i*direction,0),head=b.getRelative(BlockFace.UP);
            if(!rung(b) || (!rung(head)&&!Work.clear(head)))return "Ladder interrupted or blocked";
        }
        if(remaining==0){
            p.setVelocity(new Vector());
            return sneak(p,true).startsWith("OK ")?"OK Reached rung "+goal.getY():"Cannot hold ladder";
        }
        Vector v=here.getLocation().add(.5,0,.5).subtract(p.getLocation()).toVector().setY(0).multiply(.16);
        p.setVelocity(v.setY(direction>0?.29:-.15));
        return null;
    }
    static String attack(Player p,UUID id){
        if(!(p.getWorld().getEntity(id) instanceof Enemy e) || !e.isValid() || e.isDead() ||
           e instanceof Creeper || p.getHealth()<14 || p.getFoodLevel()<=12 ||
           p.getLocation().distanceSquared(e.getLocation())>2.8*2.8 || !p.hasLineOfSight(e))
            return "Need a visible non-creeper hostile within melee reach and good health";
        Equipment.fight(p,e,true);
        if(p.getAttackCooldown()<.92)return null;
        double before=e.getHealth()+e.getAbsorptionAmount();
        p.swingMainHand();p.attack(e);
        return e.isDead()||e.getHealth()+e.getAbsorptionAmount()<before?"OK Hit "+e.getType():"Hit blocked or resisted";
    }

    private boolean protectedBlock(Block b){
        return plugin.camp(b)||plugin.placed(b)||plugin.reserved(b)||!b.getWorld().getWorldBorder().isInside(b.getLocation());
    }
    private static boolean click(Player p,Block b,BlockFace side){
        var event=new PlayerInteractEvent(p,Action.RIGHT_CLICK_BLOCK,p.getInventory().getItemInMainHand().clone(),b,side,EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(event);
        return event.useInteractedBlock()!=Event.Result.DENY && event.useItemInHand()!=Event.Result.DENY;
    }
    private static boolean occupied(Block b){
        return !b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5),.5,.5,.5,e->e instanceof LivingEntity).isEmpty();
    }
    private String interact(Player p,Block b){
        var seen=hit(p.getEyeLocation(),b);
        if(seen==null || protectedBlock(b))return "Need an unprotected visible door or gate in reach";
        BlockData data=b.getBlockData();
        if(!(data instanceof Gate || data instanceof Door && Tag.WOODEN_DOORS.isTagged(b.getType())) ||
            ((Powerable)data).isPowered())return "Only unpowered wooden doors and gates";
        List<Block> parts=new ArrayList<>(List.of(b));
        if(data instanceof Door d){
            Block other=b.getRelative(d.getHalf()==Bisected.Half.TOP?BlockFace.DOWN:BlockFace.UP);
            if(other.getType()!=b.getType() || protectedBlock(other) || ((Door)other.getBlockData()).isPowered())
                return "Incomplete or protected door";
            parts.add(other);
        }
        boolean open=!((Openable)data).isOpen();
        face(p,b.getLocation().add(.5,.5,.5));
        if(!click(p,b,seen.getHitBlockFace()))return "Interaction denied";
        var updates=new ArrayList<BlockData>();
        for(Block part:parts){
            if(part.getType()!=data.getMaterial() || occupied(part))return "Door changed or occupied";
            Openable change=(Openable)part.getBlockData();
            change.setOpen(open);
            if(!new EntityChangeBlockEvent(p,part,change).callEvent())return "Door protected";
            updates.add(change);
        }
        for(int i=0;i<parts.size();i++)parts.get(i).setBlockData(updates.get(i),false);
        p.swingMainHand();
        return open?"OK Opened passage":"OK Closed passage";
    }
    private static final Set<Material> BASIN=EnumSet.of(Material.DIRT,Material.GRASS_BLOCK,Material.STONE,
        Material.DEEPSLATE,Material.GRANITE,Material.TUFF,Material.ANDESITE,Material.DIORITE,Material.CLAY);
    private boolean basin(Block b){
        if(protectedBlock(b)||occupied(b)||!b.getRelative(BlockFace.UP).getType().isAir())return false;
        for(var side:List.of(BlockFace.DOWN,BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST)){
            Block wall=b.getRelative(side);
            if(!BASIN.contains(wall.getType())||protectedBlock(wall))return false;
        }
        return true;
    }
    private String use(Player p,Block b,Material item){
        if(item!=Material.BONE_MEAL && item!=Material.WATER_BUCKET && item!=Material.BUCKET)
            return "Use bone meal on crops, or a bucket in a contained natural basin";
        if(protectedBlock(b))return "Protected item target";
        var bag=p.getInventory();
        int index=bag.first(new ItemStack(item));
        if(index<0)for(int i=0;i<36;i++){
            var stack=bag.getItem(i);
            if(stack!=null && stack.isSimilar(new ItemStack(item))){index=i;break;}
        }
        if(index<0 || index>=36)return "Missing unmodified "+item;
        Mineions.equip(p,index);
        var held=bag.getItemInMainHand().clone();
        boolean pouring=item==Material.WATER_BUCKET;
        Block clicked=pouring?b.getRelative(BlockFace.DOWN):b;
        var seen=hit(p.getEyeLocation(),clicked);
        if(seen==null || pouring && seen.getHitBlockFace()!=BlockFace.UP)return "Cannot reach visible target face";
        face(p,clicked.getLocation().add(.5,.5,.5));
        if(!click(p,clicked,seen.getHitBlockFace()) || !held.equals(bag.getItemInMainHand()))return "Use denied or item changed";
        if(item==Material.BONE_MEAL){
            if(!EnumSet.of(Material.WHEAT,Material.BEETROOTS,Material.CARROTS,Material.POTATOES).contains(b.getType()) ||
                    !(b.getBlockData() instanceof Ageable crop) || crop.getAge()>=crop.getMaximumAge())
                return "Need a growing crop";
            if(!b.applyBoneMeal(seen.getHitBlockFace()))return "Cannot fertilize this crop";
            held.setAmount(held.getAmount()-1);
            bag.setItemInMainHand(held);p.swingMainHand();
            return "OK Applied bone meal";
        }
        if(p.getWorld().getEnvironment()!=World.Environment.NORMAL || !basin(b))return "Need a stone or dirt basin enclosed below and on all four sides";
        if(pouring?!b.getType().isAir():b.getType()!=Material.WATER || ((Levelled)b.getBlockData()).getLevel()!=0)
            return pouring?"Need empty basin":"Need source water";
        if(held.getAmount()>1 && bag.firstEmpty()<0)return "Need room for a water bucket";
        ItemStack result=new ItemStack(pouring?Material.BUCKET:Material.WATER_BUCKET);
        PlayerBucketEvent event=pouring?
            new PlayerBucketEmptyEvent(p,b,clicked,BlockFace.UP,item,result.clone(),EquipmentSlot.HAND):
            new PlayerBucketFillEvent(p,b,b,seen.getHitBlockFace(),item,result.clone(),EquipmentSlot.HAND);
        Material old=b.getType(),next=pouring?Material.WATER:Material.AIR;
        if(!event.callEvent()||!result.equals(event.getItemStack())||
           !new EntityChangeBlockEvent(p,b,next.createBlockData()).callEvent()||
           b.getType()!=old || !held.equals(bag.getItemInMainHand()) || !basin(b))return "Bucket use denied or target changed";
        if(held.getAmount()>1){
            if(!bag.addItem(result).isEmpty())return "No room for bucket";
            held.setAmount(held.getAmount()-1);
            bag.setItemInMainHand(held);
        }else bag.setItemInMainHand(result);
        b.setType(next);
        p.swingMainHand();
        return pouring?"OK Placed contained water":"OK Collected water source";
    }
}
