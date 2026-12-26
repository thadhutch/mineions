package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

/** Small, short-lived observations for the next Opus decision. */
final class Perception {
    private final Mineions plugin;
    private final Deque<JsonObject> recent=new ArrayDeque<>();
    Perception(Mineions plugin){this.plugin=plugin;}
    void remember(Player p,String action,String result){
        var row=new JsonObject();
        row.addProperty("action",action);
        row.addProperty("from",plugin.coords(p.getLocation()));
        row.addProperty("time",System.currentTimeMillis());
        row.addProperty("result",result.substring(0,Math.min(result.length(),1000)));
        recent.addLast(row);
        if(recent.size()>3)recent.removeFirst();
    }
    void prompt(JsonObject request){
        recent.removeIf(r->System.currentTimeMillis()-r.get("time").getAsLong()>90000);
        if(!recent.isEmpty())request.add("inspections",new Gson().toJsonTree(recent));
    }
    private static String xyz(Block b){return "["+b.getX()+","+b.getY()+","+b.getZ()+"]";}
    private static String describe(Block b){return b.getType()+" "+xyz(b);}
    private static Block ray(Player p,Vector delta,double distance){
        if(delta.lengthSquared()<1e-6)return null;
        var hit=p.getWorld().rayTraceBlocks(p.getEyeLocation(),delta,distance,FluidCollisionMode.ALWAYS,true);
        return hit==null?null:hit.getHitBlock();
    }
    private static boolean visible(Player p,Block b){
        var d=b.getLocation().add(.5,.5,.5).subtract(p.getEyeLocation()).toVector();
        double len=d.length();
        if(len>12)return false;
        Block hit=ray(p,d,len);
        return hit==null || hit.equals(b);
    }
    private static String scan(Player p,int radius,String material){
        Block feet=p.getLocation().getBlock();
        Set<Block> seen=new LinkedHashSet<>();
        if(material==null){
            // Fixed-budget panorama with floor, walls and ceiling samples.
            for(double pitch:new double[]{-.9,-.35,0,.45,1.2})for(int i=0;i<16;i++){
                double a=i*Math.PI/8;
                Block b=ray(p,new Vector(Math.sin(a),pitch,Math.cos(a)),radius);
                if(b!=null)seen.add(b);
            }
        }else{
            Material wanted=Material.getMaterial(material);
            int rays=0;
            outer:for(int r=1;r<=radius;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
                if(!p.getWorld().isChunkLoaded((feet.getX()+x)>>4,(feet.getZ()+z)>>4))continue;
                for(int y=-r;y<=r;y++){
                    if(Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z)))!=r || x*x+y*y+z*z>radius*radius)continue;
                    Block b=feet.getRelative(x,y,z);
                    if(b.getType()!=wanted)continue;
                    if(++rays>96 || seen.size()>=12)break outer;
                    if(visible(p,b))seen.add(b);
                }
            }
        }
        return seen.isEmpty()?"No matching visible blocks in sample":
            String.join(", ",seen.stream().limit(28).map(Perception::describe).toList());
    }
    private static String entities(Player p,String type){
        List<String> rows=new ArrayList<>();
        for(Entity e:p.getNearbyEntities(12,8,12)){
            if(!(e instanceof LivingEntity) || !e.isValid() || e.isDead() || e.isInvisible() ||
                    !p.hasLineOfSight(e) || e instanceof Player other && !p.canSee(other))continue;
            if(!type.equals("ALL") && !(type.equals("HOSTILE") && e instanceof Enemy) && !type.equals(e.getType().name()))continue;
            rows.add(e.getType()+" "+xyz(e.getLocation().getBlock())+(e instanceof Enemy?" "+e.getUniqueId():""));
            if(rows.size()>=10)break;
        }
        return rows.isEmpty()?"No visible matching entities":String.join(", ",rows);
    }
    String read(Player p,JsonObject step){
        String action=step.get("action").getAsString();
        String result=switch(action){
            case "inspect_inventory" -> {
                var counts=new TreeMap<String,Integer>();
                for(var i:p.getInventory().getContents())if(i!=null && !i.isEmpty())counts.merge(i.getType().name(),i.getAmount(),Integer::sum);
                yield "held="+p.getInventory().getItemInMainHand().getType()+" including equipped "+counts;
            }
            case "scan_area" -> scan(p,step.get("radius").getAsInt(),null);
            case "find_blocks" -> scan(p,8,step.get("material").getAsString());
            case "find_entities" -> entities(p,step.get("type").getAsString());
            case "inspect_direction" -> {
                var face=org.bukkit.block.BlockFace.valueOf(step.get("direction").getAsString().toUpperCase(Locale.ROOT));
                Block b=ray(p,face.getDirection(),12);
                yield b==null?"No solid hit within 12 blocks":describe(b);
            }
            case "inspect_block","inspect_route" -> {
                var pos=step.getAsJsonArray("position");
                Block b=p.getWorld().getBlockAt(pos.get(0).getAsInt(),pos.get(1).getAsInt(),pos.get(2).getAsInt());
                if(action.equals("inspect_block")){
                    if(!visible(p,b))yield "Out of sight "+xyz(b);
                    yield describe(b)+" light="+b.getLightLevel()+" protected="+(plugin.camp(b)||plugin.placed(b)||plugin.reserved(b));
                }
                Block here=p.getLocation().getBlock();
                if(b.equals(here))yield "Already at "+xyz(b);
                var route=Trail.find(plugin,here,b,0,new HashMap<>(),0);
                yield route.isEmpty()?"No local walking path to "+xyz(b):
                    "Walking steps="+route.size()+" first="+xyz(route.getFirst())+" destination="+xyz(b);
            }
            default -> throw new IllegalArgumentException("Unknown inspection");
        };
        remember(p,action,result);
        return "OK "+action+" "+result.substring(0,Math.min(result.length(),150));
    }
}
