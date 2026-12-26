package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/** One physical edit per planner tick. Recheck inventory and terrain after every movement. */
final class TerrainActions {
    private static final List<BlockFace> SIDES=List.of(NORTH,EAST,SOUTH,WEST);
    private static final List<Material> FILL=List.of(DIRT,COBBLESTONE,COBBLED_DEEPSLATE,STONE,
        ANDESITE,DIORITE,GRANITE,TUFF);
    private static final Set<Material> SOIL=EnumSet.of(DIRT,GRASS_BLOCK,COARSE_DIRT,ROOTED_DIRT,CLAY);
    private static final Set<Material> ROCK=EnumSet.of(STONE,DEEPSLATE,ANDESITE,DIORITE,GRANITE,TUFF,
        CALCITE,DRIPSTONE_BLOCK,COAL_ORE,DEEPSLATE_COAL_ORE,IRON_ORE,DEEPSLATE_IRON_ORE,
        COPPER_ORE,DEEPSLATE_COPPER_ORE,GOLD_ORE,DEEPSLATE_GOLD_ORE,LAPIS_ORE,DEEPSLATE_LAPIS_ORE,
        REDSTONE_ORE,DEEPSLATE_REDSTONE_ORE,DIAMOND_ORE,DEEPSLATE_DIAMOND_ORE,EMERALD_ORE,DEEPSLATE_EMERALD_ORE);
    private final Mineions plugin;
    private final String name;
    private Block start,cut,jumpBase,den,walking;
    private Material expected;
    private int completed,ticks,jumps;
    private double progress;
    private boolean surveyed;

    TerrainActions(Mineions plugin,String name){this.plugin=plugin;this.name=name;}
    void reset(){
        start=cut=jumpBase=den=walking=null;
        expected=null;completed=ticks=jumps=0;progress=0;surveyed=false;
    }
    private static boolean loaded(Block b){
        World w=b.getWorld();
        if(b.getY()<=w.getMinHeight()+1 || b.getY()>=w.getMaxHeight()-3 ||
            !w.getWorldBorder().isInside(b.getLocation().add(.5,.5,.5)))return false;
        for(int dx:new int[]{-1,1})for(int dz:new int[]{-1,1})
            if(!w.isChunkLoaded((b.getX()+dx)>>4,(b.getZ()+dz)>>4))return false;
        return true;
    }
    private static Block target(Player p,JsonObject step){
        var xyz=step.getAsJsonArray("position");
        int x=xyz.get(0).getAsInt(),y=xyz.get(1).getAsInt(),z=xyz.get(2).getAsInt();
        Location l=p.getLocation();
        if(Math.abs(l.getX()-x)>9 || Math.abs(l.getY()-y)>9 || Math.abs(l.getZ()-z)>9)return null;
        Block b=p.getWorld().getBlockAt(x,y,z);
        return loaded(b)?b:null;
    }
    private static boolean solid(Block b){return b.getType().isOccluding() && !b.getType().hasGravity();}
    private static boolean buildable(Material m){return FILL.contains(m)||Tag.PLANKS.isTagged(m);}
    private static boolean safeAround(Block b){
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++){
            Block a=b.getRelative(dx,dy,dz);
            Material t=a.getType();
            if(a.isLiquid() || a.getBlockData() instanceof org.bukkit.block.data.Waterlogged water && water.isWaterlogged()
                || t==FIRE || t==SOUL_FIRE || t==MAGMA_BLOCK || t==CACTUS || t==POWDER_SNOW ||
                t==CAMPFIRE || t==SOUL_CAMPFIRE || a.getState(false) instanceof TileState ||
                t.name().contains("DOOR") || t.name().contains("RAIL") || t==LADDER)return false;
        }
        return true;
    }
    private static boolean occupied(Block b){
        return !b.getWorld().getNearbyEntities(b.getLocation().add(.5,.5,.5),.499,.499,.499,e->e instanceof LivingEntity).isEmpty();
    }
    private static Vector visible(Player p,Block b){
        var eye=p.getEyeLocation();
        for(double h:new double[]{.5,.1,.9}){
            Vector ray=b.getLocation().add(.5,h,.5).subtract(eye).toVector();
            if(ray.lengthSquared()>4.45*4.45 || ray.lengthSquared()<.01)continue;
            var hit=p.getWorld().rayTraceBlocks(eye,ray,4.5,FluidCollisionMode.ALWAYS,true);
            if(hit!=null && b.equals(hit.getHitBlock()))return ray;
        }
        return null;
    }
    private boolean editable(Block b){
        return loaded(b) && !plugin.reserved(b) && !plugin.camp(b) && safeAround(b);
    }
    private boolean mineable(Block b){
        if(!editable(b))return false;
        Material m=b.getType();
        if(plugin.placed(b))return buildable(m) && plugin.tracked(name,b);
        // Avoid cutting old construction that predates placement tracking.
        for(BlockFace face:List.of(NORTH,EAST,SOUTH,WEST,UP,DOWN)){
            Block near=b.getRelative(face);
            Material t=near.getType();
            String type=t.name();
            if(Tag.PLANKS.isTagged(t) || type.contains("BRICK") || type.contains("FENCE") ||
                type.contains("GLASS") || type.contains("STAIRS") || type.contains("SLAB") ||
                t==CRAFTING_TABLE || t==REDSTONE_WIRE || t==COBBLESTONE ||
                type.endsWith("TORCH") && !plugin.ownLight(near))return false;
        }
        if(Tag.LOGS.isTagged(m)){
            for(int height=1;height<=8;height++){
                Material t=b.getRelative(UP,height).getType();
                if(Tag.LEAVES.isTagged(t))return true;
                if(t!=m)return false;
            }
            return false;
        }
        return ROCK.contains(m)||SOIL.contains(m);
    }
    private String mine(Player p,Work w,Block b){
        // A companion may reopen its own shelter even at the end of a mining shift.
        boolean reopen=buildable(b.getType()) && plugin.tracked(name,b);
        if(!mineable(b)||!reopen && !w.terrainAvailable(b))return "Protected, unsafe, claimed, unsupported material or shift limit";
        Block above=b.getRelative(UP);
        if(occupied(above)||occupied(b)||above.getType().hasGravity()||
            above.getType().name().contains("TORCH")||plugin.placed(above)&&!plugin.tracked(name,above))
            return "Cannot undermine entities, structures or falling blocks";
        if(!p.isOnGround())return null;
        Vector ray=visible(p,b);
        if(ray==null)return "Need a clear view within mining reach";
        if(cut!=null && (!cut.equals(b)||expected!=b.getType()))return "Mining target changed";
        Material m=b.getType();
        var inv=p.getInventory();
        boolean loose=SOIL.contains(m),wood=Tag.LOGS.isTagged(m)||Tag.PLANKS.isTagged(m);
        int tool=Equipment.best(p,loose?"SHOVEL":wood?"AXE":"PICKAXE");
        if(tool<0 && !loose && !wood && !reopen)return "Need a pickaxe";
        if(tool>=0)Mineions.equip(p,tool);
        else {
            int i=0;
            while(i<9 && inv.getItem(i)!=null)i++;
            if(i<9)inv.setHeldItemSlot(i);
            else if(inv.getItemInMainHand().getType().getMaxDurability()>0)return "Need a free hand or suitable tool";
        }
        var held=inv.getItemInMainHand();
        if(!reopen && !loose && !wood && (!b.isPreferredTool(held)||b.getDrops(held,p).isEmpty()))return "Need a higher tier pickaxe";
        if(cut==null){cut=b;expected=m;progress=0;}
        Location eye=p.getEyeLocation().setDirection(ray);
        p.setRotation(eye.getYaw(),eye.getPitch());p.swingMainHand();
        progress+=5*b.getBreakSpeed(p);
        if(progress<1)return null;
        if(!p.breakBlock(b) || !b.getType().isAir())return "Block break denied or changed";
        if(!reopen)w.terrainMined();
        cut=null;progress=0;
        return "OK Mined "+m+" at "+plugin.coords(b.getLocation());
    }
    private static int stock(Player p){
        int n=0;
        for(var it:p.getInventory().getStorageContents())if(it!=null && !it.hasItemMeta() && buildable(it.getType()))n+=it.getAmount();
        return n;
    }
    private static Material supply(Player p){
        for(Material m:FILL)if(p.getInventory().containsAtLeast(new ItemStack(m),1))return m;
        for(var it:p.getInventory().getStorageContents())if(it!=null && !it.hasItemMeta() && Tag.PLANKS.isTagged(it.getType()))return it.getType();
        return null;
    }
    private String put(Player p,Block b,Material m,boolean temporary){
        if(m==null || m!=TORCH && !buildable(m))return "Need dirt, cobble, cobbled deepslate, stone, andesite, diorite, granite, tuff or planks";
        if(!editable(b)||plugin.placed(b)||!b.getType().isAir()||occupied(b))return "Placement cell is occupied, unsafe or protected";
        Block support=null;
        for(BlockFace f:List.of(DOWN,NORTH,EAST,SOUTH,WEST,UP)){
            Block adjacent=b.getRelative(f);
            if(solid(adjacent)){support=adjacent;break;}
            if(m==TORCH)break;
        }
        if(support==null)return "Need solid adjacent support or a floor under the torch";
        if(!p.getInventory().containsAtLeast(new ItemStack(m),1))return "Missing "+m;
        var eye=p.getEyeLocation();
        eye.setDirection(b.getLocation().add(.5,.5,.5).subtract(eye).toVector());
        p.setRotation(eye.getYaw(),eye.getPitch());
        if(!plugin.placeOwned(p,b,m,support))return "Placement denied, obstructed or out of reach";
        if(temporary)plugin.trackStation(name,b);
        if(m==TORCH)plugin.light(b);
        return "OK Placed "+m+" at "+plugin.coords(b.getLocation());
    }
    private static String more(String result){return result!=null && result.startsWith("OK ")?null:result;}
    private String advance(Player p,Work w,Block next){
        if(!Work.safe(next))return "No safe landing";
        if(next.equals(p.getLocation().getBlock()) && p.isOnGround()){
            completed++;walking=null;w.release();return null;
        }
        walking=next;
        return w.walkToSite(p,next)?null:"Cannot walk to next step";
    }
    private String line(Player p,Work w,JsonObject step,String action){
        boolean bridge=action.equals("bridge_to");
        int length,dx,dz,dy=0;
        if(bridge){
            Block end=target(p,step);
            if(end==null)return "Bridge destination out of reach";
            int x=end.getX()-start.getX(),z=end.getZ()-start.getZ();
            length=Math.abs(x)+Math.abs(z);
            if(x!=0 && z!=0 || length>8 || end.getY()!=start.getY())return "Bridge must be straight, level and at most eight blocks";
            dx=Integer.signum(x);dz=Integer.signum(z);
        }else{
            var dir=BlockFace.valueOf(step.get("direction").getAsString().toUpperCase(Locale.ROOT));
            dx=dir.getModX();dz=dir.getModZ();
            length=step.get("length").getAsInt();
            if(action.equals("dig_staircase"))dy=step.get("vertical").getAsString().equals("up")?1:-1;
        }
        Block here=start.getRelative(dx*completed,dy*completed,dz*completed);
        if(completed==length)return here.equals(p.getLocation().getBlock())?"OK Completed "+action+" at "+plugin.coords(here.getLocation()):"Moved away from endpoint";
        Block next=here.getRelative(dx,dy,dz);
        if(!loaded(next))return "Unloaded or out of world";
        // A jump initially collides with the step face. Keep steering after
        // takeoff so the miner moves over the lip as soon as its feet clear.
        if(next.equals(walking))return advance(p,w,next);
        if(!p.isOnGround())return null;
        if(next.equals(p.getLocation().getBlock()))return advance(p,w,next);
        if(!here.equals(p.getLocation().getBlock()))return "Moved off construction line";
        Block floor=next.getRelative(DOWN);
        if(bridge){
            if(!Work.clear(next)||!Work.clear(next.getRelative(UP)))return "Bridge obstructed";
            if(floor.getType().isAir())return more(put(p,floor,supply(p),false));
        }else{
            if(!solid(floor))return "Cannot cut into a drop";
            List<Block> cuts=new ArrayList<>();
            if(dy==1)cuts.add(here.getRelative(UP,2));
            if(dy==-1)cuts.add(next.getRelative(UP,2));
            cuts.add(next.getRelative(UP));cuts.add(next);
            if(dy==1)cuts.add(next.getRelative(UP,2));
            for(Block b:cuts)if(!Work.clear(b)&&!mineable(b))return "Protected or dangerous cut";
            for(Block b:cuts)if(!Work.clear(b))return more(mine(p,w,b));
        }
        return advance(p,w,next);
    }
    private String scaffold(Player p,int height){
        Block here=start.getRelative(UP,completed);
        if(completed==height)return p.isOnGround()?(p.getLocation().getBlock().equals(here)?"OK Climbed "+height+" blocks":"Lost scaffold footing"):null;
        var l=p.getLocation();
        if(l.getBlockX()!=here.getX() || l.getBlockZ()!=here.getZ())return "Moved off scaffold";
        if(jumpBase!=null){
            if(l.getY()>=jumpBase.getY()+1.01){
                String result=put(p,jumpBase,supply(p),false);
                if(result.startsWith("OK ")){completed++;jumpBase=null;return null;}
                return result;
            }
            if(!p.isOnGround())return null;
            jumpBase=null;
        }
        if(!p.isOnGround())return null;
        if(!here.equals(l.getBlock()) || !loaded(here)||!Work.safe(here) || !Work.clear(here.getRelative(UP,2)) ||
            !Work.clear(here.getRelative(UP,3)) || !here.getType().isAir())return "Need safe footing and jump clearance";
        if(stock(p)<height-completed)return "Insufficient scaffold blocks";
        if(++jumps>height*3)return "Cannot jump high enough";
        jumpBase=here;
        p.setVelocity(new Vector(0,.42,0));
        return null;
    }
    private String seal(Player p,Block opening){
        if(!loaded(opening) || !solid(opening.getRelative(DOWN)))return "Need a stable doorway floor";
        int need=0;
        for(Block b:List.of(opening,opening.getRelative(UP))){
            if(solid(b))continue;
            if(!editable(b)||!b.getType().isAir()||occupied(b))return "Opening occupied or unsafe";
            need++;
        }
        if(stock(p)<need)return "Need "+need+" fill blocks to seal entrance";
        for(Block b:List.of(opening,opening.getRelative(UP)))
            if(!solid(b))return more(put(p,b,supply(p),true));
        return "OK Sealed entrance at "+plugin.coords(opening.getLocation())+"; mine my seal to reopen";
    }
    private Block findDen(Player p){
        for(BlockFace f:SIDES){
            Block b=start.getRelative(f);
            if(!loaded(b)||!solid(b.getRelative(DOWN)) || !solid(b.getRelative(UP,2)))continue;
            boolean valid=true;
            for(Block cell:List.of(b,b.getRelative(UP))){
                if(!cell.getType().isAir() && (!mineable(cell)||!SOIL.contains(cell.getType()) && Equipment.best(p,"PICKAXE")<0))
                    valid=false;
                for(BlockFace side:SIDES)if(side!=f.getOppositeFace() && !solid(cell.getRelative(side)))valid=false;
            }
            if(valid)return b;
        }
        return null;
    }
    private String shelter(Player p,Work w){
        if(!p.isOnGround())return null;
        if(!surveyed){
            if(!Work.safe(start)||!editable(start))return "Need safe shelter ground";
            den=findDen(p);surveyed=true;
        }
        Block feet=p.getLocation().getBlock();
        // Crossing the block boundary alone can leave our hitbox in the doorway.
        // Settle fully inside before closing either the alcove or a freestanding wall.
        if(feet.equals(den==null?start:den)){
            Vector offset=feet.getLocation().add(.5,0,.5).subtract(p.getLocation()).toVector().setY(0);
            if(offset.lengthSquared()>.15*.15){
                p.setVelocity(offset.multiply(.38));
                return null;
            }
        }
        if(den!=null){
            if(feet.equals(den))return seal(p,start);
            if(!feet.equals(start))return "Left shelter site";
            if(stock(p)<2)return "Need two blocks to close the shelter";
            for(Block b:List.of(den.getRelative(UP),den))
                if(!b.getType().isAir())return more(mine(p,w,b));
            return advance(p,w,den);
        }
        if(!feet.equals(start))return "Left shelter site";
        // Fill the four sides around the companion, then cap from a supported side.
        List<Block> walls=new ArrayList<>();
        Block cap=start.getRelative(UP,2),brace=null;
        for(BlockFace side:SIDES){
            Block b=start.getRelative(side);
            if(!loaded(b)||!solid(b.getRelative(DOWN)))return "Need level ground for shelter";
            walls.add(b);walls.add(b.getRelative(UP));
            Block top=b.getRelative(UP,2);
            if(solid(top) || brace==null && editable(top) && top.getType().isAir())brace=top;
        }
        if(!solid(cap)){
            if(brace==null)return "No safe roof support";
            walls.add(brace);walls.add(cap);
        }
        int need=0;
        for(Block b:walls)if(!solid(b)){
            if(!editable(b)||!b.getType().isAir()||occupied(b))return "Shelter obstructed";
            need++;
        }
        if(stock(p)<need)return "Need "+need+" blocks for shelter";
        for(Block b:walls)if(!solid(b))return more(put(p,b,supply(p),true));
        return "OK Emergency shelter enclosed at "+plugin.coords(start.getLocation())+"; mine my seal to reopen";
    }
    String tick(Player p,Work w,JsonObject step){
        if(++ticks>360)return "Terrain task timed out";
        if(p.getGameMode()!=GameMode.SURVIVAL || p.isDead() || p.isInWater() || p.getFireTicks()>0 ||
            p.getWorld().getEnvironment()!=World.Environment.NORMAL)return "Need dry survival conditions";
        if(start==null){
            if(!p.isOnGround())return null;
            w.release();
            start=p.getLocation().getBlock();
        }
        if(start.getWorld()!=p.getWorld())return "World changed during terrain task";
        Block b=step.has("position")?target(p,step):null;
        if(step.has("position")&&b==null)return "Target too far away or unloaded";
        String action=step.get("action").getAsString();
        return switch(action){
            case "mine_block" -> mine(p,w,b);
            case "place_block" -> put(p,b,Material.getMaterial(step.get("material").getAsString()),false);
            case "place_torch" -> put(p,b,TORCH,false);
            case "bridge_to","dig_staircase","dig_tunnel" -> line(p,w,step,action);
            case "scaffold_up" -> scaffold(p,step.get("height").getAsInt());
            case "seal_entrance" -> seal(p,b);
            case "emergency_shelter" -> shelter(p,w);
            default -> "Unknown terrain task";
        };
    }
}
