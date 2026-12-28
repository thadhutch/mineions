package world.mineions;
import static world.mineions.Expedition.Stage.*;
import static world.mineions.Expedition.*;

public final class ExpeditionCheck {
    public static void main(String[] args){
        assert stage(false,true,8)==TOOLS;
        assert stage(true,false,8)==FOOD;
        assert stage(true,true,3)==LIGHT;
        assert stage(true,true,4)==SCOUT;
        assert follows(true,TOOLS,TOOLS,225);
        assert follows(false,TOOLS,FOOD,225);
        assert !follows(true,TOOLS,TOOLS,100);
        assert follows(false,FOOD,FOOD,100);
        assert follows(true,SCOUT,SCOUT,36);
        assert follows(true,LIGHT,FOOD,16);
        assert !follows(false,SCOUT,SCOUT,16);
        assert !follows(true,SCOUT,SCOUT,65*65);
        for(var a:Expedition.Stage.values())for(var b:Expedition.Stage.values())
            assert !(follows(true,a,b,100) && follows(false,b,a,100));
        System.out.println("Preparation order and partner roles passed");
    }
}
