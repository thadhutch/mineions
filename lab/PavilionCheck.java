package world.mineions;

import java.util.*;
import world.mineions.Pavilion.Point;

/** Offline scheduling regression. Run with the plugin classes and Gson on the classpath. */
public class PavilionCheck {
    public static void main(String[] args){
        Random random=new Random(17);
        for(int i=0;i<500;i++){
            StringJoiner roof=new StringJoiner("/");
            for(int row=0;row<5;row++){
                StringBuilder line=new StringBuilder();
                for(int x=0;x<5;x++)line.append(random.nextBoolean()?'S':'P');
                roof.add(line);
            }
            var plan=new Pavilion("oak",roof.toString()).blocks();
            var missing=new LinkedHashMap<>(plan);
            var stone=Set.of("COBBLESTONE");
            var wood=Set.of("OAK_LOG","OAK_PLANKS");
            while(!missing.isEmpty()){
                Point a=Pavilion.assign(plan,missing,null,stone,true);
                Point b=Pavilion.assign(plan,missing,a,wood,false);
                if(a==null&&b==null)throw new AssertionError("No legal assignment");
                Point target=b==null||a!=null&&random.nextBoolean()?a:b;
                if(target.equals(Pavilion.assign(plan,missing,target,Set.copyOf(plan.values()),true)))
                    throw new AssertionError("Duplicate claim");
                if(target.y()==3&&!target.cap()&&missing.keySet().stream().anyMatch(Point::cap))
                    throw new AssertionError("Enclosed post");
                if(target.y()>0&&target.supports().stream().noneMatch(p->plan.containsKey(p)&&!missing.containsKey(p)))
                    throw new AssertionError("Floating block");
                missing.remove(target);
            }
        }
        System.out.println("500 split-inventory canopy schedules passed");
    }
}
