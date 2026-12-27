package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import static org.bukkit.Material.*;
import static world.mineions.Expedition.*;
import world.mineions.Expedition.Hand;

/** A local surface survey. The way home consists of cells actually walked. */
final class Scout {
    final Project job;
    final Expedition e;
    final Hand h;
    final Map<Block,Block> home=new HashMap<>();
    final Set<Long> visited=new HashSet<>();
    final Map<Block,Integer> avoid=new HashMap<>();
    final Map<Material,Integer> firstSeen=new TreeMap<>(),delivered=new TreeMap<>();
    final Set<String> biomes=new TreeSet<>();
    final Deque<Block> path=new ArrayDeque<>();
    Block last,target,collect;
    boolean returning,escaping;
    int nextCheck,deadline,until,trips,furthest,legs,failures,cells;
    static final Set<Material> FLOWERS=Set.of(POPPY,ALLIUM,RED_TULIP,OXEYE_DAISY);
    static final Set<Material> WOODS=Set.of(BIRCH_LOG,OAK_LOG,DARK_OAK_LOG,ACACIA_LOG);
    static final Set<Material> GREEN=Set.of(SPRUCE_LEAVES,OAK_LEAVES,SHORT_GRASS,FERN);
    final boolean local;
    Scout(Project job,Hand worker){this.job=job;e=job.e;h=worker;local=h==job.willow;}
    Object report(){
        return Map.of("firstSeenAtDistance",firstSeen,"delivered",delivered,"trips",trips,
            "maxDistance",furthest,"biomes",biomes,"walkedCells",cells,"returning",returning);
    }
    int distance(Block a){return (int)Math.hypot(a.getX()-job.camp.getX(),a.getZ()-job.camp.getZ());}
    long zone(Block a){return ((long)(a.getX()>>3)<<32)^(a.getZ()>>3&0xffffffffL);}
    Material product(Material m){
        if(local)return GREEN.contains(m)?m:null;
        if(WOODS.contains(m)||FLOWERS.contains(m))return m;
        return switch(m){
            case TALL_GRASS,SHORT_GRASS -> WHEAT_SEEDS;
            case IRON_ORE -> RAW_IRON;
            case COPPER_ORE -> RAW_COPPER;
            case COAL_ORE -> COAL;
            case CLAY -> CLAY_BALL;
            case SAND,SUGAR_CANE,MOSSY_COBBLESTONE,CALCITE -> m;
            default -> null;
        };
    }
    boolean survey(){
        Block start=h.p.getLocation().getBlock();
        Map<Block,Block> prev=new HashMap<>();
        ArrayDeque<Block> q=new ArrayDeque<>();
        q.add(start);prev.put(start,null);
        Set<Material> missing=EnumSet.noneOf(Material.class);
        for(Material m:e.needs.keySet())if(job.deficit(m)>0)missing.add(m);
        Block best=null;int score=Integer.MIN_VALUE;
        // Prefer the furthest reachable point back along the original trail.
        Map<Block,Integer> trail=new HashMap<>();
        if(returning){
            Block cursor=last;
            while(cursor!=null && trail.size()<100){
                cursor=home.get(cursor);
                if(cursor!=null)trail.put(cursor,trail.size()+1);
            }
        }
        int angle=trips%8;
        double dx=Math.cos(angle*2.4),dz=Math.sin(angle*2.4);
        int limit=local?9:failures>2?27:18;
        while(!q.isEmpty()&&prev.size()<1800){
            Block a=q.remove();
            int x=a.getX()-start.getX(),z=a.getZ()-start.getZ();
            int d=Math.max(Math.abs(x),Math.abs(z));
            if(returning){
                int progress=trail.getOrDefault(a,0);
                if(progress>score && progress>0 && !a.equals(start)){
                    score=progress;best=a;
                }
            }else if(d>=limit-2){
                int value=(int)(12*(dx*x+dz*z))+d-(visited.contains(zone(a))?450:0);
                if(value>score){score=value;best=a;target=null;}
            }
            for(BlockFace f:SIDES){
                Block col=a.getRelative(f);
                if(!e.world.isChunkLoaded(col.getX()>>4,col.getZ()>>4))continue;
                if(!returning)for(int y=-1;y<=1;y++){
                    Block b=col.getRelative(0,y,0);
                    Material m=b.getType(),item=product(m);
                    if(item==null||e.plugin.placed(b)||job.plan.containsKey(b)||avoid.getOrDefault(b,0)>e.tick)continue;
                    if(WOODS.contains(m)&&(!Work.treeSoil(b.getRelative(BlockFace.DOWN).getType())||y<0))continue;
                    if(item==WHEAT_SEEDS&&y!=0)continue;
                    firstSeen.putIfAbsent(item,distance(b));
                    if(!missing.contains(item))continue;
                    if(y<0&&(!open(col)||!b.getRelative(BlockFace.DOWN).getType().isOccluding()))continue;
                    if(b.equals(a.getRelative(BlockFace.DOWN))||b.getRelative(BlockFace.UP).getType().hasGravity())continue;
                    if(!local&&!b.isPassable()&&!WOODS.contains(m)&&!b.getRelative(BlockFace.UP).isPassable())continue;
                    if(b.getType().isSolid()&&home.containsKey(b.getRelative(BlockFace.UP)))continue;
                    int value=(local?(item==FERN||item==SHORT_GRASS?930:900):item==WHEAT_SEEDS?400:WOODS.contains(m)?650:900)-d*6-Math.abs(y)*4;
                    if(value>score){target=b;best=a;score=value;}
                }
                if(d>=limit)continue;
                for(int y:new int[]{0,1,-1}){
                    Block n=col.getRelative(0,y,0);
                    if(prev.containsKey(n))break;
                    if(avoid.getOrDefault(n,0)>e.tick||!stand(n)||y==1&&!open(a.getRelative(0,2,0))||
                       y==-1&&!open(col.getRelative(0,1,0)))continue;
                    prev.put(n,a);q.add(n);break;
                }
            }
        }
        if(best==null)return false;
        if(!returning&&target==null)legs++;
        for(Block n=best;prev.get(n)!=null;n=prev.get(n))path.addFirst(n);
        deadline=e.tick+60;
        return true;
    }
    void record(Block b){
        if(!home.containsKey(b)){home.put(b,last);cells++;}
        last=b;
        visited.add(zone(b));
        biomes.add(b.getBiome().getKey().getKey());
        furthest=Math.max(furthest,distance(b));
    }
    void gather(){
        Block b=target;
        Material m=b.getType();
        if(WOODS.contains(m)){
            h.species=m;h.target=b;h.mode="fell";h.deadline=e.tick+120;
            e.claimed.add(b);avoid.put(b,Integer.MAX_VALUE);target=null;
            return;
        }
        if(e.tick>deadline||product(m)==null||e.plugin.placed(b)){
            avoid.put(b,Integer.MAX_VALUE);target=null;return;
        }
        if(local){
            int shears=h.p.getInventory().first(SHEARS);
            if(shears<0){target=null;returning=true;return;}
            Mineions.equip(h.p,shears);
        }
        if(m==IRON_ORE||m==COPPER_ORE||m==COAL_ORE||m==CALCITE||m==MOSSY_COBBLESTONE){
            int pick=h.p.getInventory().first(STONE_PICKAXE);
            if(pick<0){avoid.put(b,Integer.MAX_VALUE);target=null;return;}
            Mineions.equip(h.p,pick);
        }
        var eye=h.p.getEyeLocation();
        var box=b.getBoundingBox();
        eye.setDirection((box.getVolume()>0?box.getCenter():center(b).add(0,.25,0).toVector()).subtract(eye.toVector()));
        h.p.setRotation(eye.getYaw(),eye.getPitch());
        if(!b.equals(h.p.getTargetBlockExact(4))){avoid.put(b,Integer.MAX_VALUE);target=null;return;}
        if(!b.equals(h.digging)){h.digging=b;h.progress=0;}
        if((h.progress+=b.getBreakSpeed(h.p))<1)return;
        if(h.p.breakBlock(b)){
            h.broken.merge(m,1,Integer::sum);
            h.lastChange=e.tick;
            if(stand(b)&&Math.abs(b.getY()-h.p.getLocation().getBlockY())<=1)collect=b;
            nextCheck=e.tick+13;deadline=e.tick+55;
        }
        avoid.put(b,Integer.MAX_VALUE);target=null;h.progress=0;
    }
    // Cut a single step in a natural two-block ledge when the return trail is severed.
    boolean escapeStep(){
        Block feet=h.p.getLocation().getBlock();
        if(local||distance(feet)<50||!open(feet.getRelative(0,2,0)))return false;
        int pick=h.p.getInventory().first(STONE_PICKAXE);
        if(pick<0)return false;
        for(BlockFace side:SIDES){
            Block step=feet.getRelative(side).getRelative(BlockFace.UP);
            if(step.getType()!=STONE||e.plugin.placed(step)||job.plan.containsKey(step)||
                !step.getRelative(BlockFace.DOWN).getType().isOccluding()||
                !open(step.getRelative(BlockFace.UP))||!open(step.getRelative(0,2,0)))continue;
            Mineions.equip(h.p,pick);
            var eye=h.p.getEyeLocation();
            eye.setDirection(step.getBoundingBox().getCenter().subtract(eye.toVector()));
            h.p.setRotation(eye.getYaw(),eye.getPitch());
            if(!step.equals(h.p.getTargetBlockExact(3)))continue;
            if(!step.equals(h.digging)){h.digging=step;h.progress=0;}
            if((h.progress+=step.getBreakSpeed(h.p))<1)return true;
            h.progress=0;
            if(!h.p.breakBlock(step))return false;
            h.broken.merge(STONE,1,Integer::sum);
            h.lastChange=e.tick;avoid.remove(step);
            e.plugin.getLogger().info(h.p.getName()+" cut a return step at "+step.getLocation());
            return false;
        }
        return false;
    }
    void unload(){
        if(!job.approach(h,job.chest,2.8))return;
        for(Material m:e.needs.keySet())if((!local||GREEN.contains(m))&&h.count(m)>0){
            int n=h.count(m);job.transfer(h,m,n);
            delivered.merge(m,n-h.count(m),Integer::sum);
        }
        trips++;legs=0;until=0;returning=false;last=null;failures=0;home.clear();
        e.plugin.getLogger().info(h.p.getName()+" returned "+trips+" cumulative deposits "+delivered);
        h.retry=e.tick+30;
    }
    void tick(){
        h.mode=returning?"returning to stockpile":"scouting";
        if(e.tick<nextCheck)return;
        if(until==0){
            until=e.tick+(local?3400:trips>=4?9600:5700);
            record(h.p.getLocation().getBlock());
        }
        if(escaping){
            if(!h.p.isOnGround()||escapeStep())return;
            escaping=false;
            if(!survey())nextCheck=e.tick+45;
            return;
        }
        if(collect!=null){
            if(e.tick>deadline||!stand(collect)){collect=null;return;}
            if(h.walk(collect)){record(collect);collect=null;}
            return;
        }
        if(!path.isEmpty()){
            Block n=path.peek();
            if(e.tick>deadline||!stand(n)){
                avoid.put(n,e.tick+800);path.clear();target=null;failures++;
                if(returning){
                    h.route.clear();
                    if(!survey()){
                        avoid.put(n,e.tick+40);
                        escaping=true;
                    }else e.plugin.getLogger().info(h.p.getName()+" detouring via "+path.size()+" steps");
                }
                return;
            }
            if(h.walk(n)){
                path.remove();
                if(!returning||path.isEmpty())record(n);
                deadline=e.tick+60;failures=0;
            }
            return;
        }
        if(returning&&last==null){unload();return;}
        if(!h.p.isOnGround())return;
        if(target!=null){gather();return;}
        if(!returning&&(e.tick>=until||legs>(local?5:trips>=4?24:12)||distance(h.p.getLocation().getBlock())>(local?58:trips>=4?330:175)||
            local&&h.count(SHEARS)==0||failures>5||
            h.p.getInventory().firstEmpty()<0))returning=true;
        if(returning){
            if(distance(last)<6){last=null;unload();return;}
            Block next=home.get(last);
            if(next==null){last=null;return;}
            path.add(next);deadline=e.tick+65;
            return;
        }
        if(!survey()){returning=true;nextCheck=e.tick+10;}
    }
}
