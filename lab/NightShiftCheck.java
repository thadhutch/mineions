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
    public static void main(String[] args){
        check(!NightShift.exposed(11999,15),"daylight");
        check(NightShift.exposed(12000,9),"dusk");
        check(!NightShift.exposed(16000,8),"underground work remains available");
        check(NightShift.exposed(23999,15),"last tick of night");
        check(!NightShift.exposed(0,15),"sunrise");
        var craft=step("craft");
        check(NightShift.permits("insert",List.of(craft,step("smelt"),step("inspect_inventory"))),"craft and smelt");
        check(!NightShift.permits("replace",List.of(craft)),"cannot replace the daytime objective");
        check(!NightShift.permits("insert",List.of()),"empty plan");
        check(!NightShift.permits("insert",Collections.nCopies(9,craft)),"oversize plan");
        for(String action:List.of("withdraw","cook","place_torch","equip","emergency_shelter","seal_entrance","scan_area"))
            check(NightShift.local(action),"local action "+action);
        for(String action:List.of("wood","iron","walk_to","dig_staircase","mine","mine_block","visit","climb",
                "build","approach_block","bridge_to","drop_item","explore","share","store","home","follow","unknown"))
            check(!NightShift.permits("insert",List.of(craft,step(action))),"unsafe suffix "+action);
        System.out.println("NightShift checks passed");
    }
}
