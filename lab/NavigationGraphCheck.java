package world.mineions;

import world.mineions.NavigationGraph.Point;

public class NavigationGraphCheck {
    static Point point(int x,int z){return new Point("over",x,20,z);}
    static void check(boolean test,String label){if(!test)throw new AssertionError(label);}
    public static void main(String[] args){
        long now=1800000000000L;
        var g=new NavigationGraph(null,now);
        for(int x=0;x<300;x++)g.walked(point(x,0),point(x+1,0),now);
        var a=point(0,0);
        Point rung=new Point("over",0,21,0);
        g.walked(a,rung,now);
        check(g.routes(rung,now).path(a).size()==1,"vertical return");
        check(!a.reaches(new Point("over",0,22,0)),"no vertical gap");
        var b=point(48,0);
        var loaded=new NavigationGraph(g.save(),now);
        check(loaded.routes(b,now).path(a).size()==48,"return after restart");
        check(loaded.routes(a,now).path(point(257,0)).isEmpty(),"bounded walk");
        Point other=new Point("nether",0,20,1),floor=new Point("over",1,18,0);
        loaded.walked(a,other,now);
        loaded.walked(a,floor,now);
        check(loaded.routes(a,now).path(other).isEmpty(),"world isolation");
        check(loaded.routes(a,now).path(floor).size()==1,"descent");
        check(loaded.routes(floor,now).path(a).isEmpty(),"no two-block climb");
        loaded.closed(a,point(1,0));
        check(loaded.routes(b,now).path(a).isEmpty(),"cut link");
        var peer=new NavigationGraph(null,now);
        check(loaded.routes(b,now).approach(a).equals(point(1,0)),"nearest partial route");
        peer.walked(a,point(1,0),now);
        check(loaded.routes(b,now,peer).path(a).size()==48,"join teammate path");
        check(loaded.routes(b,now).path(a).isEmpty(),"separate persisted walks");
        check(loaded.routes(floor,now,peer).path(a).isEmpty(),"no invented uphill step");
        loaded.walked(a,point(0,1),now);
        loaded.walked(point(0,1),point(1,1),now);
        loaded.walked(point(1,1),point(1,0),now);
        check(loaded.routes(b,now).path(a).size()==50,"alternate route");
        check(new NavigationGraph(loaded.save(),now).routes(b,now).path(a).size()==50,"persist detour");
        check(loaded.routes(a,now+604800001).path(b).isEmpty(),"expiry");
        check(new NavigationGraph("{",now).routes(a,now).path(b).isEmpty(),"corrupt file");
        for(int x=0;x<2400;x++)g.walked(point(x,0),point(x+1,0),now);
        check(g.routes(a,now).path(b).isEmpty(),"evict oldest");
        System.out.println("Navigation graph checks passed");
    }
}
