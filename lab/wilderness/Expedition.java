package world.mineions;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import static org.bukkit.Material.*;

// Loaded only in the offline trial. The world generator supplies the terrain.
final class Expedition {
    final Mineions plugin;
    final Path dir;
    final Set<Material> wanted=EnumSet.noneOf(Material.class);
    final Map<Material,Integer> needs=new EnumMap<>(Material.class);
    final List<Hand> hands=new ArrayList<>();
    final Set<Block> claimed=new HashSet<>();
    Project project;
    MissionRun mission;
    boolean active;
    JsonObject resume;
    Block block(JsonElement coords){
        var a=coords.getAsJsonArray();
        return world.getBlockAt(a.get(0).getAsInt(),a.get(1).getAsInt(),a.get(2).getAsInt());
    }
    JsonObject savedHand(String house){
        for(var row:resume.getAsJsonArray("workers"))
            if(row.getAsJsonObject().get("house").getAsString().equals(house))return row.getAsJsonObject();
        throw new IllegalStateException("missing worker "+house);
    }
    World world;
    int tick;
    static final int X=-752,Z=-768;
    static final BlockFace[] SIDES={BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST};
    Expedition(Mineions plugin){this.plugin=plugin;dir=plugin.getDataFolder().toPath();}
    void write(String file,String data){
        try{Files.writeString(dir.resolve(file),data);}catch(Exception e){throw new RuntimeException(e);}
    }
    JsonObject read(String file)throws Exception{
        return JsonParser.parseString(Files.readString(dir.resolve(file+".json"))).getAsJsonObject();
    }
    Block surface(int x,int z){
        Block b=world.getHighestBlockAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES);
        while(b.getY()>world.getMinHeight() && (open(b)||Tag.LEAVES.isTagged(b.getType())))b=b.getRelative(BlockFace.DOWN);
        return b.getRelative(BlockFace.UP);
    }
    void spawn(){
        if(active)return;
        active=true;
        try{if(Files.exists(dir.resolve("resume.json")))resume=read("resume");}
        catch(Exception ex){fail(ex);return;}
        world=Bukkit.getWorlds().getFirst();
        var futures=new ArrayList<java.util.concurrent.CompletableFuture<Chunk>>();
        for(int x=-3;x<=2;x++)for(int z=-3;z<=2;z++)
            futures.add(world.getChunkAtAsync((X>>4)+x,(Z>>4)+z));
        java.util.concurrent.CompletableFuture.allOf(futures.toArray(new java.util.concurrent.CompletableFuture[0]))
            .thenRun(()->Bukkit.getScheduler().runTask(plugin,()->{
                for(var f:futures)f.join().addPluginChunkTicket(plugin);
                for(int sign:new int[]{-1,1}){
                    String name=sign<0?"Alder":"Willow";
                    if(resume!=null){
                        if(plugin.bot(name)!=null)continue;
                        var saved=savedHand(sign<0?"croft":"inn");
                        String[] pos=saved.get("status").getAsString().split(" -> ")[0].split(" ");
                        String[] xyz=pos[pos.length-1].split(",");
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"fp spawn "+name+" minecraft:overworld "+
                            Double.parseDouble(xyz[0])+" "+Double.parseDouble(xyz[1])+" "+Double.parseDouble(xyz[2]));
                        continue;
                    }
                    Block best=null;
                    for(int r=0;r<36 && best==null;r++)
                        for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
                            Block b=surface(X+sign*3+x,Z+z);
                            if(Work.safe(b)&&Work.treeSoil(b.getRelative(BlockFace.DOWN).getType()))best=b;
                        }
                    if(best==null){fail(new IllegalStateException("No safe start "+surface(X,Z)));return;}
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"fp spawn "+name+" minecraft:overworld "+
                        (best.getX()+.5)+" "+best.getY()+" "+(best.getZ()+.5));
                }
                write("spawned","ready");
            }));
    }
    void start(){
        if(!hands.isEmpty()||!active)return;
        try{
            for(var e:read("plan").getAsJsonObject("targets").entrySet()){
                Material m=Material.matchMaterial(e.getKey());wanted.add(m);needs.put(m,e.getValue().getAsInt());
            }
            hands.add(new Hand("Alder","croft",-1));
            hands.add(new Hand("Willow","inn",1));
            boolean iron=plugin.getConfig().getBoolean("lab-iron");
            if(iron&&resume==null)for(Hand h:hands){
                var inv=h.p.getInventory();
                inv.setHelmet(new ItemStack(IRON_HELMET));
                inv.setChestplate(new ItemStack(IRON_CHESTPLATE));
                inv.setLeggings(new ItemStack(IRON_LEGGINGS));
                inv.setBoots(new ItemStack(IRON_BOOTS));
                if(!Progression.armored(h.p) || Arrays.stream(inv.getStorageContents()).anyMatch(s->s!=null&&!s.isEmpty()))
                    throw new IllegalStateException("Invalid starting equipment for "+h.p.getName());
                plugin.getLogger().info(h.p.getName()+" equipped full iron, empty pack");
            }
            project=new Project(this);
            if(plugin.getConfig().getBoolean("lab-mission"))mission=new MissionRun(this);
            Bukkit.getScheduler().runTaskTimer(plugin,task->{
                try{
                    tick++;
                    if(mission==null)for(var h:hands)h.step();
                    else{
                        mission.run();
                        if(tick%500==0)mission.checkpoint();
                    }
                    if(tick%1000==0)for(var h:hands)plugin.getLogger().info(tick+" "+h.status());
                    boolean gearTimeout=mission!=null&&!mission.started&&tick>=60000;
                    boolean idle=(mission==null||mission.building)&&tick-project.changed>21000&&
                        hands.stream().allMatch(h->tick-h.lastChange>14000&&!NightShift.outside(h.p));
                    if(tick>=135000||gearTimeout||idle){
                        task.cancel();
                        if(mission!=null){mission.finished=true;mission.checkpoint();}
                        var missing=new TreeMap<Material,Integer>();
                        for(var e:needs.entrySet()){
                            int have=hands.stream().mapToInt(h->h.count(e.getKey())).sum();
                            if(e.getKey()==SPRUCE_LOG)have+=hands.stream().mapToInt(h->h.floorLogs).sum();
                            have+=project.credit(e.getKey());
                            if(have<e.getValue())missing.put(e.getKey(),e.getValue()-have);
                        }
                        write("result.json",new GsonBuilder().setPrettyPrinting().create().toJson(
                            Map.of("startingArmor",iron?"iron":"none","project",project.report(),"ticks",tick,"shortfall",missing,"workers",hands.stream().map(Hand::report).toList())));
                    }
                }catch(Exception e){task.cancel();fail(e);}
            },1,1);
        }catch(Exception e){fail(e);}
    }
    void fail(Exception e){e.printStackTrace();write("error",e.toString());}
    static Location center(Block b){return b.getLocation().add(.5,0,.5);}
    static boolean open(Block b){
        return b.isPassable()&&!b.isLiquid()&&b.getType()!=SWEET_BERRY_BUSH&&b.getType()!=POWDER_SNOW;
    }
    static boolean stand(Block b){
        return open(b)&&open(b.getRelative(BlockFace.UP))&&b.getRelative(BlockFace.DOWN).getType().isOccluding();
    }
    static boolean brush(Material m){
        return Tag.LEAVES.isTagged(m)||m==LEAF_LITTER||m==FERN||m==SHORT_GRASS||m==TALL_GRASS||m==LARGE_FERN;
    }
    class Hand {
        final Player p;
        Work work;

        final String house;
        final Block start,origin;
        final List<Block> floor=new ArrayList<>();
        final Map<Block,Integer> avoid=new HashMap<>();
        final Deque<Block> route=new ArrayDeque<>();
        final Map<Material,Integer> broken=new TreeMap<>();
        Block target,digging;
        int lastChange,placed,floorLogs,deadline,wait,retry;
        double progress;
        String mode="seek";
        Hand(String who,String house,int sign)throws Exception{
            this.house=house;work=new Work(plugin,who,true);
            p=Objects.requireNonNull(plugin.bot(who));
            if(resume==null&&!p.getInventory().isEmpty())throw new IllegalStateException("inventory");
            start=resume==null?p.getLocation().getBlock():block(savedHand(house).get("start"));
            var offsets=new ArrayList<int[]>();
            for(var c:read(house).getAsJsonArray("cells")){
                var b=c.getAsJsonObject();
                if(b.get("y").getAsInt()==0&&b.get("id").getAsString().equals("spruce_planks"))
                    offsets.add(new int[]{b.get("x").getAsInt(),b.get("z").getAsInt()});
            }
            if(resume!=null){
                var old=savedHand(house);
                if(!Progression.armored(p)||!old.get("inventory").equals(new Gson().toJsonTree(SettlementMission.contents(p.getInventory()))))
                    throw new IllegalStateException("saved equipment or pack mismatch for "+who);
                origin=block(old.get("origin"));
                for(var a:offsets)floor.add(origin.getRelative(a[0],0,a[1]));
                placed=old.get("placed").getAsInt();floorLogs=old.get("floorLogs").getAsInt();
                old.getAsJsonObject("broken").entrySet().forEach(row->broken.put(Material.valueOf(row.getKey()),row.getValue().getAsInt()));
                return;
            }
            int score=Integer.MAX_VALUE;
            Block site=null;
            for(int i=13;i<=29;i+=2)for(int k=-25;k<=25;k+=2){
                int x=X+i*sign,z=Z+k;
                var heights=offsets.stream().mapToInt(a->surface(x+a[0],z+a[1]).getY()).sorted().toArray();
                int y=heights[heights.length*3/4];
                int cost=i+Math.abs(k);
                for(var a:offsets){
                    Block b=world.getBlockAt(x+a[0],y,z+a[1]);
                    if(!b.isEmpty()&&!brush(b.getType()))cost+=25;
                    if(!b.getRelative(BlockFace.DOWN).getType().isOccluding())cost+=12;
                    if(!open(b.getRelative(BlockFace.UP)))cost+=8;
                    if(!open(b.getRelative(0,2,0)))cost+=4;
                }
                if(cost<score){score=cost;site=world.getBlockAt(x,y,z);}
            }
            origin=site;
            for(var a:offsets)floor.add(site.getRelative(a[0],0,a[1]));
            plugin.getLogger().info(house+" start "+start.getLocation()+" site "+site.getLocation()+" cost "+score);
        }
        int count(Material m){
            int n=0;for(var s:p.getInventory().getStorageContents())if(s!=null&&s.getType()==m)n+=s.getAmount();
            return n;
        }
        String status(){return house+" "+placed+"/"+floor.size()+" logs="+count(SPRUCE_LOG)+" "+mode+" "+p.getLocation().toVector()+" -> "+(target==null?"-":target.getLocation().toVector());}
        Object report(){
            Map<Material,Integer> bag=new TreeMap<>();
            for(var s:p.getInventory().getStorageContents())if(s!=null)bag.merge(s.getType(),s.getAmount(),Integer::sum);
            return Map.of("house",house,"player",p.getName(),"start",xyz(start),"origin",xyz(origin),"broken",broken,
                "floorLogs",floorLogs,"placed",placed,"matched",floor.stream().filter(b->b.getType()==SPRUCE_PLANKS).count(),
                "inventory",bag,"status",status());
        }
        List<Integer> xyz(Block b){return List.of(b.getX(),b.getY(),b.getZ());}
        void reset(boolean bad){
            if(target!=null){
                claimed.remove(target);
                if(bad){
                    if(mode.equals("build"))plugin.getLogger().info("retry "+target+" from "+p.getLocation().toVector()+" nearby "+world.getNearbyEntities(center(target),.6,.7,.6));
                    avoid.put(target,tick+(mode.equals("build")?120:1400));
                }
            }
            target=null;digging=null;progress=0;route.clear();mode="seek";
        }
        void aim(Block b){
            var eye=p.getEyeLocation();
            eye.setDirection(center(b).add(0,.5,0).subtract(eye).toVector());
            p.setRotation(eye.getYaw(),eye.getPitch());
        }
        boolean chop(Block b){
            if(plugin.placed(b))return false;
            aim(b);
            if(!b.equals(p.getTargetBlockExact(4))){
                Location eye=p.getEyeLocation();
                eye.setDirection(center(b).add(0,.055,0).subtract(eye).toVector());
                p.setRotation(eye.getYaw(),eye.getPitch());
                if(!b.equals(p.getTargetBlockExact(4)))return false;
            }
            if(!b.equals(digging)){digging=b;progress=0;}
            Material m=b.getType();
            if(!brush(m)&&m!=species&&m!=DIRT&&m!=GRASS_BLOCK&&m!=PODZOL&&m!=COARSE_DIRT)return false;
            if(b.equals(p.getLocation().getBlock().getRelative(BlockFace.DOWN)))return false;
            if((progress+=b.getBreakSpeed(p))<1)return true;
            progress=0;
            if(!p.breakBlock(b))return false;
            broken.merge(m,1,Integer::sum);lastChange=tick;deadline=tick+120;
            return true;
        }
        void craft(){
            var grid=new ItemStack[9];grid[0]=new ItemStack(SPRUCE_LOG);
            var result=Bukkit.craftItem(grid,world);
            if(result.getType()!=SPRUCE_PLANKS||result.getAmount()!=4||p.getInventory().firstEmpty()<0)
                throw new IllegalStateException("recipe");
            if(!p.getInventory().removeItem(new ItemStack(SPRUCE_LOG)).isEmpty())throw new IllegalStateException("missing input");
            if(!p.getInventory().addItem(result).isEmpty())throw new IllegalStateException("inventory full");
            floorLogs++;
        }
        boolean allowed(Block b){return !claimed.contains(b)&&avoid.getOrDefault(b,0)<=tick;}
        Block anchor(Block b){
            if(b.getRelative(BlockFace.DOWN).getType().isOccluding())return b.getRelative(BlockFace.DOWN);
            for(var face:SIDES)if(b.getRelative(face).getType()==SPRUCE_PLANKS)return b.getRelative(face);
            return null;
        }
        Material species=SPRUCE_LOG;
        boolean select(boolean build){return select(build,SPRUCE_LOG);}
        boolean select(boolean build,Material woodType){
            species=woodType;
            Block from=p.getLocation().getBlock();
            var prev=new HashMap<Block,Block>();
            ArrayDeque<Block> q=new ArrayDeque<>();q.add(from);prev.put(from,null);
            Set<Block> pending=new HashSet<>();
            if(build)for(Block b:floor)if(b.getType()!=SPRUCE_PLANKS&&allowed(b)&&anchor(b)!=null)pending.add(b);
            if(build&&pending.isEmpty())return false;
            while(!q.isEmpty()&&prev.size()<6200){
                Block b=q.remove();
                for(var face:SIDES){
                    Block col=b.getRelative(face);
                    Block goal=null;
                    if(build){
                        Block cell=world.getBlockAt(col.getX(),origin.getY(),col.getZ());
                        // Working from below the deck can close the last walkable exit.
                        if(b.getY()>=cell.getY()&&b.getY()<=cell.getY()+1&&pending.contains(cell))goal=cell;
                        if(goal==null&&b.getY()>=origin.getY()&&pending.size()<20&&face==BlockFace.NORTH){
                            for(Block c:pending){
                                if(c.getX()==b.getX()&&c.getZ()==b.getZ())continue;
                                Location eye=center(b).add(0,1.62,0);
                                Vector ray=center(c).add(0,.5,0).subtract(eye).toVector();
                                if(ray.length()>4.25)continue;
                                var hit=world.rayTraceBlocks(eye,ray,ray.length(),FluidCollisionMode.NEVER,true);
                                if(hit==null||c.equals(hit.getHitBlock())||brush(hit.getHitBlock().getType())){
                                    goal=c;break;
                                }
                            }
                        }
                    }else{
                        for(int dy=0;dy<=1;dy++){
                            Block wood=col.getRelative(0,dy,0);
                            if(wood.getType()==woodType&&!plugin.placed(wood)&&allowed(wood)&&Work.treeSoil(wood.getRelative(BlockFace.DOWN).getType()))goal=wood;
                        }
                    }
                    if(goal!=null){
                        target=goal;claimed.add(goal);mode=build?"build":"fell";
                        for(Block a=b;prev.get(a)!=null;a=prev.get(a))route.addFirst(a);
                        deadline=tick+120;return true;
                    }
                    if(Math.abs(col.getX()-X)>43||Math.abs(col.getZ()-Z)>43)continue;
                    for(int dy:new int[]{0,1,-1}){
                        Block n=col.getRelative(0,dy,0);
                        if(prev.containsKey(n))break;
                        if(!stand(n)||dy==1&&!open(b.getRelative(0,2,0))||dy==-1&&!open(col.getRelative(0,1,0)))continue;
                        prev.put(n,b);q.add(n);break;
                    }
                }
            }
            return false;
        }
        boolean walk(Block next){
            Location l=p.getLocation();
            Vector v=center(next).subtract(l).toVector();
            double dy=v.getY(),d=v.setY(0).length();
            if(d<.13&&Math.abs(dy)<.18&&p.isOnGround()){
                p.setVelocity(new Vector());return true;
            }
            if(d>.01)v.normalize().multiply(Math.min(.2,d));
            v.setY(p.isOnGround()&&dy>.52?.42:p.getVelocity().getY());
            p.setVelocity(v);return false;
        }
        void step(){
            if(p.isDead()||p.isOp()||p.getGameMode()!=GameMode.SURVIVAL)throw new IllegalStateException("actor");
            if(tick<wait)return;
            if(target==null && (placed==floor.size() || (placed>0 && tick-lastChange>2400))){
                if(tick>=retry)project.act(this);
                return;
            }
            if(target==null){
                if(tick<retry||!p.isOnGround())return;
                boolean build=count(SPRUCE_PLANKS)+4*count(SPRUCE_LOG)>=floor.size()-placed;
                if(build&&placed<floor.size()&&select(true))return;
                if(select(false))return;
                retry=tick+150;mode="no local route";return;
            }
            if(tick>deadline){reset(true);return;}
            if(!route.isEmpty()){
                if(walk(route.peek())){route.remove();deadline=tick+120;}
                return;
            }
            if(!p.isOnGround())return;
            if(mode.equals("build")&&p.getLocation().getBlock().equals(target)){
                reset(true);return;
            }
            if(mode.equals("fell")){
                // At one block out the eye ray to the stump can strike the log above it.
                for(int i:new int[]{1,0,2,3,4,5}){
                    Block log=target.getRelative(0,i,0);
                    if(log.getType()!=species||plugin.placed(log))continue;
                    if(i>=2&&stand(target)&&!walk(target))return;
                    if(chop(log))return;
                    Block obstruction=p.getTargetBlockExact(4);
                    if(obstruction!=null&&(brush(obstruction.getType())||obstruction.getType()==species)
                        &&chop(obstruction))return;
                    break;
                }
                wait=tick+18;reset(true);return;
            }
            if(!target.isEmpty()){
                if(target.getType()==SPRUCE_PLANKS){reset(true);return;}
                if(chop(target))return;
                Block front=p.getTargetBlockExact(4);
                if(front!=null&&(brush(front.getType())||front.getType()==SPRUCE_LOG)&&chop(front))return;
                reset(true);return;
            }
            // A low canopy can enclose an empty square after its neighbors rise.
            // Clear only the foliage actually intersecting the placement ray.
            var eye=p.getEyeLocation();
            var line=center(target).add(0,.5,0).subtract(eye).toVector();
            var hit=world.rayTraceBlocks(eye,line,line.length(),FluidCollisionMode.NEVER,true);
            if(hit!=null&&brush(hit.getHitBlock().getType())&&chop(hit.getHitBlock()))return;
            if(count(SPRUCE_PLANKS)==0)craft();
            Block base=anchor(target);
            if(base!=null&&plugin.placeOwned(p,target,SPRUCE_PLANKS,base)){
                placed++;lastChange=tick;reset(false);
            }else reset(true);
        }
    }
}
