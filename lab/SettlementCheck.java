package world.mineions;

import java.nio.file.Files;
import java.util.Map;
import com.google.gson.JsonObject;
import static org.bukkit.Material.*;

public class SettlementCheck {
    public static void main(String[] args)throws Exception{
        assert SettlementMission.seedWithdrawal(0,1,17)==7;
        assert SettlementMission.seedWithdrawal(3,1,2)==2;
        assert SettlementMission.seedWithdrawal(8,0,17)==0;
        assert SettlementMission.seedWithdrawal(0,12,1)==0;
        var dir=Files.createTempDirectory("settlement");
        var mission=new SettlementMission(dir);
        var targets=Map.of(SPRUCE_LOG,10,COBBLESTONE,12);
        mission.begin("village","Two houses",targets);
        mission.assign("Alder","woodlot");
        mission.phase("settle",1);
        mission.receipt("Alder","woodlot",false,"out of reach");
        mission.checkpoint(5,Map.of("Alder",Map.of(SPRUCE_LOG,2),"Willow",Map.of(SPRUCE_LOG,1)),
            Map.of(SPRUCE_LOG,2),Map.of(SPRUCE_LOG,4,COBBLESTONE,15),Map.of("croft",1),Map.of("croft",3));
        var loaded=new SettlementMission(dir);
        loaded.begin("village","Two houses",targets);
        var obs=new JsonObject();loaded.observe(obs);
        var board=obs.getAsJsonObject("settlement");
        assert board.getAsJsonObject("remaining").size()==1;
        assert board.getAsJsonObject("remaining").get("SPRUCE_LOG").getAsInt()==1;
        assert !board.getAsJsonObject("receipts").getAsJsonObject("Alder").get("success").getAsBoolean();
        assert board.get("phase").getAsString().equals("settle");
        loaded.checkpoint(6,Map.of(),Map.of(),Map.of(),Map.of(),Map.of());
        loaded.observe(obs);
        assert obs.getAsJsonObject("settlement").get("remaining").getAsJsonObject().get("SPRUCE_LOG").getAsInt()==10;
        try{loaded.begin("other","wrong",targets);throw new AssertionError();}catch(IllegalStateException expected){}
        System.out.println("Checkpoint reload, fresh counts, assignment receipts and project isolation passed");
    }
}
