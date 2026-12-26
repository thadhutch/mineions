package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;

/** Local +Z points down the approach. A design is data, never a list of world edits. */
record Pavilion(String wood,String roof) {
    record Point(int x,int y,int z) {
        Point rotate(int turns){
            return switch(turns){
                case 0 -> this;
                case 1 -> new Point(-z,y,x);
                case 2 -> new Point(-x,y,-z);
                case 3 -> new Point(z,y,-x);
                default -> throw new IllegalArgumentException();
            };
        }
        boolean cap(){return y==3 && Math.abs(x)==1 && Math.abs(z)==1;}
        Point below(){return new Point(x,y-1,z);}
        List<Point> supports(){
            if(y!=3)return List.of(below());
            return List.of(below(),new Point(x-1,y,z),new Point(x+1,y,z),
                new Point(x,y,z-1),new Point(x,y,z+1));
        }
    }
    Pavilion {
        if(!Set.of("oak","spruce","birch","dark_oak","cherry","acacia","jungle","mangrove").contains(wood)
            || !roof.matches("[SP]{5}(/[SP]{5}){4}"))throw new IllegalArgumentException("Invalid pavilion");
    }
    static Pavilion read(JsonObject step){
        for(String key:List.of("wood","roof"))
            if(!step.getAsJsonPrimitive(key).isString())throw new IllegalArgumentException();
        return new Pavilion(step.get("wood").getAsString(),step.get("roof").getAsString());
    }
    Map<Point,String> blocks(){
        Map<Point,String> plan=new LinkedHashMap<>();
        String timber=wood.toUpperCase(Locale.ROOT);
        for(int y=0;y<3;y++)for(int z:new int[]{-1,1})for(int x:new int[]{-1,1})
            plan.put(new Point(x,y,z),y==0?"COBBLESTONE":timber+"_LOG");
        // Low stone seats at the back, keeping the central aisle open.
        for(int x:new int[]{-1,1})plan.put(new Point(x,0,-2),"COBBLESTONE");
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++)
            plan.put(new Point(x,3,z),roof.charAt((z+2)*6+x+2)=='S'?"COBBLESTONE":timber+"_PLANKS");
        return plan;
    }
    static Map<String,Integer> bill(Map<Point,String> remaining){
        Map<String,Integer> counts=new TreeMap<>();
        remaining.values().forEach(m->counts.merge(m,1,Integer::sum));
        return counts;
    }
    static Point assign(Map<Point,String> plan,Map<Point,String> remaining,Point claimed,Set<String> stock,boolean west){
        // A post blocks sight from below. Keep the sides open until every
        // cap is in place, or the last hole may be unreachable from grade.
        boolean framing=remaining.keySet().stream().anyMatch(Point::cap);
        Point fallback=null;
        for(var e:remaining.entrySet()){
            Point a=e.getKey();
            if(framing && a.y==3 && !a.cap())continue;
            if(a.equals(claimed)||!stock.contains(e.getValue()))continue;
            if(a.y>0 && a.supports().stream().noneMatch(b->plan.containsKey(b)&&!remaining.containsKey(b)))continue;
            if((a.x<0)==west)return a;
            if(fallback==null)fallback=a;
        }
        return fallback;
    }
}
