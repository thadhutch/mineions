package world.mineions;

import com.google.gson.*;
import java.util.concurrent.atomic.AtomicLong;

/** Standalone checks with a deterministic clock, no server required. */
public final class SpatialMemoryCheck {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        AtomicLong now=new AtomicLong(1_800_000_000_000L);
        SpatialMemory observations=new SpatialMemory(null,now::get);
        String target="IRON_ORE 101 128 -64";
        observations.remember("over",100,128,-64,"iron",target);
        observations.remember("over",99,128,-63,"iron",target);
        observations.remember("over",99,128,-62,"iron","IRON_ORE 102 128 -64");
        observations.remember("other",100,128,-64,"iron",target);
        observations=new SpatialMemory(observations.save(),now::get);
        observations.forgetEvidence("over","iron",target);
        check(observations.dirty(),"retirement needs save");
        observations=new SpatialMemory(observations.save(),now::get);
        var remaining=observations.nearby("over",100,128,-64,"iron",10);
        check(remaining.size()==1 && remaining.getFirst().evidence().equals("IRON_ORE 102 128 -64"),"keep adjacent ore only");
        check(observations.nearby("other",100,128,-64,"iron",10).size()==1,"keep other dimension");
        SpatialMemory memory=new SpatialMemory(null,now::get);
        memory.remember("over",-24,-40,7,"iron","DEEPSLATE_IRON_ORE");
        memory.remember("over",-23,-40,7,"iron","DEEPSLATE_IRON_ORE");
        memory.remember("over",0,-40,6,"stone","STONE");
        memory.remember("over",0,-40,7,"lava","LAVA");
        memory.remember("nether",0,-40,7,"iron","IRON_ORE");
        var sites=memory.recall("over",0,-40,7,"mine iron",10);
        check(sites.size()==3 && sites.get(0).kind().equals("lava"),"risk, cluster and dimension filtering");
        var iron=sites.get(1);
        check(iron.kind().equals("iron") && iron.x()==-23,"goal and nearest vein");
        check(memory.nearby("over",0,-40,7,"iron",5).size()==2,"preserve individual blocks");
        check(memory.find("nether",iron.id())==null,"foreign id");
        check(memory.dirty(),"save pending");
        String saved=memory.save();
        memory.remember("over",-23,-40,7,"iron","DEEPSLATE_IRON_ORE");
        check(!memory.dirty(),"repeated scan");
        now.addAndGet(60_000);
        memory=new SpatialMemory(saved,now::get);
        check(!memory.dirty() && memory.find("over",iron.id()).confidence()<iron.confidence(),"age across reload");
        JsonObject row=memory.observation("over",0,-40,7,"iron",2).get(1).getAsJsonObject();
        check(row.get("id").getAsString().equals(iron.id()) && row.get("ageSeconds").getAsLong()==60,"model reference");
        memory.remember("over",-23,-40,7,"iron","DEEPSLATE_IRON_ORE");
        check(memory.find("over",iron.id()).confidence()>iron.confidence(),"confirmation");
        memory.remember("over",-23,-40,7,"iron","IRON_ORE");
        check(memory.find("over",iron.id())==null,"changed evidence retires id");
        memory.forget("over",-23,-40,7,"iron");
        check(memory.nearby("over",0,-40,7,"iron",5).size()==1,"invalidation");
        memory.remember("over",0,-40,7,"danger","zombie");
        String danger=memory.nearby("over",0,-40,7,"danger",1).getFirst().id();
        memory.save();
        now.addAndGet(60_000);
        check(memory.find("over",danger)==null && memory.dirty(),"expired hazard");
        memory.remember("over",0,-40,7,"home","shelter");
        for(int i=0;i<400;i++)memory.remember("over",i,-40,7,"stone","STONE");
        check(memory.nearby("over",0,-40,7,"stone",100).size()==32,"per-kind bound");
        for(int i=0;i<400;i++)memory.remember("over",i,-40,7,"label"+i,"test");
        check(JsonParser.parseString(memory.save()).getAsJsonArray().size()==160,"total bound");
        check(memory.nearby("over",0,-40,7,"home",1).size()==1,"retain landmark");
        memory.remember("over",0,-40,7,"danger","creeper");
        check(memory.nearby("over",0,-40,7,"danger",1).size()==1,"admit immediate risk at capacity");
        memory=new SpatialMemory("[null,{},false,"+saved.substring(1),now::get);
        check(memory.find("over",iron.id())!=null && memory.dirty(),"salvage valid rows");
        check(new SpatialMemory("[broken",now::get).save().equals("[]"),"corrupt save");
        now.addAndGet(8L*24*60*60*1000);
        check(new SpatialMemory(saved,now::get).save().equals("[]"),"expire while offline");
        var corridor=new SpatialMemory(null,now::get);
        for(int i=0;i<12;i++)corridor.remember("over",i*7,10,0,"waypoint","walked");
        corridor.remember("over",180,10,0,"furnace","furnace");
        check(corridor.observation("over",0,10,0,"smelt",8).toString().contains("furnace"),"remote station retained");
        System.out.println("SpatialMemory checks passed");
    }
}
