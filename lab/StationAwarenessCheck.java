package world.mineions;

import com.google.gson.*;

/** Run with the compiled bridge and Paper libraries. No server or world is required. */
public final class StationAwarenessCheck {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static JsonObject json(String s){return JsonParser.parseString(s).getAsJsonObject();}
    public static void main(String[] args){
        var q=json("""
            {"inventory":{"RAW_IRON":4,"COAL":1},"stations":{}}
            """);
        var step=json("""
            {"action":"smelt","item":"RAW_IRON","count":16}
            """);
        var stations=q.getAsJsonObject("stations");
        check(StationAwareness.progress(q,step).contains("Finding furnace site"),"first placement");
        check(StationAwareness.progress(q,json("{\"action\":\"wood\"}")).isEmpty(),"unrelated step");
        var smith=json("""
            {"accessible":true,"input":{"item":"RAW_IRON","count":14},"output":{"item":"IRON_INGOT","count":2}}
            """);
        stations.add("smith",smith);
        StationAwareness.describe(smith,1200,75,200);
        check(smith.get("state").getAsString().equals("working"),"empty fuel slot while burning");
        check(smith.get("progressPercent").getAsInt()==37,"progress on current item");
        StationAwareness.describe(smith,1199,0,200);
        check(smith.get("state").getAsString().equals("working"),"start of next item");
        var gold=step.deepCopy();
        gold.addProperty("item","RAW_GOLD");
        check(!StationAwareness.progress(q,gold).contains("gold"),"different requested batch");
        String status=StationAwareness.progress(q,step);
        check(status.contains("14 raw iron") && status.contains("2 iron ingot"),"distinguish input from output");
        check(q.getAsJsonObject("inventory").get("RAW_IRON").getAsInt()==4,"do not fold inputs into inventory");
        StationAwareness.describe(smith,-1,71,200);
        check(StationAwareness.progress(q,step).contains("needs fuel"),"residual cook progress is not active fuel");
        check(smith.get("burnTicks").getAsInt()==0,"expired fuel");
        smith.remove("input");
        StationAwareness.describe(smith,100,100,0);
        check(smith.get("state").getAsString().equals("ready"),"output waiting");
        check(!StationAwareness.progress(q,gold).contains("gold"),"finished earlier batch");
        check(smith.get("progressPercent").getAsInt()==0,"zero duration");
        var kitchen=json("""
            {"accessible":false,"input":{"item":"PORKCHOP","count":2}}
            """);
        StationAwareness.describe(kitchen,100,70,200);
        stations.add("kitchen",kitchen);
        String both=StationAwareness.summary(q);
        check(both.contains("2 porkchop") && both.contains("2 iron ingot") && both.contains("out of reach"),"both stations");
        var cook=json("""
            {"action":"cook","item":"PORKCHOP","count":2}
            """);
        check(StationAwareness.progress(q,cook).startsWith("Cooking 2 porkchop"),"select correct furnace");
        stations.add("smith",json("{\"accessible\":false,\"state\":\"unloaded\"}"));
        check(!StationAwareness.summary(q).contains("iron"),"drop unavailable contents");
        check(StationAwareness.progress(q,step).contains("unloaded"),"unloaded status");
        System.out.println("Station awareness checks passed");
    }
}
