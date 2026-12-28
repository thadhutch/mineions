package world.mineions;

import java.util.*;

/** A dry branch discourages returning to its landing, never collecting exposed ore. */
final class IronSurvey {
    record Point(int x,int y,int z){}
    private final List<Point> misses=new ArrayList<>();
    void foundIron(){misses.clear();}
    // Count actual inspected landings. Crossing another vertical level
    // or moving to a distant opening starts a fresh search.
    boolean unproductive(Point at){
        if(!misses.isEmpty()){
            Point first=misses.getFirst();
            long dx=(long)first.x-at.x,dz=(long)first.z-at.z;
            if(Math.abs(first.y-at.y)>8 || dx*dx+dz*dz>32*32)misses.clear();
        }
        if(!misses.contains(at))misses.add(at);
        if(misses.size()<3)return false;
        for(Point p:misses)record(p.x,p.y,p.z);
        misses.clear();
        return true;
    }
    static int potential(int base,int fresh,int rockFaces,int ironFaces,int pathLength){
        if(base<0)return -1;
        return base+Math.min(16,fresh)*3+Math.min(12,rockFaces)*4+
            Math.min(3,ironFaces)*200-Math.min(60,pathLength);
    }
    private final Deque<Point> dry=new ArrayDeque<>();
    void record(int x,int y,int z){
        if(dry.size()==8)dry.removeFirst();
        dry.addLast(new Point(x,y,z));
    }
    boolean dry(int x,int y,int z){
        for(Point p:dry){
            long dx=(long)p.x-x,dz=(long)p.z-z;
            if(Math.abs(p.y-y)<=8 && dx*dx+dz*dz<=144)return true;
        }
        return false;
    }
    List<Point> recent(){return List.copyOf(dry);}
    // Start with a spare pick and a full batch of torches. A miner already
    // inside can use the reserve before retracing the route for supplies.
    static final int ENTRY_LIGHTS=4;
    static boolean needsFuel(int lights,int coal,int charcoal){
        return lights<ENTRY_LIGHTS && coal==0 && charcoal==0;
    }
    static boolean supplied(boolean outside,boolean meal,int picks,int boards,int lights){
        return meal && boards>=6 && picks>=(outside?2:1) && lights>=(outside?ENTRY_LIGHTS:1);
    }
    static boolean allowedDig(String action,String vertical,int length){
        return switch(action){
            case "dig_staircase" -> !"down".equals(vertical);
            case "dig_tunnel" -> length<=3;
            default -> true;
        };
    }
    // Favor wider chambers and useful elevation. A narrow man-made stair
    // with no side passage should not win merely because it is dark.
    static int score(int y,int drop,int distance,int exits,int sky){
        if(sky>=10 || exits<3 || distance<6 || drop< -3)return -1;
        return 100+20*exits+Math.min(32,drop)*3-Math.min(80,Math.abs(y-16))-distance/2;
    }
}
