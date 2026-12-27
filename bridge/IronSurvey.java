package world.mineions;

import java.util.*;

/** A dry branch discourages returning to its landing, never collecting exposed ore. */
final class IronSurvey {
    record Point(int x,int y,int z){}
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
    // Favor wider chambers and useful elevation. A narrow man-made stair
    // with no side passage should not win merely because it is dark.
    static int score(int y,int drop,int distance,int exits,int sky){
        if(sky>=10 || exits<3 || distance<6 || drop< -3)return -1;
        return 100+20*exits+Math.min(32,drop)*3-Math.min(80,Math.abs(y-16))-distance/2;
    }
}
