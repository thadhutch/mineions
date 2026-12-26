package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import world.mineions.Pavilion.Point;

/** One shared, immutable survey. Progress is always reconstructed from loaded blocks. */
final class Builder {
    private record Site(UUID world,int x,int y,int z,int turns,Pavilion design) {
        Block at(World w,Point local){
            Point a=local.rotate(turns);
            return w.getBlockAt(x+a.x(),y+a.y(),z+a.z());
        }
        boolean contains(Block b){
            return world.equals(b.getWorld().getUID()) && Math.abs(b.getX()-x)<=3 &&
                Math.abs(b.getZ()-z)<=3 && b.getY()>=y-1 && b.getY()<=y+4;
        }
    }
    private static final Gson JSON=new Gson();
    private final Mineions plugin;
    private Site site;
    private boolean invalid;
    private Map<Point,String> plan;
    private final Map<String,Integer> waitingSince=new HashMap<>();
    private final Map<String,Claim> claims=new HashMap<>();
    private static final class Claim {
        final Point point;
        int expires,attempts,age;
        Claim(Point point){this.point=point;}
    }
    Builder(Mineions plugin){
        this.plugin=plugin;
        String saved=plugin.getConfig().getString("pavilion.v1");
        if(saved!=null)try{
            site=JSON.fromJson(saved,Site.class);
            Objects.requireNonNull(site.world);
            new Point(0,0,0).rotate(site.turns);
            plan=site.design.blocks();
        }catch(RuntimeException bad){
            invalid=true;site=null;
            plugin.getLogger().warning("Invalid saved pavilion. Construction disabled.");
        }
    }
    boolean reserved(Block b){return site!=null && site.contains(b);}
    void release(String name){claims.remove(name);waitingSince.remove(name);}
    private static boolean loaded(World w,int x,int z){
        // Work.safe also inspects neighbors.
        for(int dx:new int[]{-4,4})for(int dz:new int[]{-4,4})
            if(!w.isChunkLoaded((x+dx)>>4,(z+dz)>>4))return false;
        return true;
    }
    private boolean clear(Block feet){
        Block floor=feet.getRelative(0,-1,0);
        switch(floor.getType()){
            case GRASS_BLOCK,DIRT,STONE,ANDESITE,GRANITE,DIORITE,COARSE_DIRT,PODZOL -> {}
            default -> {return false;}
        }
        if(feet.getLightFromSky()<12 || !feet.getWorld().getWorldBorder().isInside(feet.getLocation()) ||
            !Work.safe(feet))return false;
        for(int y=-1;y<=4;y++){
            Block b=feet.getRelative(0,y,0);
            if(plugin.placed(b)||plugin.camp(b)||plugin.reserved(b)||y>=0&&!b.getType().isAir())return false;
        }
        return true;
    }
    private Site survey(Player p,Pavilion design){
        Location h=plugin.home();
        if(h==null)h=p.getLocation();
        World w=p.getWorld();
        if(h.getWorld()!=w || h.distanceSquared(p.getLocation())>24*24)return null;
        Site best=null;
        double score=Double.MAX_VALUE;
        // Cache column checks across overlapping plots. Prefer entrances facing home.
        Map<Block,Boolean> columns=new HashMap<>();
        for(int dy:new int[]{0,1,-1})for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++){
            int x=h.getBlockX()+dx,y=h.getBlockY()+dy,z=h.getBlockZ()+dz;
            if(y<=w.getMinHeight()||y+4>=w.getMaxHeight()||!loaded(w,x,z))continue;
            boolean ok=true;
            for(int i=-2;i<=2&&ok;i++)for(int j=-2;j<=2&&ok;j++)
                ok=columns.computeIfAbsent(w.getBlockAt(x+i,y,z+j),this::clear);
            if(!ok)continue;
            for(int turns=0;turns<4;turns++){
                Site s=new Site(w.getUID(),x,y,z,turns,design);
                Block entry=s.at(w,new Point(0,0,3));
                double cost=entry.getLocation().distanceSquared(h)+dy*dy*4;
                if(cost>=score)continue;
                boolean open=true;
                for(int i=-1;i<=1;i++)
                    if(!columns.computeIfAbsent(s.at(w,new Point(i,0,3)),this::clear))open=false;
                if(open){score=cost;best=s;}
            }
        }
        return best;
    }
    private String inspect(World w,Map<Point,String> missing){
        if(w==null||!site.world.equals(w.getUID())||!loaded(w,site.x,site.z))return "Return to the loaded pavilion site";
        for(var e:plan.entrySet()){
            Block b=site.at(w,e.getKey());
            if(b.getType().name().equals(e.getValue()))continue;
            if(!b.getType().isAir()||plugin.placed(b)||plugin.camp(b))
                return "Protected or changed block at "+plugin.coords(b.getLocation());
            missing.put(e.getKey(),e.getValue());
        }
        for(int z=-2;z<=3;z++){
            Block aisle=site.at(w,new Point(0,0,z));
            if(!Work.safe(aisle))return "Unsafe pavilion aisle at "+plugin.coords(aisle.getLocation());
        }
        for(Point a:plan.keySet())if(a.y()==0){
            Block base=site.at(w,a.below());
            if(!base.getType().isOccluding()||base.getType().hasGravity()||plugin.placed(base)||plugin.camp(base))
                return "Pavilion foundation changed at "+plugin.coords(base.getLocation());
        }
        return null;
    }
    void observe(JsonObject q){
        if(site==null)return;
        JsonObject report=JSON.toJsonTree(site).getAsJsonObject();
        report.getAsJsonObject("design").addProperty("action","pavilion");
        Map<Point,String> missing=new LinkedHashMap<>();
        String issue=inspect(Bukkit.getWorld(site.world),missing);
        if(issue==null)report.add("remaining",JSON.toJsonTree(Pavilion.bill(missing)));
        else report.addProperty("blocked",issue);
        report.add("total",JSON.toJsonTree(Pavilion.bill(plan)));
        JsonObject assignments=new JsonObject();
        claims.forEach((name,c)->{if(c.expires>Bukkit.getCurrentTick())assignments.add(name,JSON.toJsonTree(c.point));});
        report.add("assignments",assignments);
        q.add("pavilion",report);
    }
    String tick(String name,Player p,Work w,Pavilion design){
        if(invalid)return "Invalid saved pavilion";
        if(site==null){
            site=survey(p,design);
            if(site==null)return "Need a clear level 5x5 plot and approach near home in daylight";
            plan=design.blocks();
            plugin.getConfig().set("pavilion.v1",JSON.toJson(site));
            plugin.saveConfig();
        }
        if(!site.design.equals(design))return "Join the saved pavilion design";
        World world=p.getWorld();
        Map<Point,String> missing=new LinkedHashMap<>();
        String issue=inspect(world,missing);
        if(issue!=null)return issue;
        if(missing.isEmpty())return "Verified pavilion at "+plugin.coords(site.at(world,new Point(0,0,3)).getLocation());
        int now=Bukkit.getCurrentTick();
        Set<String> stock=new HashSet<>();
        for(var item:p.getInventory().getStorageContents())if(item!=null&&!item.isEmpty())
            stock.add(item.getType().name());
        claims.entrySet().removeIf(e->e.getValue().expires<=now||!missing.containsKey(e.getValue().point));
        Claim other=claims.get(plugin.partner(name)),mine=claims.get(name);
        if(mine==null||!stock.contains(missing.get(mine.point))){
            Point next=Pavilion.assign(plan,missing,other==null?null:other.point,stock,name.equals("Alder"));
            if(next==null){
                claims.remove(name);
                // A partner can be between claims or just starting their first turn.
                // Bound the wait even if both are missing the next material.
                int grace=plugin.building(plugin.partner(name),design)?100:40;
                if(now-waitingSince.computeIfAbsent(name,k->now)<grace)return null;
                return "Need supplies for supported placements. Remaining "+Pavilion.bill(missing);
            }
            waitingSince.remove(name);
            claims.put(name,mine=new Claim(next));
        }
        mine.expires=now+40;
        Point a=mine.point;
        Block target=site.at(world,a);
        if(++mine.age>100 || mine.attempts>=9)return "Cannot reach pavilion block at "+plugin.coords(target.getLocation());
        // Try from the current position first, then the open aisle and alternate sides.
        Block support=null;
        for(Point b:a.supports()){
            if(a.y()>0 && (!plan.containsKey(b)||missing.containsKey(b)))continue;
            Block adjacent=site.at(world,b);
            if(adjacent.getType().isOccluding()){support=adjacent;break;}
        }
        if(support==null)return "Missing pavilion support";
        if(p.isOnGround() && Work.safe(p.getLocation().getBlock()) &&
            plugin.placeOwned(p,target,Material.valueOf(missing.get(a)),support)){
            waitingSince.remove(plugin.partner(name));
            release(name);w.release();return null;
        }
        int side=a.x()<0?-1:1;
        int z=Math.clamp(a.z(),-1,1);
        Point[] stands={new Point(0,0,z),new Point(2*side,0,z),new Point(side,0,0),
            new Point(0,0,0),new Point(0,0,-z),new Point(2*side,0,0),
            new Point(-side,0,0),new Point(0,0,2),new Point(-2*side,0,z)};
        Block stand=site.at(world,stands[mine.attempts]);
        if(!Work.safe(stand)||p.getLocation().getBlock().equals(stand)||!w.approach(p,stand,.45))mine.attempts++;
        return null;
    }
}
