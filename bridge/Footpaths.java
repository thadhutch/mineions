package world.mineions;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import world.mineions.NavigationGraph.Point;

/** Learn connected walks and translate distant memories into short, checked legs. */
final class Footpaths {
    private final Mineions plugin;
    private final Path file;
    private final String name;
    private final NavigationGraph graph;
    private Block previous,leg;
    private long lastTick;
    private String destination;
    private static final int LEG=12;

    Footpaths(Mineions plugin,String name){
        this.plugin=plugin;this.name=name;
        file=plugin.getDataFolder().toPath().resolve("walks-"+name+".json");
        String data=null;
        try{
            if(Files.exists(file) && Files.size(file)<2000000)data=Files.readString(file);
        }catch(IOException e){plugin.getLogger().warning("Reading walks: "+e);}
        graph=new NavigationGraph(data,System.currentTimeMillis());
    }
    void flush(){
        if(!graph.dirty())return;
        Path tmp=file.resolveSibling(file.getFileName()+".tmp");
        try{
            Files.writeString(tmp,graph.save());
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            graph.saved();
        }catch(IOException e){plugin.getLogger().warning("Saving walks: "+e);}
    }
    static Point point(Block b){
        return new Point(b.getWorld().getUID().toString(),b.getX(),b.getY(),b.getZ());
    }
    static Point point(SpatialMemory.Site s){return new Point(s.world(),s.x(),s.y(),s.z());}
    private NavigationGraph peer(){return plugin.landmarks(plugin.partner(name)).paths.graph;}
    NavigationGraph.Routes routes(Block b){return graph.routes(point(b),System.currentTimeMillis(),peer());}
    private void close(Point from,Point to){graph.closed(from,to);peer().closed(from,to);}
    // Use known walks as a guide. Trail still validates each short leg and
    // may bypass broken edges. Actual movement records newly discovered links.
    Block approach(Block here,Block target){
        if(here.getWorld()!=target.getWorld())return null;
        var routes=routes(here);
        var path=routes.path(routes.approach(point(target)));
        Point last=point(here);
        Block end=null;
        for(int i=0;i<Math.min(LEG,path.size());i++){
            Point step=path.get(i);
            if(!here.getWorld().isChunkLoaded(step.x()>>4,step.z()>>4))break;
            Block b=here.getWorld().getBlockAt(step.x(),step.y(),step.z());
            if(!Ladders.stand(b)){close(last,step);break;}
            last=step;end=b;
        }
        return end;
    }

    void track(Player p){
        if(p.isDead() || !p.isOnGround() && !Ladders.rung(p.getLocation().getBlock()))return;
        Block feet=p.getLocation().getBlock();
        long now=System.currentTimeMillis();
        Block from=previous;
        boolean recent=now-lastTick<=2000;
        lastTick=now;
        if(feet.equals(from))return;
        previous=Ladders.stand(feet)?feet:null;
        if(previous==null || from==null || !recent || from.getWorld()!=p.getWorld() ||
            from.getLocation().distanceSquared(feet.getLocation())>16 ||
            !p.getWorld().isChunkLoaded(from.getX()>>4,from.getZ()>>4) || !Ladders.stand(from))return;
        // Sampling can skip a block on a stair or corner. Verify any gap locally.
        var steps=Trail.find(plugin,from,feet,0,new HashMap<>(),0,16);
        if(steps.size()>6)return;
        for(Block b:steps){
            graph.walked(point(from),point(b),now);
            from=b;
        }
    }
    void reset(){leg=null;destination=null;}
    boolean walk(Player p,Work w,SpatialMemory.Site site,boolean local){
        Block here=p.getLocation().getBlock();
        if(!site.id().equals(destination) || leg==null || leg.equals(here)){
            reset();
            Point target=point(site);
            var route=routes(here).path(target);
            if(route.isEmpty() && !local)return false;
            int count=Math.min(LEG,route.size());
            Point next=count==0?target:route.get(count-1);
            // A changed tunnel invalidates the old connection. Prefer a known
            // alternate. Otherwise let the local search try to bypass the gap.
            Point last=point(here);
            for(int i=0;i<count;i++){
                Point step=route.get(i);
                if(!p.getWorld().isChunkLoaded(step.x()>>4,step.z()>>4))return false;
                Block b=p.getWorld().getBlockAt(step.x(),step.y(),step.z());
                if(!Ladders.stand(b)){
                    close(last,step);
                    var alternate=routes(here).path(target);
                    if(!alternate.isEmpty())next=alternate.get(Math.min(LEG,alternate.size())-1);
                    else if(i==count-1 && count<route.size())next=route.get(count);
                    break;
                }
                last=step;
            }
            if(!p.getWorld().isChunkLoaded(next.x()>>4,next.z()>>4))return false;
            leg=p.getWorld().getBlockAt(next.x(),next.y(),next.z());
            destination=site.id();
        }
        if(!p.getWorld().isChunkLoaded(leg.getX()>>4,leg.getZ()>>4))return false;
        return w.walkToSite(p,leg);
    }
}
