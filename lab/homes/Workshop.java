package lab;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.*;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class Workshop extends JavaPlugin {
    static final int Y=180;
    static final Gson JSON=new Gson();
    static final BlockFace[] FACES={BlockFace.UP,BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST,BlockFace.DOWN};
    record Cell(int x,int y,int z,String id,Map<String,String> state){
        String prop(String name){return state.getOrDefault(name,"");}
        Material type(){return Material.valueOf(id.toUpperCase(Locale.ROOT));}
        boolean matches(Block b){
            if(b.getType()!=type())return false;
            String data=b.getBlockData().getAsString();
            for(var e:state.entrySet())if(!e.getKey().equals("lit")&&!data.contains(e.getKey()+"="+e.getValue()))return false;
            return true;
        }
        boolean second(){return prop("part").equals("head")||prop("half").equals("upper");}
        boolean crop(){return id.equals("wheat")||id.equals("carrots");}
        boolean soft(){return crop()||id.equals("oak_sapling")||id.endsWith("_leaves")||id.endsWith("_carpet")||Set.of("short_grass","poppy","allium","oxeye_daisy").contains(id);}
        Material item(){
            return switch(id){
                case "dirt_path" -> Material.DIAMOND_SHOVEL;
                case "farmland" -> Material.DIAMOND_HOE;
                case "water" -> Material.WATER_BUCKET;
                case "carrots" -> Material.CARROT;
                case "wheat" -> Material.WHEAT_SEEDS;
                case "potted_poppy","potted_red_tulip","potted_fern" -> Material.FLOWER_POT;
                default -> type();
            };
        }
    }
    World world;
    String name;
    int origin;
    boolean active;
    int ticks,last,progress;
    final Map<Block,Cell> plan=new LinkedHashMap<>();
    final Map<Block,Cell> orders=new LinkedHashMap<>();
    boolean cleaning;
    final Set<Block> temp=new HashSet<>();
    final Map<Block,Worker> claims=new HashMap<>();
    final Worker[] crew={new Worker("Alder",-1),new Worker("Willow",1)};
    final Map<String,Integer> spent=new TreeMap<>();
    final Map<String,Integer> placed=new TreeMap<>();
    Path data(String file){return getDataFolder().toPath().resolve(file);}
    @Override public void onEnable(){
        if(!Files.exists(Path.of("workshop.lab"))||!Bukkit.getIp().isEmpty()||Bukkit.getPluginManager().getPlugin("Mineions")!=null)
            throw new IllegalStateException("Only run in standalone workshop lab");
        world=Bukkit.getWorlds().getFirst();
        Bukkit.getScheduler().runTaskTimer(this,this::tick,1,1);
    }
    @Override public void onDisable(){if(name!=null)save();}
    void save(){
        var state=new JsonObject();
        state.add("temporary",JSON.toJsonTree(temp.stream().map(b->List.of(b.getX(),b.getY(),b.getZ())).toList()));
        state.add("spent",JSON.toJsonTree(spent));state.add("placed",JSON.toJsonTree(placed));
        try{Files.writeString(data(name+".ledger"),state.toString());}catch(Exception e){throw new RuntimeException(e);}
    }
    final Set<Block> voids=new LinkedHashSet<>();
    void load(String id)throws Exception{
        if(name!=null)save();
        name=id;origin=id.equals("Alder")?0:48;
        failedLifts.clear();handoffs.clear();cleanupVisits.clear();
        claims.clear();plan.clear();temp.clear();spent.clear();placed.clear();
        for(Cell c:JSON.fromJson(Files.readString(data(name+".json")),Cell[].class)){
            if(Math.abs(c.x)>14||Math.abs(c.z)>14||c.y< -2||c.y>19)throw new IllegalArgumentException();
            plan.put(world.getBlockAt(c.x+origin,c.y+Y,c.z),c);
        }
        voids.clear();
        biomePlot=single&&Files.exists(data("biome.txt"));
        if(single&&Files.exists(data("excavate.json"))){
            for(int[] a:JSON.fromJson(Files.readString(data("excavate.json")),int[][].class)){
                if(a.length!=3||Math.abs(a[0])>14||Math.abs(a[2])>14||a[1]< -2||a[1]>0)throw new IllegalArgumentException("Invalid excavation");
                Block b=world.getBlockAt(origin+a[0],Y+a[1],a[2]);
                if(plan.containsKey(b))throw new IllegalArgumentException("Excavation overlaps design");
                voids.add(b);
            }
        }
        finalRoof=false;roofTargets.clear();
        if(integrated){
            for(Cell c:JSON.fromJson(Files.readString(data(name+".roof")),Cell[].class)){
                Block b=world.getBlockAt(origin+c.x,Y+c.y,c.z);
                if(!c.equals(plan.get(b))||roofTargets.put(b,c)!=null)throw new IllegalArgumentException("Roof differs from house");
            }
            if(roofTargets.isEmpty())throw new IllegalArgumentException("Missing roof");
        }
        sequenceRooms=biomePlot&&plan.values().stream().anyMatch(c->c.y>=5&&c.id.endsWith("_bed"));
        frameTop=sequenceRooms?1:3;
        gardenLights.clear();
        if(sequenceRooms)for(var entry:plan.entrySet()){
            Cell lamp=entry.getValue();
            if(!lamp.id.equals("lantern")||lamp.y>4||lamp.prop("hanging").equals("true"))continue;
            Block b=entry.getKey().getRelative(BlockFace.DOWN);
            List<Block> post=new ArrayList<>();
            while(plan.containsKey(b)&&plan.get(b).id.endsWith("_fence")){
                post.add(b);b=b.getRelative(BlockFace.DOWN);
            }
            if(!post.isEmpty()&&b.getY()<=Y){
                gardenLights.addAll(post);gardenLights.add(entry.getKey());
            }
        }
        mapLandings();mapLeaves();
        enclosed.clear();
        if(sequenceRooms)for(var e:plan.entrySet()){
            Block b=e.getKey();
            if(e.getValue().y>0&&Arrays.stream(FACES).allMatch(f->plan.containsKey(b.getRelative(f))))enclosed.add(b);
        }
        if(Files.exists(data(name+".ledger"))){
            var q=JsonParser.parseString(Files.readString(data(name+".ledger"))).getAsJsonObject();
            for(int[] t:JSON.fromJson(q.get("temporary"),int[][].class)){
                Block b=world.getBlockAt(t[0],t[1],t[2]);
                if(b.getType()==Material.DIRT)temp.add(b);
            }
            q.getAsJsonObject("spent").entrySet().forEach(e->spent.put(e.getKey(),e.getValue().getAsInt()));
            q.getAsJsonObject("placed").entrySet().forEach(e->placed.put(e.getKey(),e.getValue().getAsInt()));
        }
        orders.clear();orders.putAll(plan);cleaning=false;for(Worker w:crew)w.reset();
        last=ticks;progress=0;
    }
    // A trial is one command. Progress is measured against the world, so breaking
    // and replacing the same block cannot extend a stage indefinitely.
    enum Stage { EXCAVATE, FOOTINGS, GROUND, FRAME, SHELL, REGROUP, STRIP, ROOF, GARDEN, FINISH, PATCH, CLEAN, EXIT, CROSS, STALLED, DONE }
    Stage stage;
    RoofTrial roof;
    boolean integrated, finalRoof;
    final Map<Block,Cell> roofTargets=new LinkedHashMap<>();
    final Map<Block,Cell> house=new LinkedHashMap<>();
    void startRoof()throws Exception{
        house.clear();house.putAll(plan);
        plan.clear();plan.putAll(roofTargets);
        roof=new RoofTrial(this);
    }
    void resumeHouse(int gaps,int reused)throws Exception{
        logStage("roof_remaining="+gaps+" replay="+reused);
        plan.clear();plan.putAll(house);house.clear();roof=null;
        snapshot();
        if(!finalRoof)begin(Stage.GARDEN);
        else if(origin==0&&!single)begin(Stage.EXIT);
        else finishTrial();
    }
    int best, improved, began, repairs;
    boolean trial(){return stage!=null && stage!=Stage.STALLED && stage!=Stage.DONE;}
    void finishTrial(){
        compareModel();
        boolean unfinished=!gaps.isEmpty()||!temp.isEmpty()||voids.stream().anyMatch(b->!b.isEmpty());
        begin(single&&unfinished?Stage.STALLED:Stage.DONE);
        active=false;
    }
    boolean finalCleanup(){return single&&stage==Stage.CLEAN&&roof==null&&fullStudio();}
    record Lift(Block target,Block start){}
    record Handoff(Worker actor,int until){}
    final Map<Lift,Integer> failedLifts=new HashMap<>();
    final Map<Block,Handoff> handoffs=new HashMap<>();
    final Map<Set<Block>,Integer> cleanupVisits=new HashMap<>();

    void logStage(String event){
        String line=ticks+" "+name+" "+stage+" "+event;
        getLogger().info(line);
        try{Files.writeString(data("trial.log"),line+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
        catch(Exception e){throw new RuntimeException(e);}
    }
    static Cell air(Block b){return new Cell(0,b.getY()-Y,0,"air",Map.of());}
    // Fill the middle of a canopy before closing its outer faces.
    final Map<Block,Integer> leafDepth=new HashMap<>();
    void mapLeaves(){
        leafDepth.clear();
        Queue<Block> q=new ArrayDeque<>();
        plan.forEach((b,c)->{if(c.id.endsWith("_log")){q.add(b);leafDepth.put(b,0);}});
        while(!q.isEmpty()){
            Block b=q.remove();
            for(BlockFace f:FACES){
                Block n=b.getRelative(f);
                Cell c=plan.get(n);
                if(c!=null&&c.id.endsWith("_leaves")&&!leafDepth.containsKey(n)){
                    leafDepth.put(n,leafDepth.get(b)+1);q.add(n);
                }
            }
        }
    }
    // For a sealed core, open one exposed replaceable face. Keep the face
    // reserved until the core is filled, then restore it from the plan.
    final Map<Block,Block> covers=new LinkedHashMap<>();
    void exposeCores(){
        covers.entrySet().removeIf(e->plan.get(e.getValue()).matches(e.getValue())||plan.get(e.getKey()).matches(e.getKey()));
        for(Block core:gaps){
            String id=plan.get(core).id;
            if(!core.isEmpty()||covers.containsKey(core)||covers.containsValue(core))continue;
            boolean beam=id.endsWith("_log");
            if(!id.endsWith("_leaves")&&!id.equals("stone_bricks")&&!id.endsWith("_planks")&&!beam)continue;
            boolean sealed=true;
            for(BlockFace f:FACES)if(core.getRelative(f).isEmpty()){sealed=false;break;}
            if(!sealed)continue;
            BlockFace[] faces={BlockFace.WEST,BlockFace.EAST,BlockFace.NORTH,BlockFace.SOUTH,BlockFace.UP,BlockFace.DOWN};
            for(int i=0;i<faces.length;i++){
                BlockFace f=faces[(i+repairs)%faces.length];
                Block cover=core.getRelative(f);
                Cell skin=plan.get(cover);
                if(skin==null||!skin.matches(cover)||covers.containsKey(cover))continue;
                if(beam){
                    // To place a log the worker needs the opposite end face.
                    String axis=f.getModX()!=0?"x":f.getModY()!=0?"y":"z";
                    if(!axis.equals(plan.get(core).prop("axis"))||!skin.id.endsWith("_stairs"))continue;
                }else if(!skin.id.equals(id)&&!(id.endsWith("_planks")&&(skin.id.equals("bookshelf")||
                    sequenceRooms&&f==BlockFace.UP&&skin.id.endsWith("_slab"))))continue;
                if(!cover.getRelative(f).isEmpty())continue;
                covers.put(cover,core);break;
            }
        }
        for(Block cover:covers.keySet())orders.put(cover,air(cover));
        logStage("core_openings="+covers.size());
    }
    // Fit out each occupied storey before its ceiling cuts off overhead access.
    boolean sequenceRooms;
    final Set<Block> gardenLights=new HashSet<>();
    long startedNanos;
    int startedTick;
    final Set<Block> enclosed=new HashSet<>();
    boolean earlyRoom(Block b,Cell c){
        if(c.id.endsWith("_carpet")||c.id.endsWith("_trapdoor"))return true;
        if(c.y>=5&&(c.id.endsWith("_door")||c.id.endsWith("_fence")))return true;
        if(c.soft()||c.id.contains("door")||c.id.contains("fence"))return false;
        return !roofTargets.containsKey(b)||c.y<=11||enclosed.contains(b);
    }
    void begin(Stage next){
        stage=next;last=began=improved=ticks;best=Integer.MAX_VALUE;
        for(Worker w:crew)w.reset();
        cleaning=stage==Stage.STRIP||stage==Stage.CLEAN;
        orders.clear();temp.removeIf(b->b.getType()!=Material.DIRT);
        if(cleaning){
            for(Block t:temp)orders.put(t,air(t));
        }else if(stage!=Stage.REGROUP&&stage.ordinal()<Stage.EXIT.ordinal()){
            for(var e:plan.entrySet()){
                Block b=e.getKey();Cell c=e.getValue();
                boolean late=c.soft()||c.id.contains("door")||c.id.contains("fence");
                boolean include=switch(stage){
                    case EXCAVATE -> c.y==-2;
                    case FOOTINGS -> c.y<0;
                    case GROUND -> c.y<=0&&!late;
                    case FRAME -> c.y<=(!fullStudio()?3:frameTop)&&(sequenceRooms?earlyRoom(b,c):!late&&!roofTargets.containsKey(b));
                    case SHELL -> sequenceRooms?earlyRoom(b,c):!late&&!roofTargets.containsKey(b);
                    case ROOF -> !late;
                    case GARDEN -> gardenLights.contains(b)||!c.id.contains("fence")&&!c.id.endsWith("_door");
                    default -> true;
                };
                if(!include)continue;
                if(stage==Stage.EXCAVATE)orders.put(b.getRelative(BlockFace.UP),air(b.getRelative(BlockFace.UP)));
                // Level grass with the shovel first. Placing the entry
                // stair above it converts that temporary path to dirt.
                Cell above=plan.get(b.getRelative(BlockFace.UP));
                if(stage==Stage.FOOTINGS&&c.id.equals("dirt")&&above!=null&&above.id.endsWith("_stairs")
                    &&b.getType()==Material.GRASS_BLOCK)
                    orders.put(b,new Cell(c.x,c.y,c.z,"dirt_path",Map.of()));
                else orders.put(b,c);
            }
            // A gable panel surrounded by future stairs needs a temporary
            // anchor before the roof hides all its faces.
            if(fullStudio()&&stage==Stage.SHELL)for(var entry:plan.entrySet()){
                Block b=entry.getKey();
                if(!entry.getValue().id.endsWith("_terracotta")||!roofTargets.containsKey(b.getRelative(BlockFace.DOWN)))continue;
                for(int i=1;i<=4;i++){
                    Block n=b.getRelative(FACES[i]);
                    Cell future=plan.get(n);
                    if(future==null||!future.id.equals("lantern"))continue;
                    while(n.getY()>=Y&&n.isEmpty()&&!orders.containsKey(n.getRelative(BlockFace.DOWN))){
                        orders.put(n,DIRT);n=n.getRelative(BlockFace.DOWN);
                    }
                    if(n.isEmpty()&&!plan.containsKey(n))orders.put(n,DIRT);
                }
            }
            if(stage==Stage.EXCAVATE||stage==Stage.FOOTINGS||stage==Stage.PATCH)
                for(Block b:voids)orders.put(b,air(b));
            // End grain must be placed against a face perpendicular to the axis.
            // Seed each unsupported run once, at the end outside the design.
            if(stage==Stage.GROUND||stage==Stage.FRAME||stage==Stage.ROOF||stage==Stage.SHELL||stage==Stage.PATCH){
                for(var e:plan.entrySet()){
                    Block b=e.getKey();Cell c=e.getValue();
                    if(!orders.containsKey(b)||!c.id.endsWith("_log")||!b.isEmpty())continue;
                    BlockFace f=switch(c.prop("axis")){case "x"->BlockFace.WEST;case "z"->BlockFace.NORTH;default->BlockFace.DOWN;};
                    if(sequenceRooms&&stage==Stage.FRAME&&c.y==frameTop&&f!=BlockFace.DOWN){
                        // The opposite end may be the only end reachable from
                        // this floor. Build a removable starter post there.
                        Block tail=b.getRelative(f.getOppositeFace());
                        if(tail.isEmpty()&&!plan.containsKey(tail)){
                            for(Block t=tail;t.getY()>=Y&&t.isEmpty()&&!plan.containsKey(t);t=t.getRelative(BlockFace.DOWN))
                                orders.putIfAbsent(t,DIRT);
                        }
                    }
                    Block end=b.getRelative(f);
                    // A future eave can hold a temporary beam anchor until STRIP.
                    boolean eave=fullStudio()&&stage==Stage.SHELL&&roofTargets.containsKey(end);
                    if((!plan.containsKey(end)||eave)&&end.isEmpty()&&end.getY()>=Y){
                        orders.putIfAbsent(end,DIRT);
                        // A freestanding beam needs a continuous pillar. Stop at
                        // terrain or a reserved design cell, never dig a footing.
                        Block below=end;
                        while(below.getY()>Y){
                            below=below.getRelative(BlockFace.DOWN);
                            if(!below.isEmpty())break;
                            // The strip pass clears the pillar before planting.
                            // A future flower must not veto the only beam anchor.
                            Cell future=plan.get(below);
                            if(future!=null&&!(single&&(stage==Stage.SHELL||fullStudio()&&stage==Stage.FRAME)&&future.soft()&&!orders.containsKey(below)))break;
                            orders.putIfAbsent(below,DIRT);
                            if(!single)break;
                        }
                    }
                }
            }
        }
        if(stage==Stage.PATCH&&fullStudio()){
            compareModel();
            exposeCores();
            misplaced.forEach((b,m)->{
                if(gaps.contains(b)&&b.getType()==m)orders.put(b,air(b));
            });
            logStage("diff_remaining="+gaps.size()+" supports="+temp.size());
        }
        logStage("jobs="+orders.size());
        if(stage==Stage.EXCAVATE)logStage("excluded_landings="+confined.size());
    }
    // The roof planner temporarily replaces plan. Keep the shared inspection
    // on the entire design, and intersect it with the current phase's orders.
    Map<Block,Cell> wholeModel(){return roof!=null&&integrated?house:plan;}
    final Set<Block> gaps=new LinkedHashSet<>();
    int scannedAt=-1,phaseOffset;
    void compareModel(){
        if(scannedAt==ticks)return;
        scannedAt=ticks;gaps.clear();
        wholeModel().forEach((b,c)->{if(!c.matches(b))gaps.add(b);});
    }
    void publishDiff(CommandSender sender)throws Exception{
        compareModel();
        var model=wholeModel();
        List<Object> differences=new ArrayList<>();
        Map<String,Integer> counts=new TreeMap<>();
        for(Block b:gaps){
            Cell c=model.get(b);
            String kind=b.isEmpty()?"missing":c.type()==b.getType()?"state":"material";
            counts.merge(kind,1,Integer::sum);
            differences.add(List.of(c.x,c.y,c.z,c.id,c.state,b.getBlockData().getAsString(),kind));
        }
        var supports=temp.stream().filter(b->b.getType()==Material.DIRT).map(Workshop::pos).sorted().toList();
        var excavation=voids.stream().filter(b->!b.isEmpty()).map(Workshop::pos).sorted().toList();
        var assignments=new TreeMap<String,String>();
        for(Worker w:crew)assignments.put(w.who,pos(w.goal));
        var report=new LinkedHashMap<String,Object>();
        report.put("tick",ticks);report.put("stage",stage);report.put("total",model.size());
        report.put("matched",model.size()-gaps.size());report.put("counts",counts);
        report.put("assignments",assignments);report.put("supports",supports);report.put("blocked",excavation);
        if(sender!=null){
            sender.sendMessage(JSON.toJson(report));
            for(Object row:differences.stream().limit(6).toList())sender.sendMessage(JSON.toJson(row));
            return;
        }
        Files.writeString(data("progress.jsonl"),JSON.toJson(report)+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        report.put("differences",differences);
        Files.writeString(data("diff.tmp"),JSON.toJson(report));
        Files.move(data("diff.tmp"),data("diff.json"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
    }
    void snapshot() throws Exception{
        save();
        List<Object> missing=new ArrayList<>(),scan=new ArrayList<>();
        for(var e:plan.entrySet()){
            Cell c=e.getValue();Block b=e.getKey();
            if(!c.matches(b))missing.add(List.of(c.x,c.y,c.z,c.id,b.getBlockData().getAsString()));
        }
        for(int x=-17;x<=17;x++)for(int z=-17;z<=17;z++)for(int y=-3;y<=19;y++){
            Block b=world.getBlockAt(origin+x,Y+y,z);
            if(!b.isEmpty())scan.add(List.of(x,y,z,b.getBlockData().getAsString()));
        }
        Files.writeString(data(name+".missing"),JSON.toJson(missing));
        Files.writeString(data(name+".scan"),JSON.toJson(scan));
        if(trial())logStage("matched="+(plan.size()-missing.size())+"/"+plan.size()+" temp="+temp.size()+" actions="+placed);
    }
    void advance() throws Exception{
        if(stage==Stage.PATCH)for(var entry:covers.entrySet()){
            Block core=entry.getValue(),cover=entry.getKey();
            if(plan.get(core).matches(core))orders.put(cover,plan.get(cover));
        }
        int pending=0;
        for(var e:orders.entrySet())if(!e.getValue().matches(e.getKey()))pending++;
        if(pending<best){best=pending;improved=ticks;}
        int stall=switch(stage){
            case EXCAVATE,FOOTINGS->!fullStudio()?650:2000;
            case FRAME->!fullStudio()?650:2100;
            case GROUND->650;
            case CLEAN,STRIP->2000;
            case ROOF,SHELL->3300;
            default->1700;
        };
        // A worker may need a second pillar to reach the top of the first.
        // Let it descend before changing phase, then sweep any new supports.
        if(cleaning&&trial()&&ticks-began<12000){
            for(Block t:temp)if(!orders.containsKey(t)){
                orders.put(t,air(t));pending++;
            }
        }
        if(finalCleanup()&&pending>0&&ticks-improved>=stall){
            int visits=cleanupVisits.merge(Set.copyOf(temp),1,Integer::sum);
            if(visits>1){
                logStage("repeat_supports="+visits+" count="+temp.size());
                // Give the other builder first choice on a repeated configuration.
                for(Block b:temp)handoffs.put(b,new Handoff(crew[visits%2],ticks+300));
            }
        }
        if(pending>0&&ticks-improved<stall&&ticks-began<24000)return;
        snapshot();
        if(fullStudio()&&stage==Stage.FRAME&&frameTop<(sequenceRooms?11:5)){frameTop++;begin(Stage.FRAME);return;}
        if(stage==Stage.FRAME&&!integrated){begin(Stage.ROOF);return;}
        if(stage==Stage.ROOF){begin(Stage.STRIP);return;}
        if(stage==Stage.SHELL&&fullStudio()){
            compareModel();
            long unfinished=gaps.stream().filter(b->orders.get(b)==plan.get(b)).count();
            if(unfinished>8&&shellRetries++<2){
                logStage("unfinished_structure="+unfinished);
                begin(Stage.SHELL);return;
            }
        }
        // Clear indoor scaffolding before routing both workers to the apron.
        if(stage==Stage.SHELL&&fullStudio()){begin(Stage.STRIP);return;}
        if(stage==Stage.STRIP){
            if(integrated&&fullStudio()){begin(Stage.REGROUP);return;}
            if(integrated)startRoof();else begin(Stage.FINISH);
            return;
        }
        if(stage==Stage.CLEAN){
            compareModel();
            if(repairs++<(fullStudio()?14:integrated?4:2)&&(!temp.isEmpty()||!gaps.isEmpty()||voids.stream().anyMatch(b->!b.isEmpty()))){
                begin(Stage.PATCH);return;
            }
            if(integrated&&roofTargets.entrySet().stream().anyMatch(e->!e.getValue().matches(e.getKey()))){
                finalRoof=true;startRoof();return;
            }
            if(single||origin!=0){finishTrial();return;}
        }
        begin(Stage.values()[stage.ordinal()+1]);
    }
    void transit() throws Exception{
        boolean ready=true;
        for(Worker w:crew){
            Player p=Bukkit.getPlayerExact("NPC_"+w.who);
            if(p==null||p.isOp()||p.getGameMode()!=GameMode.SURVIVAL||p.getWorld()!=world||p.isDead()||p.getHealth()<10
                    ||p.getX() < -21||p.getX()>69||Math.abs(p.getZ())>21||p.getY()<Y-3||p.getY()>Y+23)
                throw new IllegalStateException("Unsafe transfer");
            Block here=w.feet(p);
            boolean regroup=stage==Stage.REGROUP;
            int lane=regroup?16:17+w.side;
            int destination=regroup?origin+4*w.side:15;
            if(stage==Stage.CROSS){
                if(p.getX()>=43)continue;
                ready=false;
                Vector v=new Vector(.21,0,Math.clamp((lane+.5-p.getZ())*.3,-.1,.1));
                p.setVelocity(v);continue;
            }
            if(here.getZ()==lane&&here.getY()==Y&&(regroup?here.getX()==destination:here.getX()>=15))continue;
            ready=false;
            if(w.delay>0){w.delay--;continue;}
            if(!w.route.isEmpty()){w.walk(p);continue;}
            if(!p.isOnGround()){w.swim(p);continue;}
            if(w.lower(p))continue;
            if(ticks-began>350&&here.getY()>Y+1){
                Block under=here.getRelative(BlockFace.DOWN);
                if(!roofTargets.containsKey(under)&&w.landing(p,under)&&w.dismantle(p,under))continue;
            }
            var paths=w.paths(here);
            Block dest=paths.keySet().stream().filter(b->b.getZ()==lane&&b.getY()==Y&&(regroup?b.getX()==destination:b.getX()>=15)).findFirst().orElse(null);
            if(dest!=null){
                for(Block b=dest;!b.equals(here);b=paths.get(b))w.route.addFirst(b);
            }else if(!w.recover(p,here,paths))w.delay=10;
        }
        if(stage==Stage.REGROUP){
            // A blocked worker must not prevent the partner from starting.
            if(ready||ticks-began>2000){
                logStage("both_outside="+ready);
                if(integrated&&fullStudio())startRoof();else begin(Stage.STRIP);
            }
            return;
        }
        if(ticks-began>5500)throw new IllegalStateException("Transfer stalled");
        if(!ready)return;
        if(stage==Stage.EXIT){snapshot();begin(Stage.CROSS);}
        else{load("Willow");repairs=0;begin(Stage.EXCAVATE);}
    }
    // Predict small enclosed upper landings before the walls are built.
    // A ladder shaft is not a safe walking route for this ground navigator.
    final Set<Block> confined=new HashSet<>();
    void mapLandings(){
        confined.clear();
        for(var e:plan.entrySet()){
            Block shaft=e.getKey();
            if(!e.getValue().id.equals("ladder")||shaft.getY()<=Y+1)continue;
            Set<Block> zone=new HashSet<>();
            ArrayDeque<Block> queue=new ArrayDeque<>();
            zone.add(shaft);queue.add(shaft);
            while(!queue.isEmpty()&&zone.size()<=12){
                Block at=queue.remove();
                for(int i=1;i<=4;i++){
                    Block n=at.getRelative(FACES[i]);
                    Cell obstacle=plan.get(n);
                    if(obstacle!=null&&obstacle.type().isSolid())continue;
                    if(zone.add(n))queue.add(n);
                }
            }
            if(zone.size()<=12)confined.addAll(zone);
        }
    }
    boolean single,biomePlot;
    // Single-storey biome commissions need the same access and cleanup
    // planning as cellar builds even though they may have no excavation.
    boolean fullStudio(){return biomePlot||!voids.isEmpty();}
    int limit=3,frameTop=3,shellRetries;
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args){
        if(!(sender instanceof RemoteConsoleCommandSender||sender instanceof ConsoleCommandSender))return true;
        try{
            if(args.length==1&&args[0].equals("diff")&&name!=null){
                publishDiff(sender);return true;
            }
            if(args.length>0){
                if(trial()){sender.sendMessage("Trial locked. Use workshop without arguments for status.");return true;}
                if(args[0].equals("roof")||args[0].equals("repairroof")){
                    active=false;
                    boolean fixture=args[0].equals("roof");
                    if(fixture&&!Files.exists(data("drill.enabled")))throw new IllegalStateException("Requires disposable drill plot");
                    roof=new RoofTrial(this,args[1],args[2],fixture);active=true;
                }else if(args[0].equals("inspect")){
                    if(name!=null||!Files.exists(data("studio.html"))||Files.exists(data("drill.enabled"))
                        ||!Files.exists(data("Alder.ledger"))||Files.exists(data("Alder.orders")))
                        throw new IllegalStateException("Requires a stopped studio checkpoint");
                    String tail=Files.readAllLines(data("trial.log")).getLast();
                    if(!tail.endsWith(" Alder DONE jobs=0")&&!tail.endsWith(" Alder STALLED jobs=0"))throw new IllegalStateException("Incomplete checkpoint");
                    for(Worker w:crew){
                        var player=Bukkit.getPlayerExact("NPC_"+w.who);
                        if(player==null||player.isOp()||player.getGameMode()!=GameMode.SURVIVAL||player.getWorld()!=world)
                            throw new IllegalStateException("Waiting for Survival crew");
                    }
                    single=integrated=true;limit=19;load("Alder");
                    ticks+=Integer.parseInt(tail.split(" ")[0]);
                    stage=Stage.PATCH;logStage("resumed_inspection");snapshot();
                    begin(Stage.PATCH);active=true;
                }else if(args[0].equals("trial")){
                    if(name!=null||Files.exists(data("trial.log")))throw new IllegalStateException("Requires fresh lab");
                    single=Files.exists(data("studio.html"));
                    integrated=args.length==2&&args[1].equals("roofs");
                    if(single&&!integrated)throw new IllegalStateException("Studio requires trial roofs");
                    if(integrated&&Files.exists(data("drill.enabled")))throw new IllegalStateException("No fixtures in a house run");
                    limit=19;load("Alder");
                    if(fullStudio())for(Worker w:crew){
                        var boots=new ItemStack(Material.DIAMOND_BOOTS);
                        boots.addEnchantment(org.bukkit.enchantments.Enchantment.FEATHER_FALLING,4);
                        Bukkit.getPlayerExact("NPC_"+w.who).getInventory().setBoots(boots);
                    }
                    // Keep the first phase check 12 ticks after dispatch,
                    // independent of server startup and RCON timing.
                    if(single&&fullStudio())phaseOffset=(ticks+12)%20;
                    startedTick=ticks;startedNanos=System.nanoTime();
                    begin(Stage.EXCAVATE);active=true;
                }else active=false;
                if(args[0].equals("audit")){active=true;}
                if(args[0].equals("tasks")||args[0].equals("clean")||args[0].equals("all")){
                    orders.clear();cleaning=args[0].equals("clean");
                    if(args[0].equals("all"))orders.putAll(plan);
                    if(cleaning){
                        temp.removeIf(t->t.getType()!=Material.DIRT);
                        for(Block t:temp)orders.put(t,new Cell(0,t.getY()-Y,0,"air",Map.of()));
                    }else if(Files.exists(data(name+".orders"))){
                        for(int[] a:JSON.fromJson(Files.readString(data(name+".orders")),int[][].class)){
                            if(Math.abs(a[0])>17||Math.abs(a[2])>17||a[1]< -2||a[1]>19)throw new IllegalArgumentException();
                            Block t=world.getBlockAt(origin+a[0],Y+a[1],a[2]);
                            Cell c=switch(a[3]){
                                case 0->new Cell(a[0],a[1],a[2],"air",Map.of());
                                case 1->DIRT;
                                default->plan.get(t);
                            };
                            if(c==null)continue;
                            orders.put(t,c);
                        }
                    }
                    for(Worker w:crew)w.reset();
                    last=ticks;active=true;
                }
                if(args[0].equals("dig")){
                    var w=crew[args[1].equals("Alder")?0:1];Player p=Bukkit.getPlayerExact("NPC_"+w.who);
                    Block b=world.getBlockAt(origin+Integer.parseInt(args[2]),Y+Integer.parseInt(args[3]),Integer.parseInt(args[4]));
                    if(p!=null&&p.getGameMode()==GameMode.SURVIVAL&&p.getWorld()==world&&p.getEyeLocation().distanceSquared(center(b))<20)
                        sender.sendMessage("Removed "+w.dismantle(p,b));
                }
                if(args[0].equals("free")){
                    Player p=Bukkit.getPlayerExact("NPC_"+args[1]);
                    if(p!=null&&p.getGameMode()==GameMode.SURVIVAL&&p.getWorld()==world)
                        for(Block b:plan.keySet())if(b.getType()==Material.SPRUCE_FENCE&&p.getEyeLocation().distanceSquared(center(b))<8&&hit(p.getEyeLocation(),b,null,false)!=null){
                            give(p,Material.DIAMOND_AXE);p.breakBlock(b);break;
                        }
                }
                if(args[0].equals("start")){
                    if(!Set.of("Alder","Willow").contains(args[1]))return true;
                    limit=Integer.parseInt(args[2]);load(args[1]);active=true;
                }
                if(args[0].equals("resume")){last=ticks;for(var w:crew)w.reset();active=true;}
            }
            if(name==null){sender.sendMessage("No plan");return true;}
            int ok=0,types=0;
            List<Object> missing=new ArrayList<>();
            for(var e:plan.entrySet()){
                var b=e.getKey();var c=e.getValue();
                if(b.getType()==c.type())types++;
                if(c.matches(b))ok++;else missing.add(List.of(c.x,c.y,c.z,c.id,b.getBlockData().getAsString()));
            }
            sender.sendMessage(name+" stage="+stage+" active="+active+" type="+types+" exact="+ok+"/"+plan.size()+" temporary="+temp.size()+" placed="+placed+" idle="+(ticks-last));
            for(var w:crew)sender.sendMessage(w.status());
            if(args.length>0)snapshot();
        }catch(Exception e){sender.sendMessage(e.toString());e.printStackTrace();}
        return true;
    }
    void tick(){
        ticks++;
        if(!active)return;
        if(trial()){
            try{
                if(single&&startedNanos!=0&&ticks-startedTick==80000)
                    Files.writeString(data("80000-ms.txt"),Long.toString((System.nanoTime()-startedNanos)/1_000_000));
                if(single&&ticks%400==0)publishDiff(null);
                if(stage==Stage.EXIT||stage==Stage.CROSS||stage==Stage.REGROUP){transit();return;}
                if(ticks%20==phaseOffset){if(roof!=null)roof.advance();else advance();}
                if(single&&!active&&!trial())publishDiff(null);
                if(!active||stage==Stage.EXIT||stage==Stage.REGROUP)return;
            }catch(Exception e){active=false;logStage(e.toString());save();return;}
        }else if(ticks-last>3600){active=false;save();return;}
        for(Worker w:crew){
            Player p=Bukkit.getPlayerExact("NPC_"+w.who);
            if(p==null||p.isOp()||p.isDead()||p.getGameMode()!=GameMode.SURVIVAL||p.getWorld()!=world||p.getHealth()<10||
               Math.abs(p.getX()-origin)>22||Math.abs(p.getZ())>22||p.getY()<Y-3||p.getY()>Y+23){active=false;save();return;}
            w.tick(p);
        }
        if(ticks%200==0)save();
    }
    static String pos(Block b){return b==null?"-":b.getX()+","+(b.getY()-Y)+","+b.getZ();}
    static Location center(Block b){return b.getLocation().add(.5,.5,.5);}
    boolean open(Block b){
        // Carpet is 1/16 block high. Walking over it keeps the player's feet
        // in the same block even though the collision shape is non-empty.
        return sequenceRooms&&b.getType().name().endsWith("_CARPET")||
            b.isPassable()&&!b.isLiquid()||fullStudio()&&stage!=null&&stage.ordinal()>=Stage.FINISH.ordinal()&&
            b.getBlockData() instanceof org.bukkit.block.data.type.Door;
    }
    static boolean floor(Block b){return b.getType().isSolid()&&!b.getType().name().contains("FENCE")&&b.getBoundingBox().getHeight()>=.48;}
    boolean safe(Block b){return open(b)&&open(b.getRelative(0,1,0))&&floor(b.getRelative(0,-1,0));}
    static double dist(Block a,Block b){return a.getLocation().distanceSquared(b.getLocation());}
    static int sign(String dir){return switch(dir){case "east"->-90;case "west"->90;case "north"->180;default->0;};}
    record Click(Block against,BlockFace face,Vector point){}
    Click hit(Location eye,Block b,BlockFace face,boolean upper){
        if(b.isEmpty()||b.isLiquid())return null;
        var box=b.getBoundingBox();
        var v=box.getCenter();
        // Aim just inside the closest visible surface of a full dirt cube.
        // A ray must still hit this block within normal interaction range.
        if(face==null&&finalCleanup()&&temp.contains(b)){
            Vector near=eye.toVector().subtract(v);
            near.setX(Math.clamp(near.getX(),-.45,.45));
            near.setY(Math.clamp(near.getY(),-.45,.45));
            near.setZ(Math.clamp(near.getZ(),-.45,.45));
            Click click=trace(eye,b,null,v.clone().add(near));
            if(click!=null)return click;
        }
        if(face!=null){
            var normal=face.getDirection();
            v.add(normal.clone().multiply(.5*(Math.abs(normal.getX())*box.getWidthX()+Math.abs(normal.getY())*box.getHeight()+Math.abs(normal.getZ())*box.getWidthZ())));
            if(face.getModY()==0)v.setY(box.getMinY()+box.getHeight()*(upper?.77:.23));
        }
        if(face==BlockFace.UP&&b.getType().name().endsWith("_FENCE"))v.setY(b.getY()+1);
        Click center=trace(eye,b,face,v);
        // From the deck above a beam, the bottom of its end grain can be
        // occluded by the previous course. Probe the visible lip, still
        // requiring the real ray to reach this exact face in normal range.
        if(sequenceRooms&&center==null&&face!=null&&face.getModY()==0&&box.getHeight()>.9){
            for(double h:new double[]{.95,.05,.5}){
                Vector edge=v.clone().setY(box.getMinY()+h*box.getHeight());
                Click alt=trace(eye,b,face,edge);
                if(alt!=null)return alt;
            }
        }
        if(center!=null||!trial()||face!=BlockFace.UP||b.getLocation().distanceSquared(eye)>32)return center;
        for(double dx:new double[]{-.28,.28})for(double dz:new double[]{-.28,.28}){
            Click side=trace(eye,b,face,v.clone().add(new Vector(dx,0,dz)));
            if(side!=null)return side;
        }
        return null;
    }
    Click trace(Location eye,Block b,BlockFace face,Vector v){
        Vector delta=v.clone().subtract(eye.toVector());
        if(delta.lengthSquared()>4.49*4.49||delta.lengthSquared()<.0001)return null;
        var r=world.rayTraceBlocks(eye,delta,4.49,FluidCollisionMode.NEVER,false);
        if(r==null||!b.equals(r.getHitBlock())||face!=null&&r.getHitBlockFace()!=face)return null;
        return new Click(b,r.getHitBlockFace(),r.getHitPosition());
    }
    Click find(Location eye,Block target,Cell c){
        Material t=target.getType();
        if(!t.isAir()&&!target.isLiquid()){
            if(c.crop()&&t==c.type())return hit(eye,target,null,false);
            if(c.id.equals("farmland")||c.id.equals("dirt_path"))return hit(eye,target,BlockFace.UP,false);
            return hit(eye,target,null,false);
        }
        boolean top=c.prop("half").equals("top")||c.prop("type").equals("top");
        for(BlockFace f:FACES){
            if(c.id.equals("ladder")||c.id.endsWith("_trapdoor")&&f.getModY()==0&&!c.prop("facing").isEmpty()){
                if(!f.name().equalsIgnoreCase(c.prop("facing")))continue;
            }
            if((c.id.endsWith("_log")||c.id.equals("iron_chain"))&&!c.prop("axis").isEmpty()){
                String axis=f.getModX()!=0?"x":f.getModY()!=0?"y":"z";
                if(!axis.equals(c.prop("axis")))continue;
            }
            if(c.id.endsWith("_stairs")&&(top?f==BlockFace.UP:f==BlockFace.DOWN))continue;
            if((c.id.endsWith("_slab")||c.id.endsWith("_trapdoor")&&!c.prop("half").isEmpty())&&f==(top?BlockFace.UP:BlockFace.DOWN))continue;
            if((c.crop()||c.id.equals("torch"))&&f!=BlockFace.UP)continue;
            if(c.id.equals("lantern")&&f!=(c.prop("hanging").equals("true")?BlockFace.DOWN:BlockFace.UP))continue;
            Block b=target.getRelative(f.getOppositeFace());
            if(b.isEmpty()||b.isLiquid()||b.getType().name().endsWith("_DOOR")||b.getType().name().endsWith("_BED"))continue;
            if(b.getType()==Material.SHORT_GRASS||b.getType()==Material.TALL_GRASS||
                b.getType()==Material.FERN||b.getType()==Material.LARGE_FERN)continue;
            Click h=hit(eye,b,f,top);
            if(h!=null){
                if((roof!=null||integrated)&&f.getModY()==0&&(c.id.endsWith("_stairs")||c.id.endsWith("_slab")||c.id.endsWith("_trapdoor")&&!c.prop("half").isEmpty())&&
                    (h.point.getY()-b.getY()>.5)!=top)continue;
                return h;
            }
        }
        return null;
    }
    void give(Player p,Material m){
        // The lab supplies one unit at a time into the working slot.
        if(p.getInventory().getItemInMainHand().getType()!=m)
            p.getInventory().setItemInMainHand(new ItemStack(m));
    }
    // Record only material changes caused by this crew's own click. A
    // replaceable anchor can consume a placement intended for its neighbor.
    final Map<Block,Material> misplaced=new HashMap<>();
    boolean use(Player p,Block target,Cell c,Click h){
        Material item=c.item();
        if(c.crop()&&target.getType()==c.type())item=Material.BONE_MEAL;
        boolean interact=target.getType()==c.type()&&c.id.endsWith("_trapdoor");
        if(interact)item=Material.AIR;
        boolean pot=target.getType()==Material.FLOWER_POT&&c.id.startsWith("potted_");
        if(pot)item=Material.valueOf(c.id.substring(7).toUpperCase(Locale.ROOT));
        if(c.id.equals("farmland")&&target.isEmpty())item=Material.DIRT;
        give(p,item);
        var n=((CraftPlayer)p).getHandle();
        var delta=h.point.clone().subtract(p.getEyeLocation().toVector());
        if(delta.lengthSquared()>4.5*4.5)return false;
        var aim=p.getEyeLocation().setDirection(delta);
        float yaw=aim.getYaw();
        if(!c.prop("facing").isEmpty()){
            yaw=sign(c.prop("facing"));
            if(Set.of("chest","furnace","blast_furnace","smoker","stonecutter","barrel","loom","lectern").contains(c.id))yaw+=180;
            if(c.id.endsWith("_trapdoor")&&h.face.getModY()!=0)yaw+=180;
            if(c.id.equals("anvil"))yaw-=90;
        }
        p.setRotation(yaw,c.id.equals("barrel")&&!c.prop("facing").isEmpty()?0:aim.getPitch());
        Block b=h.against;
        var point=new Vec3(h.point.getX(),h.point.getY(),h.point.getZ());
        var hit=new BlockHitResult(point,Direction.valueOf(h.face.name()),new BlockPos(b.getX(),b.getY(),b.getZ()),false);
        Material anchorBefore=b.getType();
        String prev=target.getBlockData().getAsString();
        n.setShiftKeyDown(!interact&&!pot);
        try{
            if(item==Material.WATER_BUCKET)n.gameMode.useItem(n,n.level(),n.getMainHandItem(),InteractionHand.MAIN_HAND);
            else n.gameMode.useItemOn(n,n.level(),n.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        }finally{n.setShiftKeyDown(false);}
        if(single&&!b.equals(target)&&item.isBlock()&&b.getType()==item&&anchorBefore!=item&&
            wholeModel().containsKey(b)&&wholeModel().get(b).type()!=item){
            misplaced.put(b,item);
            logStage("misplaced="+pos(b)+" material="+item);
        }
        boolean changed=!target.getBlockData().getAsString().equals(prev);
        if(changed){
            p.swingMainHand();
            if(item!=Material.AIR)spent.merge(item.name(),1,Integer::sum);
        }
        return changed;
    }
    static final Cell DIRT=new Cell(0,0,0,"dirt",Map.of());
    class Worker {
        final String who;final int side;
        Worker(String who,int side){this.who=who;this.side=side;}
        Block goal,stand;
        int action,age,delay,stuck;
        Block base;
        int lift;
        Block feet(Player p){return p.getLocation().add(0,.35,0).getBlock();}
        Location prev;
        Deque<Block> route=new ArrayDeque<>();
        Map<Block,Integer> avoid=new HashMap<>();
        void release(){
            if(goal!=null)claims.remove(goal,this);
            goal=stand=base=stepOff=null;lift=0;route.clear();age=action=stuck=0;
        }
        void reset(){release();avoid.clear();blocked.clear();delay=0;prev=null;success=recovery=ticks;}
        final Map<Lift,Integer> badStance=new HashMap<>();
        boolean tried(Block target,Block from){
            return sequenceRooms&&badStance.getOrDefault(new Lift(target,from),0)>ticks;
        }
        void fail(){
            if(sequenceRooms&&stand!=null&&goal!=null){
                badStance.put(new Lift(goal,stand),ticks+1600);
                if(badStance.size()>512)badStance.values().removeIf(until->until<=ticks);
            }
            if(finalCleanup()&&goal!=null&&stand!=null){
                handoffs.put(goal,new Handoff(this,ticks+400));
                if(lift>0){
                    failedLifts.put(new Lift(goal,stand),ticks+6000);
                    logStage("failed_lift="+who+" target="+pos(goal)+" base="+pos(stand)+" age="+age);
                }
            }
            if(!route.isEmpty())blocked.put(route.peek(),ticks+180);
            if(goal!=null)avoid.put(goal,ticks+(trial()?240:1400));
            if(roof!=null&&goal!=null&&stand!=null)roof.failures.computeIfAbsent(goal,k->new HashSet<>()).add(stand);
            release();
        }
        String status(){
            var p=Bukkit.getPlayerExact("NPC_"+who);
            return who+" "+(p==null?"offline":pos(p.getLocation().getBlock())+" "+p.getGameMode())+" -> "+pos(goal)+" from "+pos(stand)+" via "+pos(route.peek())+" age="+age+" action="+action;
        }
        Map<Block,Block> paths(Block start){return paths(start,false);}
        Map<Block,Block> paths(Block start,boolean outside){
            Player actor=Bukkit.getPlayerExact("NPC_"+who);
            ItemStack boots=actor.getInventory().getBoots();
            boolean longDrop=actor.getHealth()>=18&&boots!=null&&boots.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FEATHER_FALLING)>=4;
            Map<Block,Block> seen=new LinkedHashMap<>();
            seen.put(start,null);
            ArrayDeque<Block> q=new ArrayDeque<>();q.add(start);
            while(!q.isEmpty()&&seen.size()<(stage==Stage.PATCH?2900:1650)){
                Block at=q.remove();
                for(int i=1;i<=4;i++){
                    Block next=at.getRelative(FACES[i]);
                    if(Math.abs(next.getX()-origin)>19||Math.abs(next.getZ())>19)continue;
                    for(int dy:fullStudio()&&longDrop?new int[]{0,1,-1,-2,-3,-4,-5,-6,-7,-8,-9,-10}:roof!=null?new int[]{0,1,-1,-2,-3,-4,-5}:new int[]{0,1,-1,-2,-3}){
                        Block dest=next.getRelative(0,dy,0);
                        if(seen.containsKey(dest))break;
                        if(outside){
                            if(dest.getY()>Y+1||dest.getY()<Y)continue;
                            Cell base=wholeModel().get(dest.getRelative(BlockFace.DOWN));
                            if(base!=null&&!Set.of("grass_block","gravel","dirt_path","dirt","sand").contains(base.id))continue;
                        }
                        if(blocked.getOrDefault(dest,0)>ticks)continue;
                        if(trial()&&dest.getY()<Y&&start.getY()>=Y&&!voids.contains(dest))continue;
                        // Once the cellar is furnished, a chest is a bad step
                        // under its low ceiling. Capping it from that stance
                        // repeatedly forces the builder to reopen the floor.
                        if(fullStudio()&&stage.ordinal()>=Stage.GROUND.ordinal()&&dest.getY()<Y&&
                            dest.getRelative(BlockFace.DOWN).getType()==Material.CHEST)continue;
                        if(roof!=null&&!fullStudio()&&!roof.exterior(dest))continue;
                        if(trial()&&confined.contains(dest)&&!confined.contains(start))continue;
                        if(dy< -5){
                            boolean clear=true;
                            for(int h=-5;h>dy;h--)if(!open(next.getRelative(0,h,0))){clear=false;break;}
                            if(!clear)break;
                        }
                        if(dy< -3&&(!open(next.getRelative(0,-3,0))||dy< -4&&!open(next.getRelative(0,-4,0))))continue;
                        if(dy< -1&&!open(next.getRelative(0,-1,0))||dy< -2&&!open(next.getRelative(0,-2,0))||!safe(dest)||dy>0&&!open(at.getRelative(0,2,0))||dy<0&&!open(next.getRelative(0,1,0)))continue;
                        seen.put(dest,at);q.add(dest);break;
                    }
                }
            }
            return seen;
        }
        void walk(Player p){
            Location l=p.getLocation();
            Block next=route.peek();
            if(!safe(next)){fail();return;}
            if(fullStudio()&&next.getBlockData() instanceof org.bukkit.block.data.type.Door door&&!door.isOpen()){
                Click click=hit(p.getEyeLocation(),next,null,false);
                if(click==null)click=hit(p.getEyeLocation(),next.getRelative(BlockFace.UP),null,false);
                if(click==null){fail();return;}
                // Use the door normally. A door state without an explicit open
                // property permits either position in the original model.
                give(p,Material.AIR);
                var n=((CraftPlayer)p).getHandle();
                Block b=click.against;var v=click.point;
                n.gameMode.useItemOn(n,n.level(),n.getMainHandItem(),InteractionHand.MAIN_HAND,
                    new BlockHitResult(new Vec3(v.getX(),v.getY(),v.getZ()),Direction.valueOf(click.face.name()),
                    new BlockPos(b.getX(),b.getY(),b.getZ()),false));
                delay=3;return;
            }
            Vector v=next.getLocation().add(.5,0,.5).subtract(l).toVector();
            double dy=v.getY();v.setY(0);
            if(v.length()<.27&&Math.abs(dy)<.6){route.remove();stuck=0;return;}
            if(prev!=null&&l.distanceSquared(prev)<.0004)stuck++;else stuck=0;
            prev=l;
            if(stuck>10||v.length()>2.3||dy>1.65){fail();return;}
            if(v.length()<.015){if(p.isOnGround())fail();return;}
            double speed=Math.min(.24,v.length()*.48);
            p.setRotation(l.setDirection(v).getYaw(),0);
            p.setVelocity(v.normalize().multiply(speed).setY(p.isOnGround()?dy>.55?.42:0:p.getVelocity().getY()));
        }
        boolean anchor(Block b,Cell c){
            if(!b.isEmpty())return true;
            for(BlockFace f:FACES){
                if((c.id.endsWith("_log")||c.id.equals("iron_chain"))&&!c.prop("axis").isEmpty()&&!c.prop("axis").equals(f.getModX()!=0?"x":f.getModY()!=0?"y":"z"))continue;
                if(c.id.endsWith("_stairs")&&(c.prop("half").equals("top")?f==BlockFace.UP:f==BlockFace.DOWN))continue;
                if((c.id.equals("ladder")||c.id.endsWith("_trapdoor")&&f.getModY()==0&&!c.prop("facing").isEmpty())&&!f.name().equalsIgnoreCase(c.prop("facing")))continue;
                if(!b.getRelative(f.getOppositeFace()).isEmpty())return true;
            }
            return false;
        }
        boolean allowed(Block b,Cell c){
            if(stage==Stage.PATCH&&covers.containsValue(b)&&Arrays.stream(FACES).noneMatch(f->b.getRelative(f).isEmpty()))return false;
            if(stage==Stage.PATCH&&c.id.equals("dirt_path")&&b.getRelative(BlockFace.UP).getType().name().endsWith("_STAIRS"))return false;
            if(!fullStudio()&&cleaning&&temp.contains(b.getRelative(BlockFace.UP)))return false;
            if(finalCleanup()){
                Handoff h=handoffs.get(b);
                if(h!=null&&h.actor==this&&ticks<h.until)return false;
            }
            if(cleaning)for(Worker peer:crew){
                Player actor=Bukkit.getPlayerExact("NPC_"+peer.who);
                if(actor!=null&&peer.feet(actor).getX()==b.getX()&&peer.feet(actor).getZ()==b.getZ()&&peer.feet(actor).getY()>b.getY())return false;
            }
            if(c.id.equals("air"))return !b.isEmpty()&&!b.isLiquid()&&!claims.containsKey(b)&&avoid.getOrDefault(b,0)<=ticks;
            if(fullStudio()&&stage==Stage.FINISH&&c.id.endsWith("_door")&&c.y==1&&ticks-began<1600)return false;
            if(c.y>limit||c.second()||c.matches(b)||claims.containsKey(b)||avoid.getOrDefault(b,0)>ticks)return false;
            if(roof!=null&&!roof.ready(b,c))return false;
            // A ridge slab can be the only remaining entrance to an enclosed
            // beam. Keep it off until its backing is actually in place, even
            // when the separate roof phase cannot see the main task queue.
            if(sequenceRooms&&c.y>11&&c.id.endsWith("_planks")){
                // Behind a chimney a gable infill may only be exposed from
                // above. Do not bridge it with a ridge beam until it is placed.
                Block below=b.getRelative(BlockFace.DOWN);
                Cell infill=wholeModel().get(below);
                if(infill!=null&&infill.id.equals("calcite")&&!infill.matches(below))return false;
            }
            if(sequenceRooms&&c.id.endsWith("_slab")){
                Block backing=b.getRelative(BlockFace.DOWN);
                Cell core=wholeModel().get(backing);
                if(core!=null&&core.id.endsWith("_planks")&&enclosed.contains(backing)&&!core.matches(backing))return false;
            }
            if(!anchor(b,c))return false;
            if(sequenceRooms&&roof==null&&c!=DIRT&&(stage==Stage.FRAME||stage==Stage.SHELL)&&ticks-improved<600){
                // Leave a vertical access shaft over unfinished interiors and buried joints.
                Block down=b.getRelative(BlockFace.DOWN);
                Cell under=orders.get(down);
                if(under!=null&&under!=DIRT&&down.isEmpty()&&!under.second()&&
                    (enclosed.contains(down)||under.id.endsWith("_log")||under.id.endsWith("_carpet")))return false;
                if(!enclosed.contains(b))for(BlockFace f:FACES){
                    Block near=b.getRelative(f);
                    if(enclosed.contains(near)&&orders.containsKey(near)&&near.isEmpty()&&
                        near.getRelative(BlockFace.DOWN).getType().isSolid())return false;
                }
            }
            // A bookcase can be the last route into a thick wall. Install
            // its backing first even if the other framing jobs have stalled.
            if(single&&c.id.equals("bookshelf")&&(stage==Stage.FRAME||stage==Stage.SHELL)){
                for(int i=1;i<=4;i++){
                    Block wall=b.getRelative(FACES[i]);
                    Cell back=orders.get(wall);
                    if(back!=null&&back.id.endsWith("_planks")&&wall.isEmpty()&&
                        Arrays.stream(FACES).allMatch(f->plan.containsKey(wall.getRelative(f))))return false;
                }
            }
            // Leave one side of enclosed wall cores accessible until the
            // mason can fill them. Release the preference if work stalls.
            if(single&&roof==null&&c!=DIRT&&c.type().isOccluding()&&c.y>=1&&
                ticks-improved<250&&(stage==Stage.FRAME||stage==Stage.SHELL)){
                for(BlockFace face:FACES){
                    Block neighbor=b.getRelative(face);
                    Cell inner=orders.get(neighbor);
                    if(inner==null||inner==DIRT||!inner.type().isOccluding()||!neighbor.isEmpty())continue;
                    int sides=0;
                    for(int i=1;i<=4;i++){
                        Cell side=plan.get(neighbor.getRelative(FACES[i]));
                        if(side!=null&&side.type().isOccluding())sides++;
                    }
                    if(sides==4&&neighbor.getRelative(BlockFace.DOWN).getType().isSolid()&&
                        !inner.id.endsWith("_log"))return false;
                }
            }
            if(trial()&&c!=DIRT){
                Cell below=orders.get(b.getRelative(BlockFace.DOWN));
                if(below!=null&&below.y<0&&!below.matches(b.getRelative(BlockFace.DOWN))&&ticks-began<450)return false;
            }
            for(Worker peer:crew){
                Player actor=Bukkit.getPlayerExact("NPC_"+peer.who);
                if(actor!=null&&peer.feet(actor).getRelative(0,2,0).equals(b))return false;
            }
            if(c.soft()&&limit<12)return false;
            if(c.id.equals("spruce_fence")&&limit<12)return false;
            if(c.crop()&&b.getType()==c.type())return c.prop("age").equals("7");
            if(!b.isEmpty()&&b.getType()!=Material.GRASS_BLOCK&&b.getType()!=Material.DIRT&&b.getType()!=Material.FLOWER_POT&&
              !(c.id.endsWith("_trapdoor")&&b.getType()==c.type()))return false;
            if(c.crop()&&b.getRelative(BlockFace.DOWN).getType()!=Material.FARMLAND)return false;
            // Seal raised irrigation channels before using the bucket. A
            // flowing water block would otherwise block floor/tilling jobs.
            if(integrated&&c.id.equals("water")&&c.y>=0){
                for(int i=1;i<=4;i++){
                    Block rim=b.getRelative(FACES[i]);
                    Cell want=plan.get(rim);
                    if(want!=null&&want.id.equals("water"))continue;
                    if(!floor(rim))return false;
                }
            }
            if(c.id.equals("water")&&!b.isEmpty())return true;
            if(sequenceRooms&&c.id.equals("lantern")&&!c.prop("hanging").equals("true")&&
                b.getRelative(BlockFace.DOWN).getType()==Material.CHEST)return false;
            if(c.id.equals("lantern")&&b.getRelative(c.prop("hanging").equals("true")?BlockFace.UP:BlockFace.DOWN).isEmpty())return false;
            if(c.id.equals("farmland")&&b.getRelative(BlockFace.UP).getType().isSolid())return false;
            return true;
        }
        boolean climb(Player p){
            Block f=feet(p);
            if(f.getY()>=lift&&p.isOnGround())return true;
            if(base==null){
                if(!p.isOnGround())return false;
                // Never seal a disposable lift in a narrow attic channel.
                if(sequenceRooms&&f.getY()>=Y+9&&wholeModel().containsKey(f.getRelative(BlockFace.UP))
                    &&Arrays.stream(FACES).filter(side->wholeModel().containsKey(f.getRelative(side))).count()>=3){
                    fail();return false;
                }
                if(!f.isEmpty()||!open(f.getRelative(0,3,0))){fail();return false;}
                Vector move=f.getLocation().add(.5,0,.5).subtract(p.getLocation()).toVector().setY(0);
                if(move.length()>.22){p.setVelocity(move.normalize().multiply(.11));return false;}
                base=f;
                p.setVelocity(new Vector(0,.42,0));return false;
            }
            if(p.getY()>=base.getY()+1.01){
                Click h=hit(p.getEyeLocation(),base.getRelative(BlockFace.DOWN),BlockFace.UP,false);
                if(h==null||!use(p,base,DIRT,h)){fail();return false;}
                temp.add(base);base=null;delay=3;
            }else if(p.isOnGround()){fail();}
            return false;
        }
        boolean landing(Player p,Block under){
            // Only step down onto a known solid surface. For a short drop off
            // foliage, reserve more health than the possible fall damage.
            int max=p.getHealth()>=18?5:3;
            for(int dy=1;dy<=max;dy++){
                Block b=under.getRelative(0,-dy,0);
                if(floor(b))return true;
                if(!open(b))return false;
            }
            return false;
        }
        boolean lower(Player p){
            Block under=feet(p).getRelative(BlockFace.DOWN);
            if(!temp.contains(under)||!p.isOnGround()||!landing(p,under))return false;
            if(hit(p.getEyeLocation(),under,BlockFace.UP,false)==null)return false;
            give(p,Material.DIAMOND_SHOVEL);
            if(!p.breakBlock(under))return false;
            temp.remove(under);delay=5;return true;
        }
        boolean dismantle(Player p,Block b){
            if(!temp.contains(b)&&(!plan.containsKey(b)||!plan.get(b).matches(b))&&
                !(orders.containsKey(b)&&orders.get(b).id.equals("air")))return false;
            for(Worker other:crew){
                Player actor=Bukkit.getPlayerExact("NPC_"+other.who);
                if(actor==null)continue;
                Block feet=other.feet(actor);
                if(feet.getX()==b.getX()&&feet.getZ()==b.getZ()&&feet.getY()>b.getY()&&
                    (actor!=p||feet.getY()!=b.getY()+1||!landing(p,b)))return false;
            }
            if(hit(p.getEyeLocation(),b,null,false)==null)return false;
            Material m=b.getType();
            give(p,m==Material.DIRT?Material.DIAMOND_SHOVEL:m.name().contains("LOG")||m.name().contains("PLANKS")?Material.DIAMOND_AXE:Material.DIAMOND_PICKAXE);
            if(!p.breakBlock(b))return false;
            p.swingMainHand();temp.remove(b);delay=8;
            for(Worker peer:crew)peer.avoid.put(b,ticks+450);
            return true;
        }
        boolean escape(Player p,Block here){
            if(trial()||cleaning||orders.size()<100)return false;
            var zone=paths(here);
            if(zone.size()>25||ticks-last<200)return false;
            if(zone.size()<=8){
                Block under=here.getRelative(BlockFace.DOWN);
                if(under.getType().name().endsWith("LEAVES")&&floor(under.getRelative(BlockFace.DOWN))&&dismantle(p,under))return true;
            }
            Block ceiling=here.getRelative(0,2,0);
            if(!open(ceiling)&&dismantle(p,ceiling))return true;
            for(Block pos:zone.keySet())for(int i=1;i<=4;i++){
                Block n=pos.getRelative(FACES[i]);
                if(zone.containsKey(n)||!floor(n.getRelative(BlockFace.DOWN)))continue;
                if(!open(n)&&dismantle(p,n))return true;
                if(!open(n.getRelative(BlockFace.UP))&&dismantle(p,n.getRelative(BlockFace.UP)))return true;
            }
            return false;
        }
        final Map<Block,Integer> blocked=new HashMap<>();
        int success,recovery;
        void swim(Player p){
            if(p.isInWater())p.setVelocity(new Vector(.13,.29,.07));
            else if(feet(p).getType()==Material.LADDER)p.setVelocity(new Vector(.12,.15,.12));
        }
        // Walk to an open apron. If enclosed, make a two-block opening in
        // our own work, keeping the removed cells in the repair plan.
        boolean recover(Player p,Block here,Map<Block,Block> zone){
            if(lower(p))return true;
            Block dest=null;
            double score=Double.MAX_VALUE;
            for(Block s:zone.keySet()){
                if(s.getY()!=Y||Math.max(Math.abs(s.getX()-origin),Math.abs(s.getZ()))<15)continue;
                double d=dist(here,s);
                if(d<score){score=d;dest=s;}
            }
            if(dest!=null){
                if(dest.equals(here)||stage==Stage.EXIT)return false;
                for(Block b=dest;!b.equals(here);b=zone.get(b))route.addFirst(b);
                return true;
            }
            Block under=here.getRelative(BlockFace.DOWN);
            if(roof!=null&&here.getY()>Y+1&&zone.size()<15){
                // Clear an overhanging step only when we can rebuild it.
                Block ceiling=here.getRelative(0,2,0);
                if(!cleaning&&plan.containsKey(ceiling)&&dismantle(p,ceiling))return true;
            }
            if(roof==null&&(!integrated||!roofTargets.containsKey(under))&&here.getY()>Y+1&&landing(p,under)&&
                (under.getType().name().endsWith("LEAVES")||!cleaning)&&dismantle(p,under))return true;
            if(cleaning)return false;
            // Prefer a door or fence to opening a wall. Never mine terrain.
            for(int pass=0;pass<2;pass++)for(Block s:zone.keySet())for(int i=1;i<=4;i++){
                Block n=s.getRelative(FACES[i]);
                if(zone.containsKey(n)||!floor(n.getRelative(BlockFace.DOWN)))continue;
                Block o=open(n)?n.getRelative(BlockFace.UP):n;
                if(integrated&&roofTargets.containsKey(o))continue;
                if(open(o)||(!temp.contains(o)&&(roof!=null||!plan.containsKey(o))))continue;
                if(pass==0&&!o.getType().name().matches(".*(DOOR|FENCE|GATE).*"))continue;
                if(stage==Stage.EXIT&&here.getY()>Y+1&&dist(here,o)>5)continue;
                if(integrated&&!open(n)&&!open(n.getRelative(BlockFace.UP))){
                    Block head=n.getRelative(BlockFace.UP);
                    if(!roofTargets.containsKey(head)&&dismantle(p,head))return true;
                }
                if(dismantle(p,o))return true;
                if(s.equals(here)||blocked.getOrDefault(s,0)>ticks)continue;
                for(Block b=s;!b.equals(here);b=zone.get(b))route.addFirst(b);
                return true;
            }
            return false;
        }
        // Find a reachable column adjoining a completed roof surface, then
        // walk off the temporary pillar. This lets the crew reach ridges that
        // are too far from any ground-level column for a direct placement.
        Block stepOff;
        int nextAscent;
        boolean approachRoof(Block feet,Map<Block,Block> paths,List<Block> jobs){
            if(ticks<nextAscent||feet.getY()>Y+4||cleaning)return false;
            nextAscent=ticks+320;
            double best=Double.MAX_VALUE;
            for(Block s:paths.keySet()){
                if((roof!=null&&(!roof.canLift(s)||s.getY()==Y+1))||!s.isEmpty()||!s.getRelative(BlockFace.DOWN).getType().isOccluding())continue;
                if(Math.abs(s.getX()-origin)>14||Math.abs(s.getZ())>14)continue;
                int cap=s.getY();
                while(cap<Y+(!fullStudio()?17:21)&&world.getBlockAt(s.getX(),cap,s.getZ()).isEmpty())cap++;
                if(cap<Y+7)continue;
                for(int i=1;i<=4;i++){
                    Block n=s.getRelative(FACES[i]);
                    int surface=world.getHighestBlockYAt(n.getX(),n.getZ());
                    if(surface<Y+4||surface+3>=cap||surface<=s.getY())continue;
                    Block roof=world.getBlockAt(n.getX(),surface,n.getZ());
                    if(confined.contains(roof.getRelative(BlockFace.UP))||!plan.containsKey(roof)||roof.getType().name().endsWith("LEAVES")||
                       !safe(roof.getRelative(BlockFace.UP))||paths.containsKey(roof.getRelative(BlockFace.UP)))continue;
                    for(Block b:jobs){
                        if(b.getY()<Y+(sequenceRooms?4:6)||fullStudio()&&stage!=null&&stage.ordinal()>=Stage.FINISH.ordinal()&&b.getY()<Y+9||orders.get(b).soft()||dist(b,roof)>85)continue;
                        double score=dist(b,roof)+dist(s,feet)*.04;
                        if(score>=best)continue;
                        best=score;goal=b;stand=s;lift=surface+1;stepOff=roof.getRelative(BlockFace.UP);
                    }
                }
            }
            if(goal==null)return false;
            for(Block t=stand;!t.equals(feet);t=paths.get(t))route.addFirst(t);
            claims.put(goal,this);
            return true;
        }
        // Fit lamps while the yard is open. Try a walk around the house
        // before routing through furniture. Fall back to normal pathing
        // when the builder is inside or the outside path is obstructed.
        boolean gardenRoute(Player p,Block feet,List<Block> jobs){
            if(gardenLights.isEmpty()||cleaning||roof!=null||feet.getY()>Y+1||
                !(stage==Stage.GARDEN||stage==Stage.FINISH||stage==Stage.PATCH))return false;
            Map<Block,Block> yard=null;
            for(Block target:jobs){
                if(!gardenLights.contains(target))continue;
                Block under=target.getRelative(BlockFace.DOWN);
                Cell support=plan.get(under);
                if(support!=null&&!support.matches(under))continue;
                if(yard==null)yard=paths(feet,true);
                for(Block s:yard.keySet()){
                    if(dist(s,target)>31||tried(target,s)||s.equals(target)||s.getRelative(BlockFace.UP).equals(target))continue;
                    Location eye=s.equals(feet)?p.getEyeLocation():s.getLocation().add(.5,1.62,.5);
                    if(find(eye,target,orders.get(target))==null)continue;
                    goal=target;stand=s;claims.put(target,this);
                    for(Block t=s;!t.equals(feet);t=yard.get(t))route.addFirst(t);
                    return true;
                }
            }
            return false;
        }
        boolean schedule(Player p){
            Block feet=feet(p);
            ArrayList<Block> jobs=new ArrayList<>();
            if(single)compareModel();
            for(var e:orders.entrySet()){
                Block b=e.getKey();Cell c=e.getValue();
                // Keep temporary work and deliberate access openings. Both
                // builders draw ordinary tasks from the same live difference.
                if(single&&c==wholeModel().get(b)&&!gaps.contains(b))continue;
                if(allowed(b,c))jobs.add(b);
            }
            if(stage==Stage.PATCH&&jobs.isEmpty())return false;
            jobs.sort(Comparator.comparingDouble(b->{
                Cell c=orders.get(b);
                if(roof!=null&&!cleaning)return dist(feet,b)+roof.rank(c,who);
                if(sequenceRooms&&(stage==Stage.FRAME||stage==Stage.SHELL)){
                    if(enclosed.contains(b))return -5000+60*c.y+dist(feet,b);
                    if(c.id.endsWith("_log")&&!c.prop("axis").equals("y"))return -2500+dist(feet,b);
                    if(c.id.endsWith("_carpet")||c.id.endsWith("_trapdoor"))return -1200+dist(feet,b);
                }
                // Work outward from the trunk before sealing the bottom of a canopy.
                if(fullStudio()&&c.id.endsWith("_leaves"))return 4000+100*leafDepth.getOrDefault(b,8)-4*c.y+dist(feet,b)*.02;
                if(single&&c.id.endsWith("_leaves"))return 4000-100*c.y+dist(feet,b)*.05;
                return dist(feet,b)+Math.max(0,c.y)*(cleaning?-20:60)+(c.x*side<0?35:0)+(c.soft()?2000:0);
            }));
            if(gardenRoute(p,feet,jobs))return true;
            Map<Block,Block> paths=null;
            for(Block b:jobs){
                if(tried(b,feet)||dist(feet,b)>25||single&&orders.get(b).id.endsWith("_leaves"))continue;
                Cell c=orders.get(b);
                if(roof!=null&&roof.failures.getOrDefault(b,Set.of()).contains(feet))continue;
                if(!feet.equals(b)&&!feet.getRelative(BlockFace.UP).equals(b)&&find(p.getEyeLocation(),b,c)!=null){
                    goal=b;stand=feet;claims.put(goal,this);return true;
                }
            }
            if(trial()&&(cleaning||integrated&&roof==null||feet.getY()<Y+5||roof!=null&&roof.insideColumn(feet))&&lower(p))return false;
            for(Block b:jobs){
                Cell c=orders.get(b);
                if(!tried(b,feet)&&(roof==null||!roof.failures.getOrDefault(b,Set.of()).contains(feet))&&dist(feet,b)<24&&find(p.getEyeLocation(),b,c)!=null&&!feet.equals(b)&&!feet.getRelative(BlockFace.UP).equals(b)){
                    goal=b;stand=feet;break;
                }
                if(paths==null)paths=paths(feet);
                if(roof!=null){
                    // A saved stance is a hint. Require a new walking path and clear click.
                    Block known=roof.remembered.get(b);
                    if(known!=null&&!known.equals(feet)&&paths.containsKey(known)&&!known.equals(b)&&
                       !known.getRelative(BlockFace.UP).equals(b)&&!roof.failures.getOrDefault(b,Set.of()).contains(known)&&
                       find(known.getLocation().add(.5,1.62,.5),b,c)!=null){
                        goal=b;stand=known;
                        for(Block t=stand;!t.equals(feet);t=paths.get(t))route.addFirst(t);
                        roof.reused++;break;
                    }
                }
                for(Block s:paths.keySet()){
                    if(tried(b,s)||roof!=null&&roof.failures.getOrDefault(b,Set.of()).contains(s))continue;
                    if(s.equals(feet)||s.equals(b)||s.getRelative(BlockFace.UP).equals(b)||Math.abs(s.getX()-b.getX())>4||Math.abs(s.getZ()-b.getZ())>4||dist(s,b)>31)continue;
                    Location eye=s.getLocation().add(.5,1.62,.5);
                    if(find(eye,b,c)==null)continue;
                    goal=b;stand=s;
                    for(Block t=s;!t.equals(feet);t=paths.get(t))route.addFirst(t);
                    break;
                }
                if(goal!=null)break;
            }
            if(goal==null&&lower(p))return false;
            if(trial()&&goal==null&&paths!=null&&ticks-success>100&&approachRoof(feet,paths,jobs))return true;
            if(trial()&&goal==null&&ticks-success>210&&ticks-recovery>200&&
                (feet.getY()>Y+1||!cleaning)&&ticks-improved<1200){
                recovery=ticks;
                if(recover(p,feet,paths==null?paths(feet):paths))return false;
            }
            if(goal==null&&paths!=null&&(!cleaning||trial())){
                for(Block b:jobs){
                    Cell c=orders.get(b);
                    for(Block s:paths.keySet()){
                        if(tried(b,s)||roof!=null&&(!roof.canLift(s)||roof.failures.getOrDefault(b,Set.of()).contains(s)))continue;
                        int height=b.getY()-s.getY();
                        int dx=s.getX()-b.getX(),dz=s.getZ()-b.getZ();
                        if(finalCleanup()&&(failedLifts.getOrDefault(new Lift(b,s),0)>ticks||
                           temp.contains(s.getRelative(BlockFace.DOWN))||!floor(s.getRelative(BlockFace.DOWN))))continue;
                        int extra=sequenceRooms&&!cleaning&&roof==null&&stage==Stage.FRAME?2:0;
                        if(height+extra<1||dx*dx+dz*dz>(cleaning&&fullStudio()&&repairs>0?20:14)||dx==0&&dz==0||!s.isEmpty()||
                            !s.getRelative(BlockFace.DOWN).getType().isOccluding())continue;
                        for(int up=1;up<=height+extra;up++){
                            Block step=s.getRelative(0,up-1,0);
                            if((roof!=null||integrated)&&plan.containsKey(step))break;
                            if(fullStudio()&&(house.containsKey(step)||voids.contains(step)))break;
                            if(!s.getRelative(0,up-1,0).isEmpty()||!s.getRelative(0,up+2,0).isEmpty())break;
                            if(up<height-4||confined.contains(s.getRelative(0,up,0)))continue;
                            Location eye=s.getLocation().add(.5,up+1.62,.5);
                            Click click=find(eye,b,c);
                            if(click==null)continue;
                            // Leave room for residual movement after jumping. We can
                            // descend the same empty column onto its permanent floor.
                            if(finalCleanup()&&eye.toVector().distanceSquared(click.point)>4.2*4.2)continue;
                            goal=b;stand=s;lift=s.getY()+up;
                            for(Block t=s;!t.equals(feet);t=paths.get(t))route.addFirst(t);
                            break;
                        }
                        if(goal!=null)break;
                    }
                    if(goal!=null)break;
                }
            }
            if(goal==null){if(!jobs.isEmpty())escape(p,feet);return false;}
            claims.put(goal,this);return true;
        }
        // A worker who just opened a core has a useful stance. Keep it
        // until the hole and the cover are restored when reach permits.
        boolean continueRepair(Player p,Block next){
            Cell want=plan.get(next);
            if(want==null||!next.isEmpty()||claims.containsKey(next)||find(p.getEyeLocation(),next,want)==null)return false;
            release();
            goal=next;stand=feet(p);claims.put(next,this);
            orders.put(next,want);
            delay=3;return true;
        }
        void tick(Player p){
            if(delay>0){delay--;return;}
            if(goal==null&&!route.isEmpty()){walk(p);return;}
            if(trial()&&goal==null&&p.isOnGround()&&ticks-success>170&&lower(p))return;
            if(++age>320){fail();return;}
            if(goal==null){
                if(!p.isOnGround()){
                    swim(p);
                    return;
                }
                age=0;
                if(!schedule(p)){delay=24;return;}
            }
            if(!route.isEmpty()){walk(p);return;}
            if(lift>0&&!climb(p))return;
            if(stepOff!=null){
                Block dest=stepOff;
                release();route.add(dest);return;
            }
            if(!p.isOnGround())return;
            Cell c=orders.get(goal);
            if(c.matches(goal)){release();return;}
            if(c.id.equals("air")){
                if(dismantle(p,goal)){
                    if(finalCleanup()){
                        handoffs.remove(goal);
                        if(lift>0)logStage("removed_from_lift="+who+" target="+pos(goal)+" base="+pos(stand));
                    }
                    if(stage==Stage.PATCH&&misplaced.remove(goal)!=null)orders.put(goal,plan.get(goal));
                    if(stage==Stage.PATCH&&covers.containsKey(goal)){
                        Block core=covers.get(goal);
                        logStage("exposed="+pos(core));
                        if(continueRepair(p,core))return;
                    }
                    if(roof!=null&&roof.repair&&!cleaning&&plan.containsKey(goal)){
                        roof.opened.add(goal);
                        orders.put(goal,plan.get(goal));
                    }
                    last=ticks;release();
                }else fail();
                return;
            }
            Click h=find(p.getEyeLocation(),goal,c);
            if(h==null){fail();return;}
            if((goal.getType()==Material.GRASS_BLOCK||goal.getType()==Material.DIRT)&&!Set.of("dirt_path","farmland").contains(c.id)){
                give(p,Material.DIAMOND_SHOVEL);
                if(!p.breakBlock(goal)){fail();return;}temp.remove(goal);
                p.swingMainHand();delay=4;return;
            }
            if(!use(p,goal,c,h)){fail();return;}
            if(c.matches(goal)){
                if(roof!=null&&plan.containsKey(goal))roof.successes.put(goal,feet(p));
                if(c==DIRT)temp.add(goal);
                else placed.merge(who,1,Integer::sum);
                last=success=ticks;progress++;
                if(stage==Stage.PATCH&&covers.containsValue(goal)){
                    for(var entry:covers.entrySet())if(entry.getValue().equals(goal)&&continueRepair(p,entry.getKey()))return;
                }
            }
            delay=2;release();
        }
    }
}
