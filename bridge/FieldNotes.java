package world.mineions;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Coordinates of a safe viewing stance, with the observed block in evidence. */
final class FieldNotes {
    private final Mineions plugin;
    private final String name;
    private final Path path;
    private final SpatialMemory sites;
    final Footpaths paths;
    private static final Set<String> VISIT=Set.of("surface","waypoint","wood","iron","coal","bench","furnace");
    private long nextSave;
    private boolean retrySave;
    private final Map<String,Long> failedRoutes=new HashMap<>();

    void avoid(String id){
        long now=System.currentTimeMillis();
        failedRoutes.values().removeIf(until->until<=now);
        failedRoutes.put(id,now+60000);
    }

    FieldNotes(Mineions plugin,String name){
        this.plugin=plugin;this.name=name;
        paths=new Footpaths(plugin,name);
        path=plugin.getDataFolder().toPath().resolve("sites-"+name+".json");
        String saved=null;
        try{
            if(Files.exists(path) && Files.size(path)<=512000)saved=Files.readString(path);
        }catch(IOException e){plugin.getLogger().warning("Reading landmarks: "+e);}
        sites=new SpatialMemory(saved);
    }
    void flush(){
        paths.flush();
        if(!sites.dirty()&&!retrySave)return;
        Path temp=path.resolveSibling(path.getFileName()+".tmp");
        try{
            Files.writeString(temp,sites.save());
            Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            retrySave=false;
        }catch(IOException e){retrySave=true;plugin.getLogger().warning("Saving landmarks: "+e);}
    }
    private static String world(Player p){return p.getWorld().getUID().toString();}
    void mark(Player p,String kind,String evidence){
        Block b=p.getLocation().getBlock();
        sites.remember(world(p),b.getX(),b.getY(),b.getZ(),kind,evidence);
    }
    private static String evidence(Block b){
        return b.getType().name()+" "+b.getX()+" "+b.getY()+" "+b.getZ();
    }
    void broken(Block b){
        String k=kind(b.getType());
        if(k!=null)sites.forgetEvidence(b.getWorld().getUID().toString(),k,evidence(b));
    }
    private static String kind(Material m){
        return switch(m){
            case CRAFTING_TABLE -> "bench";
            case FURNACE -> "furnace";
            case COAL_ORE,DEEPSLATE_COAL_ORE -> "coal";
            case IRON_ORE,DEEPSLATE_IRON_ORE -> "iron";
            case LAVA -> "lava";
            default -> Tag.LOGS.isTagged(m)?"wood":null;
        };
    }
    private static boolean visible(Player p,Block b){
        Location eye=p.getEyeLocation();
        var delta=b.getLocation().add(.5,.5,.5).subtract(eye).toVector();
        if(delta.lengthSquared()>30.25 || delta.lengthSquared()<.01)return false;
        var hit=p.getWorld().rayTraceBlocks(eye,delta,5.5,FluidCollisionMode.ALWAYS,true);
        return hit!=null && b.equals(hit.getHitBlock());
    }
    void sample(Player p){
        long now=System.currentTimeMillis();
        if(now>=nextSave){flush();nextSave=now+30000;}
        Block feet=p.getLocation().getBlock();
        if(!p.isOnGround() || !Work.safe(feet))return;
        String key=world(p);
        int x=feet.getX(),y=feet.getY(),z=feet.getZ();
        String type=Work.openGround(feet)?"surface":"waypoint";
        var closest=sites.nearby(key,x,y,z,type,1);
        if(closest.isEmpty() || distanceSquared(feet,closest.getFirst())>=36 || distanceSquared(feet,closest.getFirst())==0)
            mark(p,type,"walked here");
        // At most one visible example per kind. No buried ore or remote chunk scans.
        Set<String> seen=new HashSet<>();
        int rays=0;
        for(int r=1;r<=4;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(!p.getWorld().isChunkLoaded((x+dx)>>4,(z+dz)>>4))continue;
            for(int dy=-1;dy<=3;dy++){
                if(Math.max(1,Math.max(Math.abs(dx),Math.max(Math.abs(dz),Math.abs(dy-1))))!=r)continue;
                Block b=feet.getRelative(dx,dy,dz);
                String k=kind(b.getType());
                if(k==null || seen.contains(k))continue;
                if(++rays>24)return;
                if(!visible(p,b))continue;
                seen.add(k);
                String evidence=evidence(b);
                var nearby=sites.nearby(key,x,y,z,k,1);
                if(!nearby.isEmpty() && distanceSquared(feet,nearby.getFirst())>0 && distanceSquared(feet,nearby.getFirst())<16
                        && nearby.getFirst().evidence().equals(evidence))continue;
                mark(p,k,evidence);
                if(Set.of("iron","coal","wood","bench","furnace").contains(k))
                    plugin.landmarks(plugin.partner(name)).mark(p,k,evidence);
            }
        }
    }
    private static double distanceSquared(Block b,SpatialMemory.Site s){
        double x=b.getX()-s.x(),y=b.getY()-s.y(),z=b.getZ()-s.z();
        return x*x+y*y+z*z;
    }
    private boolean eligible(SpatialMemory.Site s){
        return s!=null && failedRoutes.getOrDefault(s.id(),0L)<=System.currentTimeMillis()
            && VISIT.contains(s.kind());
    }
    private boolean local(Player p,SpatialMemory.Site s){
        return distanceSquared(p.getLocation().getBlock(),s)<=1600
            && p.getWorld().isChunkLoaded(s.x()>>4,s.z()>>4);
    }
    // Follow only an already recorded connection. Revalidate the next leg
    // against live blocks in Trail before committing the miner to it.
    Block exitLeg(Block here){
        var routes=paths.routes(here);
        for(var site:sites.nearby(here.getWorld().getUID().toString(),here.getX(),here.getY(),here.getZ(),"surface",16)){
            if(!eligible(site))continue;
            var steps=routes.path(Footpaths.point(site));
            if(steps.isEmpty())continue;
            var leg=steps.get(Math.min(12,steps.size())-1);
            if(!here.getWorld().isChunkLoaded(leg.x()>>4,leg.z()>>4))continue;
            Block end=here.getWorld().getBlockAt(leg.x(),leg.y(),leg.z());
            if(steps.size()<=12 && !Work.openGround(end)){avoid(site.id());continue;}
            if(Ladders.stand(end))return end;
        }
        return null;
    }
    boolean allowed(Player p,String id){
        if(p==null)return false;
        var s=sites.find(world(p),id);
        return eligible(s) && (local(p,s) ||
            paths.routes(p.getLocation().getBlock()).steps().containsKey(Footpaths.point(s)));
    }
    void prompt(Player p,JsonObject request,String goal){
        Block b=p.getLocation().getBlock();
        request.addProperty("world",world(p));
        var rows=sites.observation(world(p),b.getX(),b.getY(),b.getZ(),goal,8);
        var routes=paths.routes(b);
        request.addProperty("reachableWalkPositions",routes.steps().size());
        for(var row:rows){
            var site=row.getAsJsonObject();
            var s=sites.find(world(p),site.get("id").getAsString());
            if(!eligible(s)){site.remove("id");continue;}
            Integer steps=routes.steps().get(Footpaths.point(s));
            if(steps!=null)site.addProperty("walkSteps",steps);
            else {
                var target=Footpaths.point(s);
                var near=routes.approach(target);
                site.addProperty("route",local(p,s)?"local search":"disconnected");
                site.addProperty("gap",NavigationGraph.Routes.gap(near,target));
                if(!near.equals(routes.start()))site.addProperty("approach",near.x()+" "+near.y()+" "+near.z());
                if(!local(p,s))site.remove("id");
            }
        }
        request.add("landmarks",rows);
    }
    private boolean confirmed(Player p,SpatialMemory.Site s){
        if(s.kind().equals("waypoint"))return true;
        if(s.kind().equals("surface"))return Work.openGround(p.getLocation().getBlock());
        Block b=observedBlock(p,s);
        return b!=null && visible(p,b);
    }
    private Block observedBlock(Player p,SpatialMemory.Site s){
        String[] parts=s.evidence().split(" ");
        if(parts.length!=4)return null;
        try{
            int x=Integer.parseInt(parts[1]),y=Integer.parseInt(parts[2]),z=Integer.parseInt(parts[3]);
            if(Math.abs((long)x-s.x())>4 || Math.abs((long)y-s.y())>3 || Math.abs((long)z-s.z())>4 ||
                    !p.getWorld().isChunkLoaded(x>>4,z>>4))return null;
            Block b=p.getWorld().getBlockAt(x,y,z);
            return parts[0].equals(b.getType().name()) && s.kind().equals(kind(b.getType()))?b:null;
        }catch(NumberFormatException bad){return null;}
    }
    List<Block> nearbyIron(Player p){
        Block b=p.getLocation().getBlock();
        return sites.nearby(world(p),b.getX(),b.getY(),b.getZ(),"iron",12).stream()
            .filter(s->local(p,s)).map(s->observedBlock(p,s)).filter(Objects::nonNull).distinct().toList();
    }
    String visit(Player p,Work w,String id){
        var s=sites.find(world(p),id);
        if(!eligible(s))return "Landmark expired or temporarily unavailable";
        Block goal=p.getLocation().getBlock();
        // An ore sighting may have been made from a ledge that no longer
        // connects. A new safe viewpoint with a verified sightline suffices.
        if(s.kind().equals("iron") && Work.safe(goal) && confirmed(p,s))
            return "Reached iron at "+plugin.coords(goal.getLocation());
        if(distanceSquared(goal,s)!=0)
            return paths.walk(p,w,s,local(p,s))?null:"No safe walking route to "+s.kind();
        if(Work.safe(goal) && confirmed(p,s))return "Reached "+s.kind()+" at "+plugin.coords(goal.getLocation());
        sites.forget(s.world(),s.x(),s.y(),s.z(),s.kind());
        return "Cannot confirm "+s.kind()+" here anymore";
    }
}
