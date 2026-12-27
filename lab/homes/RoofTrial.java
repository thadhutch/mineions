package lab;

import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import static lab.Workshop.*;

final class RoofTrial {
    final Workshop w;
    final String design;
    final boolean repair;
    final Set<Block> opened=new HashSet<>();
    int pass, best=Integer.MAX_VALUE, since;
    final Map<Block,String> shell=new HashMap<>();
    final Map<Block,Set<Block>> failures=new HashMap<>();
    final Map<Block,Block> successes=new HashMap<>();
    final Map<Block,Block> remembered=new HashMap<>();
    int reused;
    void recall()throws Exception{
        Path file=w.data(design+".stances");
        if(!Files.exists(file))return;
        for(int[] a:JSON.fromJson(Files.readString(file),int[][].class)){
            if(a.length!=6||Math.abs(a[3])>19||a[4]<0||a[4]>19||Math.abs(a[5])>19)continue;
            Block b=w.world.getBlockAt(w.origin+a[0],Y+a[1],a[2]);
            if(w.plan.containsKey(b))remembered.put(b,w.world.getBlockAt(w.origin+a[3],Y+a[4],a[5]));
        }
    }
    void remember()throws Exception{
        remembered.putAll(successes);
        var rows=new ArrayList<int[]>();
        remembered.forEach((b,s)->{
            if(w.plan.get(b).matches(b))rows.add(new int[]{b.getX()-w.origin,b.getY()-Y,b.getZ(),
                s.getX()-w.origin,s.getY()-Y,s.getZ()});
        });
        Files.writeString(w.data(design+".stances"),JSON.toJson(rows));
    }
    // Preserve workers, supplies, supports and counters from the full build.
    // No shell placement or plot reset is available on this path.
    RoofTrial(Workshop w)throws Exception{
        this.w=w;design=w.name;repair=true;
        for(Block b:w.house.keySet())if(!w.plan.containsKey(b)&&!b.isEmpty())shell.put(b,b.getType().name());
        recall();phase(false);
    }
    RoofTrial(Workshop w,String design,String id,boolean fixture) throws Exception{
        this.w=w;this.design=design;repair=!fixture;
        if(!design.matches("Alder|Willow")||!id.matches("[a-zA-Z0-9]{1,12}"))throw new IllegalArgumentException();
        String tag=design+"-"+id;
        if(Files.exists(w.data(tag+".ledger")))throw new IllegalArgumentException("Duplicate test");
        if(w.name!=null)w.save();
        w.name=tag;w.origin=design.equals("Alder")?0:48;
        w.plan.clear();w.temp.clear();w.placed.clear();w.spent.clear();w.claims.clear();w.confined.clear();
        w.progress=0;w.limit=19;w.repairs=0;
        for(Cell c:read("roof")){
            Block b=at(c);
            if((fixture&&!b.isEmpty())||w.plan.put(b,c)!=null)throw new IllegalStateException("Invalid empty plot "+pos(b));
        }
        if(w.plan.isEmpty())throw new IllegalStateException("Empty roof plan");
        if(fixture)prepareFixture();
        else{
            for(int x=-17;x<=17;x++)for(int z=-17;z<=17;z++)for(int y=0;y<=19;y++){
                Block b=w.world.getBlockAt(w.origin+x,Y+y,z);
                if(!b.isEmpty()&&!w.plan.containsKey(b))shell.put(b,b.getType().name());
            }
            if(shell.isEmpty())throw new IllegalStateException("Missing building");
        }
        recall();phase(false);
    }
    private void prepareFixture()throws Exception{
        // Fixture only. Never write a target, including during setup.
        for(Cell c:read("shell")){
            Block b=at(c);
            if(w.plan.containsKey(b))throw new IllegalStateException("Fixture intersects roof");
            var props=new StringJoiner(",","[","]");
            c.state().forEach((k,v)->props.add(k+"="+v));
            b.setBlockData(Bukkit.createBlockData("minecraft:"+c.id()+(c.state().isEmpty()?"":props.toString())),false);
            shell.put(b,c.id());
        }
        if(w.plan.keySet().stream().anyMatch(b->!b.isEmpty()))throw new IllegalStateException("Invalid start");
    }
    Cell[] read(String ext)throws Exception{return JSON.fromJson(Files.readString(w.data(design+"."+ext)),Cell[].class);}
    Block at(Cell c){
        if(Math.abs(c.x())>14||Math.abs(c.z())>14||c.y()<0||c.y()>19)throw new IllegalArgumentException();
        return w.world.getBlockAt(w.origin+c.x(),Y+c.y(),c.z());
    }
    boolean canLift(Block start){
        Block floor=start.getRelative(BlockFace.DOWN);
        return (w.fullStudio()&&shell.containsKey(floor))||start.getY()<=Y+1||w.plan.containsKey(floor)||w.temp.contains(floor);
    }
    boolean insideColumn(Block feet){
        Block below=feet.getRelative(BlockFace.DOWN);
        if(!w.temp.contains(below))return false;
        while(w.temp.contains(below))below=below.getRelative(BlockFace.DOWN);
        return below.getY()==Y;
    }
    boolean exterior(Block feet){
        if(feet.getY()<=Y+1)return true;
        if(w.plan.containsKey(feet.getRelative(0,2,0))||w.plan.containsKey(feet.getRelative(0,3,0)))return false;
        Block ground=feet.getRelative(BlockFace.DOWN);
        return w.temp.contains(ground)||w.plan.containsKey(ground)||
            (shell.containsKey(ground)&&w.plan.containsKey(feet)&&feet.getY()>=Y+4);
    }
    boolean ready(Block b,Cell c){
        if(c==DIRT)return true;
        Block under=b.getRelative(BlockFace.DOWN);
        Cell lower=w.plan.get(under);
        return lower==null||lower.matches(under)||lower.prop("half").equals("top");
    }
    int rank(Cell c,String who){
        boolean tower=c.y()>=10&&c.x()<=-5;
        int rank=tower==who.equals("Alder")?0:1000;
        return rank+20*c.y()+(c.id().endsWith("_slab")?120:0);
    }
    void phase(boolean clean){
        failures.clear();
        w.begin(clean?Stage.CLEAN:Stage.ROOF);
        if(repair&&!clean){
            // A previously built stair or slab can seal an air pocket. Only
            // remove a matching roof part whose replacement we know.
            for(var entry:w.plan.entrySet()){
                Block base=entry.getKey();
                if(!base.isEmpty())continue;
                Block cap=base.getRelative(BlockFace.UP);
                Cell tile=w.plan.get(cap);
                if(tile!=null&&tile.matches(cap)&&!opened.contains(cap)
                    &&(tile.id().endsWith("_slab")||tile.id().endsWith("_stairs")))
                    w.orders.put(cap,air(cap));
            }
        }
        best=Integer.MAX_VALUE;since=w.ticks;
    }
    void advance()throws Exception{
        int gaps=(int)w.plan.entrySet().stream().filter(e->!e.getValue().matches(e.getKey())).count();
        int pending=w.cleaning?w.temp.size():gaps;
        if(pending<best){best=pending;since=w.ticks;}
        if(pending>0&&w.ticks-since<1500&&w.ticks-w.began<18000)return;
        if(!w.cleaning){phase(true);return;}
        if(!w.integrated)w.snapshot();
        if(++pass<4&&(gaps>0||!w.temp.isEmpty())){phase(false);return;}
        if(w.integrated){
            remember();w.resumeHouse(gaps,reused);return;
        }
        long damaged=shell.entrySet().stream().filter(e->!e.getKey().getType().name().equalsIgnoreCase(e.getValue())).count();
        long extra=0;
        for(int x=-17;x<=17;x++)for(int z=-17;z<=17;z++)for(int y=0;y<=19;y++){
            Block b=w.world.getBlockAt(w.origin+x,Y+y,z);
            if(!w.plan.containsKey(b)&&!shell.containsKey(b)&&!b.isEmpty())extra++;
        }
        remember();
        w.logStage("result gaps="+gaps+" extras="+extra+" changed="+damaged+" replay="+reused);
        w.begin(Stage.DONE);w.active=false;
    }
}
