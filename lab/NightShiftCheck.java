package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;

/** Policy checks without spawning a Paper server. */
public final class NightShiftCheck {
    private static JsonObject step(String action){
        var step=new JsonObject();
        step.addProperty("action",action);
        return step;
    }
    private static void check(boolean value,String description){
        if(!value)throw new AssertionError(description);
    }
    private static boolean permits(String mode,List<JsonObject> plan){
        return NightShift.permits(mode,plan,List.of());
    }
    public static void main(String[] args){
        check(NightShift.deferWork("mine",false,true),"keep own pre-dusk seal until dawn");
        check(!NightShift.deferWork("mine",false,false),"continue ordinary underground work");
        check(!NightShift.deferWork("craft",false,true),"local crafting inside shelter");
        check(NightShift.deferWork("explore",true,false),"avoid exposed night travel");
        check(!NightShift.exposed(10999,15),"daylight");
        check(NightShift.exposed(12000,9),"dusk");
        check(!NightShift.exposed(16000,8),"underground work remains available");
        check(NightShift.exposed(23999,15),"last tick of night");
        check(!NightShift.exposed(0,15),"sunrise");
        check(new NightRisk.Facts(11000,15,0,20,20,0,false,false,false,0,false).level().equals("preparing"),"prepare before sundown");
        check(new NightRisk.Facts(15000,15,0,20,20,15,true,true,true,1,false).level().equals("travel"),"equipped travelers");
        check(new NightRisk.Facts(15000,15,8,20,20,7,true,false,false,0,false).level().equals("local"),"lit work");
        check(new NightRisk.Facts(15000,15,0,20,20,7,true,false,false,0,false).restrict(),"unlit work");
        check(new NightRisk.Facts(15000,15,0,20,20,15,true,true,true,2,false).restrict(),"outnumbered");
        check(new NightRisk.Facts(15000,15,12,20,20,15,true,true,true,1,true).restrict(),"creeper");
        check(new NightRisk.Facts(15000,15,12,10,20,15,true,true,true,0,false).restrict(),"injured");
        check(!new NightRisk.Facts(15000,0,0,20,20,0,false,false,false,0,false).restrict(),"night underground");
        var lip=new NightRisk.Facts(15000,12,8,20,20,0,true,false,true,0,false);
        check(lip.litCave(true) && !lip.litCave(false),"torchlight needs rock cover");
        check(!new NightRisk.Facts(15000,15,14,20,20,0,true,false,true,0,false).canEnterCave(),"open sky");
        check(!new NightRisk.Facts(15000,12,8,13,20,0,true,false,true,0,false).canEnterCave(),"recover first");
        check(!new NightRisk.Facts(15000,12,8,20,20,0,true,false,false,0,false).canEnterCave(),"no meal");
        check(!new NightRisk.Facts(15000,12,8,20,20,0,true,false,true,1,false).canEnterCave(),"hostile");
        var craft=step("craft");
        var site=new NightRisk.Option(new int[]{1,88,2},true,4,false);
        var options=List.of(site);
        check(NightShift.permits("insert",List.of(site.walk(),craft),options),"move to checked shelter");
        check(!NightShift.permits("insert",List.of(craft,site.walk()),options),"cannot chain moves");
        check(!NightShift.permits("insert",List.of(site.walk()),List.of()),"cannot choose arbitrary destination");
        check(permits("insert",List.of(craft,step("smelt"),step("inspect_inventory"))),"craft and smelt");
        check(!permits("replace",List.of(craft)),"cannot replace the daytime objective");
        check(!permits("insert",List.of()),"empty plan");
        check(!permits("insert",Collections.nCopies(9,craft)),"oversize plan");
        for(String action:List.of("withdraw","cook","place_torch","equip","emergency_shelter","seal_entrance","scan_area"))
            check(NightShift.local(action),"local action "+action);
        for(String action:List.of("wood","iron","walk_to","dig_staircase","mine","mine_block","visit","climb",
                "build","approach_block","bridge_to","drop_item","explore","share","store","home","follow","unknown"))
            check(!permits("insert",List.of(craft,step(action))),"unsafe suffix "+action);
        System.out.println("NightShift checks passed");
    }
}
