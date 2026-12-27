package world.mineions;

import com.google.gson.*;
import java.util.*;

/** Directed, unit-cost footsteps. Search never reads or loads Minecraft chunks. */
final class NavigationGraph {
    record Point(String world,int x,int y,int z) {
        boolean valid(){
            return world!=null && !world.isBlank() && world.length()<=64 &&
                Math.abs((long)x)<=30000000 && Math.abs((long)z)<=30000000 && y>=-2048 && y<=2047;
        }
        boolean reaches(Point b){
            return world.equals(b.world) && (Math.abs(x-b.x)+Math.abs(z-b.z)==1 && b.y-y<=1 && b.y-y>=-2 ||
                x==b.x && z==b.z && Math.abs(y-b.y)==1);
        }
    }
    private record Edge(Point from,Point to) {}
    private record Walk(Point from,Point to,long seen) {}
    private static final int LIMIT=4096;
    static final int MAX_STEPS=256;
    private static final long WEEK=604800000L;
    private final LinkedHashMap<Edge,Long> edges=new LinkedHashMap<>();
    private final Map<Point,Set<Point>> exits=new HashMap<>();
    private boolean dirty;
    private long nextPrune;

    NavigationGraph(String data,long now){
        if(data==null)return;
        try{
            Gson gson=new Gson();
            for(var row:JsonParser.parseString(data).getAsJsonArray()){
                Walk w=gson.fromJson(row,Walk.class);
                if(w==null || w.from==null || w.to==null || !w.from.valid() || !w.to.valid()
                    || !w.from.reaches(w.to) || w.seen>now || w.seen<=now-WEEK)continue;
                link(w.from,w.to,w.seen);
            }
            dirty=false;
        }catch(RuntimeException invalid){edges.clear();exits.clear();dirty=true;}
    }
    private void link(Point a,Point b,long now){
        Edge e=new Edge(a,b);
        Long last=edges.get(e);
        if(last!=null && now-last<60000)return;
        edges.remove(e);
        edges.put(e,now);
        exits.computeIfAbsent(a,k->new LinkedHashSet<>()).add(b);
        if(edges.size()>LIMIT)remove(edges.firstEntry().getKey());
        dirty=true;
    }
    void walked(Point a,Point b,long now){
        if(!a.reaches(b))return;
        link(a,b,now);
        if(b.reaches(a))link(b,a,now);
    }
    private void remove(Edge e){
        if(edges.remove(e)==null)return;
        Set<Point> set=exits.get(e.from);
        set.remove(e.to);
        if(set.isEmpty())exits.remove(e.from);
        dirty=true;
    }
    void closed(Point a,Point b){
        remove(new Edge(a,b));remove(new Edge(b,a));
    }
    boolean dirty(){return dirty;}
    String save(){
        return new Gson().toJson(edges.entrySet().stream()
            .map(e->new Walk(e.getKey().from,e.getKey().to,e.getValue())).toList());
    }
    void saved(){dirty=false;}
    // One breadth-first search can price every landmark in the current prompt.
    record Routes(Point start,Map<Point,Point> previous,Map<Point,Integer> steps){
        // A partial path is useful only if it closes the distance. Never
        // fabricate a connection between the frontier and the destination.
        Point approach(Point dest){
            Point best=start;
            for(Point p:steps.keySet()){
                if(!p.world.equals(dest.world))continue;
                int d=gap(p,dest),old=gap(best,dest);
                if(d<old || d==old && steps.get(p)<steps.get(best))best=p;
            }
            return best;
        }
        static int gap(Point a,Point b){
            return Math.abs(a.x-b.x)+Math.abs(a.y-b.y)+Math.abs(a.z-b.z);
        }
        List<Point> path(Point dest){
            if(!steps.containsKey(dest))return List.of();
            var result=new LinkedList<Point>();
            for(Point at=dest;!at.equals(start);at=previous.get(at))result.addFirst(at);
            return result;
        }
    }
    private void prune(long now){
        if(now>=nextPrune){
            for(Edge e:new ArrayList<>(edges.keySet()))if(edges.get(e)<=now-WEEK)remove(e);
            nextPrune=now+60000;
        }
    }
    Routes routes(Point start,long now){return routes(start,now,null);}
    Routes routes(Point start,long now,NavigationGraph partner){
        prune(now);
        if(partner!=null)partner.prune(now);
        var graphs=partner==null?List.of(this):List.of(this,partner);
        var prev=new HashMap<Point,Point>();
        var steps=new HashMap<Point,Integer>();
        var queue=new ArrayDeque<Point>();
        steps.put(start,0);queue.add(start);
        while(!queue.isEmpty()){
            Point a=queue.remove();
            int cost=steps.get(a)+1;
            if(cost>MAX_STEPS)continue;
            for(var graph:graphs)for(Point b:graph.exits.getOrDefault(a,Set.of())){
                if(steps.putIfAbsent(b,cost)!=null)continue;
                prev.put(b,a);queue.add(b);
            }
        }
        return new Routes(start,prev,steps);
    }
}
