package world.mineions;

import java.util.List;

public final class ReturnTrailCheck {
    public static void main(String[] args){
        var trail=new ReturnTrail<Integer>();
        trail.record(4,false);trail.record(5,false);
        assert trail.checkpoints().isEmpty() : "no underground anchor";
        trail.record(0,true);
        for(int i=1;i<=5;i++)trail.record(i,false);
        assert trail.checkpoints().equals(List.of(0,1,4));
        trail.started(0);
        trail.record(2,false);
        assert trail.checkpoints().equals(List.of(1)) : "loop erased and attempted anchor excluded";
        trail.record(0,true);trail.record(1,false);
        assert trail.checkpoints().equals(List.of(0));
        for(int i=2;i<250;i++)trail.record(i,false);
        assert trail.checkpoints().getFirst()==233;
        trail.clear();
        assert trail.checkpoints().isEmpty();
        System.out.println("Daylight anchoring and backtracking checks passed");
    }
}
