package world.mineions;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;

/** Shared project state. A receipt or a checkpoint never creates items. */
final class SettlementMission {
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    private JsonObject state;
    SettlementMission(Path dir){
        file=dir.resolve("settlement.json");
        if(Files.exists(file))try{
            var saved=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if(saved.get("version").getAsInt()!=1)throw new IOException("unknown mission version");
            state=saved;
        }catch(IOException|RuntimeException error){
            throw new IllegalStateException("Cannot read "+file,error);
        }
    }
    void begin(String id,String goal,Map<Material,Integer> targets){
        if(state!=null){
            if(!state.get("id").getAsString().equals(id)||!state.get("targets").equals(JSON.toJsonTree(targets)))
                throw new IllegalStateException("Different settlement already recorded");
            return;
        }
        state=new JsonObject();state.addProperty("version",1);state.addProperty("id",id);
        state.addProperty("goal",goal);state.add("targets",JSON.toJsonTree(targets));
        state.add("assignments",new JsonObject());state.add("receipts",new JsonObject());
        state.add("history",new JsonArray());phase("gear",0);
    }
    void phase(String stage,int tick){
        if(state.has("phase")&&state.get("phase").getAsString().equals(stage))return;
        state.addProperty("phase",stage);
        state.getAsJsonArray("history").add(tick+" "+stage);
        save();
    }
    void assign(String name,String task){
        var jobs=state.getAsJsonObject("assignments");
        if(!jobs.has(name)||!jobs.get(name).getAsString().equals(task))jobs.addProperty(name,task);
    }
    void receipt(String name,String task,boolean success,String message){
        if(state==null||!state.getAsJsonObject("assignments").has(name))return;
        state.getAsJsonObject("receipts").add(name,JSON.toJsonTree(Map.of("task",task,"success",success,"detail",message)));
        save();
    }
    static Map<Material,Integer> contents(Inventory bag){
        Map<Material,Integer> items=new TreeMap<>();
        for(var s:bag.getStorageContents())if(s!=null&&!s.isEmpty())items.merge(s.getType(),s.getAmount(),Integer::sum);
        return items;
    }
    static int seedWithdrawal(int plots,int carried,int stored){
        return Math.min(stored,Math.max(0,8-plots-carried));
    }
    static int missing(int target,int packed,int stored,int committed){
        return Math.max(0,target-packed-stored-committed);
    }
    void checkpoint(int tick,Map<String,Map<Material,Integer>> packs,Map<Material,Integer> stock,
                    Map<Material,Integer> committed,Map<String,Integer> placed,Map<String,Integer> total){
        var needs=new TreeMap<Material,Integer>();
        for(var entry:state.getAsJsonObject("targets").entrySet()){
            Material m=Material.valueOf(entry.getKey());
            int carried=packs.values().stream().mapToInt(b->b.getOrDefault(m,0)).sum();
            int gap=missing(entry.getValue().getAsInt(),carried,stock.getOrDefault(m,0),committed.getOrDefault(m,0));
            if(gap>0)needs.put(m,gap);
        }
        state.addProperty("tick",tick);state.add("packs",JSON.toJsonTree(packs));
        state.add("stock",JSON.toJsonTree(stock));state.add("committed",JSON.toJsonTree(committed));
        state.add("remaining",JSON.toJsonTree(needs));state.add("placed",JSON.toJsonTree(placed));
        state.add("total",JSON.toJsonTree(total));save();
    }
    void observe(JsonObject observation){
        if(state==null)return;
        var view=state.deepCopy();
        view.remove("history");view.remove("targets");view.remove("committed");
        observation.add("settlement",view);
    }
    private void save(){
        try{
            Path tmp=file.resolveSibling("settlement.json.tmp");
            Files.writeString(tmp,JSON.toJson(state));
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }catch(IOException ex){throw new IllegalStateException("Cannot checkpoint settlement",ex);}
    }
}
