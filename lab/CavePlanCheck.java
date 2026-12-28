package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;

public final class CavePlanCheck {
    private static List<JsonObject> steps(String... actions){
        var list=new ArrayList<JsonObject>();
        for(String a:actions){
            var step=new JsonObject();
            step.addProperty("action",a);
            if(a.equals("coal"))step.addProperty("count",8);
            list.add(step);
        }
        return list;
    }
    public static void main(String[] args){
        var plan=steps("visit","coal","stone","mine");
        Planner.skipCoalQuota(plan,true);
        assert plan.equals(steps("visit","stone","mine"));
        plan=steps("stone","coal","mine");
        Planner.skipCoalQuota(plan,false);
        assert plan.equals(steps("stone","coal","mine"));
        Planner.skipCoalQuota(plan,true);
        assert plan.equals(steps("stone","mine"));
        for(String a:List.of("share","smelt","craft")){
            plan=steps("coal",a,"mine");
            Planner.skipCoalQuota(plan,true);
            assert plan.equals(steps("coal",a,"mine"));
        }
        plan=steps("coal","craft","iron","mine");
        plan.get(1).addProperty("recipe","minecraft:torch");
        Planner.skipCoalQuota(plan,false);
        assert plan.size()==4;
        Planner.skipCoalQuota(plan,true);
        assert plan.equals(steps("iron","mine"));
        plan=steps("coal");
        Planner.skipCoalQuota(plan,true);
        assert plan.equals(steps("coal"));
        System.out.println("Cave mining prerequisites passed");
    }
}
