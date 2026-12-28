package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.*;

/** Night risk at the current position. Use block light, not daytime skylight, for lit routes. */
final class NightRisk {
    static final long DUSK=11000;
    static final int RANGE=6;
    private static final int[][] SIDES={{1,0},{-1,0},{0,1},{0,-1}};
    private static final Gson JSON=new Gson();

    record Facts(long time,int skyLight,int blockLight,double health,int food,double armor,
                 boolean weapon,boolean shield,boolean carriedFood,int hostiles,boolean creeper){
        boolean canEnterCave(){
            return skyLight<15 && health>=16 && food>=14 && carriedFood && weapon && hostiles==0 && !creeper;
        }
        boolean litCave(boolean stoneRoof){
            return stoneRoof && blockLight>=8 && canEnterCave();
        }
        String level(){
            if(time<DUSK)return "daylight";
            if(skyLight<=8)return "underground";
            boolean fit=health>=16 && food>=14 && weapon && !creeper;
            if(fit && armor>=15 && shield && carriedFood && hostiles<=1)return "travel";
            if(fit && armor>=7 && blockLight>=8 && hostiles==0)return "local";
            return time<12000?"preparing":"restrict";
        }
        boolean restrict(){return switch(level()){case "restrict","preparing" -> true;default -> false;};}
        List<String> reasons(){
            var list=new ArrayList<String>();
            if(health<16 || food<14)list.add("recover first");
            if(!weapon)list.add("no sword or axe");
            if(armor<15)list.add("partial armor");
            if(!shield)list.add("no ready shield");
            if(!carriedFood)list.add("no packed meal");
            if(blockLight<8)list.add("poor lighting");
            if(hostiles>0)list.add(creeper?"nearby creeper":"hostiles nearby");
            return list;
        }
    }
    static Facts assess(Player p){
        var feet=p.getLocation().getBlock();
        var armor=p.getAttribute(Attribute.ARMOR);
        int hostiles=0;
        boolean creeper=false;
        for(Entity e:p.getNearbyEntities(12,6,12)){
            if(!(e instanceof Enemy) || !p.hasLineOfSight(e))continue;
            hostiles++;
            if(e instanceof Creeper)creeper=true;
        }
        return new Facts(p.getWorld().getTime(),feet.getLightFromSky(),feet.getLightFromBlocks(),
            p.getHealth(),p.getFoodLevel(),armor==null?0:armor.getValue(),
            Equipment.best(p,"SWORD")>=0 || Equipment.best(p,"AXE")>=0,
            p.getInventory().getItemInOffHand().getType()==Material.SHIELD && !p.hasCooldown(Material.SHIELD),
            Meals.fed(p),hostiles,creeper);
    }

    record Option(int[] position,boolean roof,int blockLight,boolean shelterSite){
        int score(){return (roof?16:0)+(shelterSite?12:0)+blockLight;}
        JsonObject walk(){
            var step=new JsonObject();
            step.addProperty("action","walk_to");
            step.add("position",JSON.toJsonTree(position));
            return step;
        }
    }
    static boolean nearby(Block anchor,Block b){
        return anchor.getWorld()==b.getWorld() && Math.abs(b.getY()-anchor.getY())<=2 &&
            Math.abs(b.getX()-anchor.getX())+Math.abs(b.getZ()-anchor.getZ())<=RANGE;
    }
    private static boolean loaded(Block b){
        var world=b.getWorld();
        if(b.getY()<=world.getMinHeight()+2 || b.getY()>=world.getMaxHeight()-4 ||
           !world.getWorldBorder().isInside(b.getLocation()))return false;
        for(int dx:new int[]{-3,3})for(int dz:new int[]{-3,3})
            if(!world.isChunkLoaded((b.getX()+dx)>>4,(b.getZ()+dz)>>4))return false;
        return true;
    }
    private static boolean roof(Block b){
        for(int y=2;y<=4;y++)if(b.getRelative(0,y,0).getType().isOccluding())return true;
        return false;
    }
    /** Evaluate a bounded, connected patch only on a planning turn. No digging or chunk loads. */
    static List<Option> options(Player p,Block anchor,TerrainActions terrain){
        Block start=p.getLocation().getBlock();
        if(!nearby(anchor,start) || !loaded(start))return List.of();
        var seen=new HashSet<Block>();
        var pending=new ArrayDeque<Block>();
        var candidates=new ArrayList<Block>();
        seen.add(start);pending.add(start);
        for(int depth=0;depth<RANGE && !pending.isEmpty();depth++){
            for(int i=pending.size();i>0;i--){
                Block from=pending.removeFirst();
                for(int[] dir:SIDES)for(int dy:new int[]{0,1,-1}){
                    Block b=from.getRelative(dir[0],dy,dir[1]);
                    if(!nearby(anchor,b) || seen.contains(b) || !loaded(b) ||
                       !Work.safe(b) || dy>0 && !Work.clear(from.getRelative(0,2,0)) ||
                       dy<0 && !Work.clear(b.getRelative(0,2,0)))continue;
                    seen.add(b);pending.add(b);
                    if(roof(b) || b.getLightFromBlocks()>start.getLightFromBlocks() || candidates.size()<12)
                        candidates.add(b);
                    break;
                }
            }
        }
        var options=new ArrayList<Option>();
        int probes=0;
        for(Block b:candidates){
            boolean roof=roof(b);
            int light=b.getLightFromBlocks();
            boolean site=probes++<12 && terrain.canShelter(p,b);
            if(roof || light>start.getLightFromBlocks() || site)
                options.add(new Option(new int[]{b.getX(),b.getY(),b.getZ()},roof,light,site));
        }
        return options.stream().sorted(Comparator.comparingInt(Option::score).reversed()).limit(5).toList();
    }
    static JsonObject describe(Player p,List<Option> options,TerrainActions terrain){
        Facts facts=assess(p);
        JsonObject info=JSON.toJsonTree(facts).getAsJsonObject();
        info.addProperty("level",facts.restrict() && facts.litCave(Work.rockRoof(p.getLocation().getBlock()))?"underground":facts.level());
        info.add("reasons",JSON.toJsonTree(facts.reasons()));
        var feet=p.getLocation().getBlock();
        boolean checked=loaded(feet);
        info.addProperty("enclosed",checked && TerrainActions.enclosed(feet));
        info.addProperty("shelterHere",checked && terrain.canShelter(p,feet));
        info.add("escapeOptions",JSON.toJsonTree(options));
        return info;
    }
}
