package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import com.google.gson.*;
import static org.bukkit.Material.*;

/** Single project order. Keep the same players, packs, world and inventory through every phase. */
final class MissionRun {
    final Expedition e;
    final Project project;
    final Mineions plugin;
    final Map<Block,String> owners=new HashMap<>();
    final Map<String,Integer> total=new TreeMap<>();
    final Map<String,String> chores=Map.of("Willow","farm","Alder","woodlot");
    boolean building,started,finished;
    int startedAt,maintenance;
    int seedOrder;
    int handoffAt=-6000;
    String delivering;
    final Set<String> running=new HashSet<>();
    MissionRun(Expedition e)throws Exception{
        this.e=e;project=e.project;plugin=e.plugin;
        plugin.setHome(project.camp.getLocation());
        for(var h:e.hands){
            for(var elem:e.read(h.house).getAsJsonArray("cells")){
                var cell=elem.getAsJsonObject();
                if(cell.has("natural")&&cell.get("natural").getAsBoolean())continue;
                Block b=h.origin.getRelative(cell.get("x").getAsInt(),cell.get("y").getAsInt(),cell.get("z").getAsInt());
                if(owners.put(b,h.house)!=null)throw new IllegalStateException("overlapping home cells");
                total.merge(h.house,1,Integer::sum);
            }
        }
        plugin.settlement.begin(e.world.getUID()+"/croft-inn","Establish a settlement and build Lanternwatch Croft and The Hearthwatch Inn",e.needs);
        if(e.resume!=null){
            resumeHaul(e.resume.getAsJsonObject("project"));
            checkpoint();return;
        }
        for(String name:chores.keySet()){
            plugin.job(name,"mine");
            plugin.settlement.assign(name,"equip iron");
        }
        for(String name:chores.keySet())if(!Progression.armored(plugin.bot(name))){
            plugin.settlement.assign(name,"woodlot");
            if(!plugin.beginStep(name,"woodlot",new JsonObject()))throw new IllegalStateException("Cannot start timber reserve");
        }
        checkpoint();
    }
    // Restore only a stopped, verified haul. Never recreate packs, blocks or a missing station.
    private void resumeHaul(JsonObject old){
        if(!e.savedHand("croft").get("status").getAsString().contains(" hauling ")||
            !e.savedHand("inn").get("status").getAsString().contains(" building "))
            throw new IllegalStateException("expected a paused haul and build");
        e.tick=e.resume.get("ticks").getAsInt();
        project.chest=e.block(old.get("chest"));
        if(project.chest.getType()!=CHEST||!old.get("stock").equals(new Gson().toJsonTree(SettlementMission.contents(project.stock()))))
            throw new IllegalStateException("depot mismatch");
        for(var item:old.getAsJsonArray("furnaces")){
            Block b=e.block(item);
            if(b.getType()!=FURNACE)throw new IllegalStateException("missing furnace");
            project.ovens.add(b);
        }
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)for(int y=-1;y<=1;y++){
            Block b=project.camp.getRelative(x,y,z);
            if(b.getType()==CRAFTING_TABLE&&plugin.placed(b))project.bench=b;
        }
        if(project.bench==null)throw new IllegalStateException("missing bench");
        for(var item:old.getAsJsonArray("placed")){
            Block b=e.block(item);
            Material m=Material.valueOf(item.getAsJsonArray().get(3).getAsString());
            if(b.getType()!=m||project.plan.get(b)!=m)throw new IllegalStateException("structure changed");
            project.built.put(b,m);
        }
        old.getAsJsonObject("transfers").entrySet().forEach(t->project.transfers.put(t.getKey(),t.getValue().getAsInt()));
        project.shipped=project.transfers.getOrDefault("NPC_Alder stored SPRUCE_LOG",0);
        project.delivered=project.transfers.getOrDefault("NPC_Alder stored COBBLESTONE",0);
        project.loaded=old.get("smeltingInputs").getAsInt();
        project.stoneCollected=old.get("stoneCollected").getAsInt();
        project.brickBatches=old.get("brickBatches").getAsInt();
        project.boards=old.get("logsForBoards").getAsInt();
        project.lifts=project.shaftBase=old.get("quarryPillars").getAsInt();
        project.mark();started=building=true;
        plugin.settlement.phase("resume haul",e.tick);
    }
    boolean bridge(String name){
        // Two moving route targets can chase each other's old positions. Hold the
        // receiver at the agreed location until Crew confirms or cancels delivery.
        if(delivering!=null&&!delivering.equals(name)&&plugin.current(delivering).equals("share"))return false;
        return !finished&&(running.contains(name)||!started&&!Progression.armored(plugin.bot(name)));
    }
    void startChore(String name){
        var task=chores.get(name);
        plugin.settlement.assign(name,task);
        if(!plugin.beginStep(name,task,new JsonObject()))throw new IllegalStateException("Cannot start "+task);
        running.add(name);
    }
    // Keep the donor's own furnace and tools funded. Crew verifies reach and inventory again at handoff.
    void balanceStarterStone(){
        if(delivering!=null){
            if(e.tick-handoffAt>=3600&&plugin.current(delivering).equals("share"))
                plugin.finish(delivering,"No safe rendezvous this shift.");
            if(plugin.current(delivering).equals("share"))return;
            delivering=null;
        }
        if(e.tick-handoffAt<6000||e.tick%20!=0)return;
        for(var giver:e.hands){
            var receiver=giver==project.alder?project.willow:project.alder;
            String from=giver.p.getName().substring(4),to=receiver.p.getName().substring(4);
            if(!plugin.current(from).equals("mine")||!plugin.current(to).equals("mine")||
                giver.count(COBBLESTONE)<32||receiver.count(COBBLESTONE)>=8||
                receiver.count(FURNACE)>0||Progression.armored(giver.p))continue;
            var order=new JsonObject();order.addProperty("item","COBBLESTONE");order.addProperty("count",16);
            handoffAt=e.tick;
            if(plugin.beginStep(from,"share",order)){
                plugin.settlement.assign(from,"deliver starter stone");
                delivering=from;
                plugin.settlement.assign(to,"await starter stone");
            }
            break;
        }
    }
    void run(){
        if(!started){
            if(e.hands.stream().anyMatch(h->!Progression.armored(h.p))){
                balanceStarterStone();
                for(String n:chores.keySet()){
                    if(e.tick>=5000&&plugin.current(n).equals("woodlot"))plugin.finish(n,"Timber shift ended, starting gear.");
                    if(delivering==null&&plugin.current(n).equals("mine"))plugin.settlement.assign(n,Progression.armored(plugin.bot(n))?"ready":"equip iron");
                }
                return;
            }
            started=true;startedAt=e.tick;
            for(String n:chores.keySet())startChore(n);
            plugin.settlement.phase("settle",e.tick);
        }
        for(String n:List.copyOf(running)){
            if(e.tick-startedAt>=5000&&plugin.current(n).equals(chores.get(n)))
                plugin.finish(n,"Shift limit reached. Resume construction and retry later.");
            if(!plugin.current(n).equals(chores.get(n)))running.remove(n);
        }
        if(!building){
            if(!running.isEmpty())return;
            building=true;project.mark();
            for(var h:e.hands)h.lastChange=e.tick;
            plugin.settlement.phase("floors",e.tick);
        }
        // Revisit crops between building jobs. Do not abandon a trip or a block in progress.
        var w=project.willow;
        if(seedOrder>0){
            project.alder.step();
            w.mode="collecting starter seeds";
            if(project.approach(w,project.chest,2.6)){
                project.transfer(w,WHEAT_SEEDS,-Math.min(seedOrder,project.stored(WHEAT_SEEDS)));
                seedOrder=0;startedAt=e.tick;startChore("Willow");
            }else if(e.tick-startedAt>600){
                seedOrder=0;w.route.clear();
            }
            return;
        }
        if(e.tick>=maintenance&&running.isEmpty()&&project.chest!=null&&project.gardener.until==0&&
            w.target==null&&project.next==null&&w.route.isEmpty()&&!NightShift.outside(w.p)){
            maintenance=e.tick+12000;
            JsonObject q=new JsonObject();plugin.homestead.observe("Willow",w.p,q);
            int plots=q.get("farmPlots").getAsInt();
            seedOrder=SettlementMission.seedWithdrawal(plots,w.count(WHEAT_SEEDS),project.stored(WHEAT_SEEDS));
            if(seedOrder>0){startedAt=e.tick;return;}
            if((plots<8&&w.count(WHEAT_SEEDS)>0)||q.get("ripeWheat").getAsInt()>0||
                q.has("caneReady")&&q.get("caneReady").getAsBoolean()){
                startedAt=e.tick;startChore("Willow");
            }
        }
        for(var h:e.hands){
            String name=h.p.getName().substring(4);
            if(!running.contains(name))h.step();
        }
    }
    private String assignment(Expedition.Hand h){
        if(h.placed<h.floor.size()&&e.tick-h.lastChange<=2400)return "floor "+h.house;
        if(h==project.alder){
            if(project.scout.until>0)return project.scout.returning?"deliver scout supplies":"scout shortages";
            if(h.mode.startsWith("hauling"))return "return stone to depot";
            return project.mining?"quarry and deliver":"supply timber and stone";
        }
        if(project.chest==null)return "establish depot";
        if(project.gardener.until>0)return "collect foliage";
        return "process stock and build both homes";
    }
    void checkpoint(){
        var board=plugin.settlement;
        Map<String,Map<Material,Integer>> bags=new TreeMap<>();
        Map<String,Integer> placed=new TreeMap<>();
        Map<Material,Integer> committed=new TreeMap<>();
        for(var h:e.hands){
            String n=h.p.getName().substring(4);
            bags.put(n,SettlementMission.contents(h.p.getInventory()));
            placed.put(h.house,(int)h.floor.stream().filter(b->b.getType()==SPRUCE_PLANKS).count());
            if(building&&!running.contains(n))board.assign(n,assignment(h));
        }
        if(seedOrder>0)board.assign("Willow","fetch seeds from project chest");
        project.built.forEach((b,m)->{
            if(b.getType()!=m)throw new IllegalStateException("lost placement "+b);
            placed.merge(owners.get(b),1,Integer::sum);
            committed.merge(m,1,Integer::sum);
        });
        committed.merge(COBBLESTONE,project.loaded,Integer::sum);
        committed.merge(SPRUCE_LOG,project.boards+project.alder.floorLogs+project.willow.floorLogs,Integer::sum);
        if(building&&project.chest!=null)board.phase(project.built.isEmpty()?"procure":"procure and build",e.tick);
        board.checkpoint(e.tick,bags,project.chest==null?Map.of():SettlementMission.contents(project.stock()),committed,placed,total);
    }
}
