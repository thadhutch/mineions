package world.mineions;

import java.util.*;

/** A walk back to a known entrance. The caller still validates each leg on live terrain. */
final class ReturnTrail<T> {
    private final List<T> walk=new ArrayList<>();
    private final Set<T> tried=new HashSet<>();
    void clear(){walk.clear();tried.clear();}
    void record(T at,boolean outdoors){
        if(outdoors)clear();
        else if(walk.isEmpty())return;
        int prior=walk.lastIndexOf(at);
        if(prior>=0){
            walk.subList(prior+1,walk.size()).clear();
            return;
        }
        // Keep the daylight anchor. Thin long walks instead of treating a
        // discarded entrance's nearest underground cell as a destination.
        if(walk.size()==192)walk.remove(1);
        walk.add(at);
    }
    List<T> checkpoints(){
        var options=new LinkedHashSet<T>();
        int last=walk.size()-1;
        if(last>0)for(int span:new int[]{16,8,4,1}){
            T target=walk.get(Math.max(0,last-span));
            if(!tried.contains(target))options.add(target);
        }
        return List.copyOf(options);
    }
    void started(T target){tried.add(target);}
}
