package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.inventory.*;
import static org.bukkit.Material.*;
import static world.mineions.Expedition.*;
import world.mineions.Expedition.Hand;

// One physical stockpile. Only the worker standing at a station can use it.
final class Project {
    final Expedition e;
    final Hand alder,willow;
    final Scout scout,gardener;
    final Block camp;
    final int stoneGoal;
    Block bench,chest;
    final List<Block> ovens=new ArrayList<>();
    final Map<Block,Material> plan=new LinkedHashMap<>(), built=new LinkedHashMap<>();
    final Map<Block,Integer> skipped=new HashMap<>();
    final Map<Hand,Block> destinations=new HashMap<>();
    final Map<Hand,Integer> expires=new HashMap<>();
    final Map<String,Integer> transfers=new TreeMap<>();
    int changed,delivered,loaded,stoneCollected,brickBatches,boards,shipped,shift=1;
    boolean mining,surfaced;
    Block next;
    Project(Expedition e)throws Exception{
        this.e=e;alder=e.hands.get(0);willow=e.hands.get(1);camp=willow.start;scout=new Scout(this,alder);gardener=new Scout(this,willow);
        int goal=0;
        for(var home:e.read("plan").getAsJsonArray("homes"))
            goal+=home.getAsJsonObject().getAsJsonObject("smelts").get("stone").getAsInt();
        stoneGoal=goal;
        for(Hand h:e.hands)for(var elem:e.read(h.house).getAsJsonArray("cells")){
            var c=elem.getAsJsonObject();
            if(c.has("natural")&&c.get("natural").getAsBoolean())continue;
            int y=c.get("y").getAsInt();
            Material m=Material.matchMaterial(c.get("id").getAsString());
            if(m==SPRUCE_PLANKS&&y==0)continue;
            var state=c.getAsJsonObject("state");
            if(m==SPRUCE_LOG&&state.has("axis")&&!state.get("axis").getAsString().equals("y"))continue;
            if(Scout.FLOWERS.contains(m)||Set.of(SPRUCE_FENCE,CRAFTING_TABLE,SPRUCE_PLANKS,SPRUCE_LOG,COBBLESTONE,STONE_BRICKS,CALCITE,OAK_LOG,BIRCH_LOG,DARK_OAK_LOG,MOSSY_COBBLESTONE).contains(m))
                plan.put(h.origin.getRelative(c.get("x").getAsInt(),y,c.get("z").getAsInt()),m);
        }
    }
    void mark(){changed=e.tick;}
    static int amount(Inventory inv,Material m){
        int n=0;for(var s:inv.getStorageContents())if(s!=null&&s.getType()==m)n+=s.getAmount();
        return n;
    }
    Inventory stock(){return ((Chest)chest.getState()).getBlockInventory();}
    int stored(Material m){return chest==null?0:amount(stock(),m);}
    int used(Material m){return Collections.frequency(built.values(),m);}
    int credit(Material m){
        int n=stored(m)+used(m);
        if(m==COBBLESTONE)n+=loaded;
        if(m==SPRUCE_LOG)n+=boards;
        return n;
    }
    int deficit(Material m){
        int inChest=stored(m);
        return SettlementMission.missing(e.needs.getOrDefault(m,0),alder.count(m)+willow.count(m),inChest,
            credit(m)-inChest+(m==SPRUCE_LOG?alder.floorLogs+willow.floorLogs:0));
    }
    Object report(){
        Map<Material,Integer> saved=new TreeMap<>();
        if(chest!=null)for(var s:stock().getContents())if(s!=null)saved.merge(s.getType(),s.getAmount(),Integer::sum);
        Map<String,Object> result=new TreeMap<>();
        result.put("scout",scout.report());result.put("gardener",gardener.report());
        result.put("chest",chest==null?List.of():alder.xyz(chest));
        result.put("quarryPillars",lifts);result.put("stock",saved);result.put("transfers",transfers);
        result.put("furnaces",ovens.stream().map(alder::xyz).toList());
        result.put("smeltingInputs",loaded);result.put("stoneCollected",stoneCollected);
        result.put("brickBatches",brickBatches);result.put("logsForBoards",boards);
        result.put("placed",built.entrySet().stream().map(a->List.of(a.getKey().getX(),a.getKey().getY(),a.getKey().getZ(),a.getValue())).toList());
        return result;
    }
    boolean near(Hand h,Block b){
        if(b==null)return false;
        Location eye=h.p.getEyeLocation();
        var ray=center(b).add(0,.5,0).subtract(eye).toVector();
        if(ray.lengthSquared()>19)return false;
        var hit=e.world.rayTraceBlocks(eye,ray,ray.length(),FluidCollisionMode.NEVER,true);
        return hit==null||b.equals(hit.getHitBlock());
    }
    // Breadth-first search through walkable cells, including the miner's return stairs.
    boolean approach(Hand h,Block b,double radius){
        if(!b.equals(destinations.get(h))){h.route.clear();destinations.put(h,b);}
        if(h.route.isEmpty()&&h.p.getLocation().distanceSquared(center(b))<=radius*radius&&(b==camp||near(h,b))){
            h.route.clear();h.p.setVelocity(new org.bukkit.util.Vector(0,h.p.getVelocity().getY(),0));return h.p.isOnGround();
        }
        if(!h.route.isEmpty()&&e.tick>expires.getOrDefault(h,0)){
            h.avoid.put(h.route.peek(),e.tick+350);
            if(b!=next)h.route.clear();
        }
        if(!h.route.isEmpty()&&e.tick>expires.getOrDefault(h,0)&&b==next){
            skipped.put(b,e.tick+750);next=null;h.route.clear();return false;
        }
        if(h.route.isEmpty()){
            if(!h.p.isOnGround())return false;
            Block start=h.p.getLocation().getBlock();
            Map<Block,Block> prev=new HashMap<>();prev.put(start,null);
            var q=new ArrayDeque<Block>();q.add(start);
            while(!q.isEmpty()&&prev.size()<18000){
                Block a=q.remove();
                if(center(a).distanceSquared(center(b))<=radius*radius){
                    var eye=center(a).add(0,1.62,0);
                    var ray=center(b).add(0,.5,0).subtract(eye).toVector();
                    var hit=e.world.rayTraceBlocks(eye,ray,ray.length(),FluidCollisionMode.NEVER,true);
                    if(b==camp||hit==null||b.equals(hit.getHitBlock())){
                        for(Block n=a;prev.get(n)!=null;n=prev.get(n))h.route.addFirst(n);
                        break;
                    }
                }
                for(var face:SIDES){
                    var col=a.getRelative(face);
                    if(!e.world.isChunkLoaded(col.getX()>>4,col.getZ()>>4))continue;
                    for(int dy:new int[]{0,1,-1,-2}){
                        Block n=col.getRelative(0,dy,0);
                        if(prev.containsKey(n))break;
                        if(h.avoid.getOrDefault(n,0)>e.tick||!stand(n)||dy==1&&!open(a.getRelative(0,2,0))||dy<0&&!open(col.getRelative(0,1,0))||dy==-2&&!open(col))continue;
                        prev.put(n,a);q.add(n);break;
                    }
                }
            }
            expires.put(h,e.tick+65);
            if(h.route.isEmpty()){
                if(b==next){skipped.put(b,e.tick+500);next=null;}
                else h.mode+=" (no route)";
                h.retry=e.tick+25;return false;
            }
        }
        if(e.tick%500==0)e.plugin.getLogger().info("path "+h.house+" via "+h.route.peek().getLocation().toVector()+" to "+b.getLocation().toVector());
        if(h.walk(h.route.peek())){h.route.remove();expires.put(h,e.tick+65);}
        return false;
    }
    void transfer(Hand h,Material m,int delta){
        if(!near(h,chest))throw new IllegalStateException("chest reach");
        Inventory from=delta>0?h.p.getInventory():stock(),to=delta>0?stock():h.p.getInventory();
        int n=Math.min(Math.abs(delta),amount(from,m));
        if(n==0)return;
        if(!from.removeItem(new ItemStack(m,n)).isEmpty())throw new IllegalStateException("withdraw");
        var rest=to.addItem(new ItemStack(m,n));
        for(var s:rest.values()){n-=s.getAmount();from.addItem(s);}
        transfers.merge(h.p.getName()+(delta>0?" stored ":" took ")+m,n,Integer::sum);
        mark();
    }
    void craft(Hand h,Material output,Material... pattern){
        if(pattern.length>5&&!near(h,bench))throw new IllegalStateException("no bench");
        ItemStack[] grid=new ItemStack[9];Map<Material,Integer> cost=new EnumMap<>(Material.class);
        for(int i=0;i<pattern.length;i++)if(pattern[i]!=null){
            grid[i]=new ItemStack(pattern[i]);cost.merge(pattern[i],1,Integer::sum);
        }
        ItemStack result=Bukkit.craftItem(grid,e.world);
        var inv=h.p.getInventory();
        if(result.getType()!=output||inv.firstEmpty()<0)throw new IllegalStateException("recipe "+output);
        cost.forEach((m,n)->{if(h.count(m)<n)throw new IllegalStateException("ingredient "+m);});
        cost.forEach((m,n)->inv.removeItem(new ItemStack(m,n)));
        if(!inv.addItem(result).isEmpty())throw new IllegalStateException("full");
        mark();
    }
    Block install(Hand h,Material m){
        for(int r=1;r<=3;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
            Block b=h.p.getLocation().getBlock().getRelative(x,0,z);
            if(b.equals(camp)||!b.isEmpty()||!b.getRelative(BlockFace.UP).isEmpty()||!stand(b)||plan.containsKey(b))continue;
            if(e.plugin.placeOwned(h.p,b,m)){mark();return b;}
        }
        return null;
    }
    boolean planks(Hand h,int n){
        if(h.count(SPRUCE_PLANKS)>=n)return true;
        if(h.count(SPRUCE_LOG)>0)craft(h,SPRUCE_PLANKS,SPRUCE_LOG);
        else h.select(false);
        return false;
    }
    void station(Hand h,Material m){
        Material w=SPRUCE_PLANKS,c=COBBLESTONE;
        if(h.count(m)==0){
            if(m==CRAFTING_TABLE&&planks(h,4))craft(h,m,w,w,null,w,w);
            if(m==CHEST&&planks(h,8))craft(h,m,w,w,w,w,null,w,w,w,w);
            if(m==FURNACE)craft(h,m,c,c,c,c,null,c,c,c,c);
            return;
        }
        Block b=install(h,m);
        if(b==null)return;
        if(m==CRAFTING_TABLE)bench=b;
        if(m==CHEST)chest=b;
        if(m==FURNACE)ovens.add(b);
    }
    void act(Hand h){
        if(h==alder)expedition(h);else produce(h);
    }
    Block pillar;
    int lifts,shaftBase;
    // A vertical return shaft may have a new building directly overhead.
    // Seek a two-high horizontal passage with a supported floor and clear sky.
    private final Deque<Block> bypass=new ArrayDeque<>();
    private int retryBypass;
    private boolean passableOrNatural(Block b){
        if(open(b)&&!b.getType().isSolid())return true;
        if(!switch(b.getType()){
            case STONE,GRANITE,DIORITE,ANDESITE,DIRT,GRASS_BLOCK,PODZOL,COARSE_DIRT -> true;
            default -> false;
        })return false;
        if(e.plugin.placed(b)||e.plugin.camp(b)||e.plugin.reserved(b)||plan.containsKey(b))return false;
        for(BlockFace face:List.of(BlockFace.UP,BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST)){
            var adjacent=b.getRelative(face);
            if(adjacent.isLiquid()||adjacent.getType().hasGravity())return false;
        }
        return true;
    }
    private boolean routeAround(Block start){
        if(e.tick<retryBypass)return false;
        retryBypass=e.tick+160;
        var queue=new ArrayDeque<Block>();
        Map<Block,Block> from=new HashMap<>();
        from.put(start,null);queue.add(start);
        while(!queue.isEmpty()){
            Block b=queue.remove();
            if(!b.equals(start)){
                for(int y=2;y<=8;y++){
                    Block above=b.getRelative(0,y,0);
                    if(!passableOrNatural(above))break;
                    if(above.getType().isAir()&&above.getLightFromSky()>=10&&open(above.getRelative(BlockFace.UP))){
                        for(Block step=b;!step.equals(start);step=from.get(step))bypass.addFirst(step);
                        e.plugin.getLogger().info("Quarry bypass "+bypass.size()+" steps from "+start.getLocation().toVector()+" to "+b.getLocation().toVector());
                        return true;
                    }
                }
            }
            for(BlockFace face:SIDES){
                Block n=b.getRelative(face);
                if(from.containsKey(n)||Math.abs(n.getX()-start.getX())+Math.abs(n.getZ()-start.getZ())>12||
                    !e.world.isChunkLoaded(n.getX()>>4,n.getZ()>>4)||!n.getRelative(BlockFace.DOWN).getType().isOccluding()||
                    !passableOrNatural(n)||!passableOrNatural(n.getRelative(BlockFace.UP)))continue;
                from.put(n,b);queue.add(n);
            }
        }
        return false;
    }
    private void followBypass(Hand h){
        Block step=bypass.getFirst();
        if(h.p.getLocation().distanceSquared(center(step))>3){bypass.clear();return;}
        for(int y=1;y>=0;y--){
            Block b=step.getRelative(0,y,0);
            if(!passableOrNatural(b)){bypass.clear();return;}
            if(open(b))continue;
            int slot=h.p.getInventory().first(STONE_PICKAXE);
            if(slot<0)slot=h.p.getInventory().first(WOODEN_PICKAXE);
            if(slot<0){bypass.clear();return;}
            Mineions.equip(h.p,slot);
            h.aim(b);
            if(!b.equals(h.p.getTargetBlockExact(4))){bypass.clear();return;}
            if(!b.equals(h.digging)){h.digging=b;h.progress=0;}
            if((h.progress+=b.getBreakSpeed(h.p))>=1){
                h.progress=0;
                if(h.p.breakBlock(b))mark();else bypass.clear();
            }
            return;
        }
        if(stand(step)&&h.walk(step))bypass.removeFirst();
    }
    boolean surface(Hand h){
        if(!bypass.isEmpty()){followBypass(h);return false;}
        var p=h.p;
        if(pillar==null){
            if(!p.isOnGround())return false;
            Block feet=p.getLocation().getBlock();
            if(feet.getY()>=camp.getY()+4)return true;
            if(feet.getLightFromSky()>=8){
                for(var f:SIDES){
                    Block side=feet.getRelative(f);
                    // The tunnel behind us is walkable but does not lead outside.
                    for(int dy=0;dy<=1;dy++){
                        Block landing=side.getRelative(0,dy,0);
                        if(stand(landing)&&landing.getLightFromSky()>=8&&open(landing.getRelative(0,2,0))&&
                            (dy==0||open(feet.getRelative(0,2,0))))return true;
                    }
                }
            }
            if(lifts-shaftBase>=24||h.count(COBBLESTONE)==0||!feet.isEmpty()||!feet.getRelative(BlockFace.DOWN).getType().isOccluding()){
                if(e.tick%5==0)h.work.returnFromQuarry(p);
                return false;
            }
            if(!h.walk(feet))return false;
            // Clear headroom before jumping. Never cut the floor or open a fluid pocket.
            for(int y=2;y<=3;y++){
                Block b=feet.getRelative(0,y,0);
                if(b.isEmpty())continue;
                Material m=b.getType();
                boolean safe=Set.of(STONE,GRANITE,DIORITE,ANDESITE,DIRT,GRASS_BLOCK,PODZOL,COARSE_DIRT).contains(m)||brush(m);
                for(var f:List.of(BlockFace.UP,BlockFace.WEST,BlockFace.EAST,BlockFace.NORTH,BlockFace.SOUTH))
                    if(b.getRelative(f).isLiquid()||b.getRelative(f).getType().hasGravity())safe=false;
                if(!safe||e.plugin.placed(b)){
                    if(routeAround(feet))return false;
                    if(e.tick%5==0)h.work.returnFromQuarry(p);
                    return false;
                }
                int slot=p.getInventory().first(STONE_PICKAXE);
                if(slot<0)slot=p.getInventory().first(WOODEN_PICKAXE);
                if(slot>=0)Mineions.equip(p,slot);
                h.aim(b);
                if(!b.equals(p.getTargetBlockExact(4)))return false;
                if(!b.equals(h.digging)){h.digging=b;h.progress=0;}
                if((h.progress+=b.getBreakSpeed(p))>=1){
                    h.progress=0;
                    if(p.breakBlock(b))mark();
                }
                return false;
            }
            pillar=feet;
            p.setVelocity(new org.bukkit.util.Vector(0,.42,0));
            return false;
        }
        if(p.getY()>pillar.getY()+1.05&&e.plugin.placeOwned(p,pillar,COBBLESTONE)){
            lifts++;pillar=null;mark();
        }else if(p.isOnGround())pillar=null;
        return false;
    }
    Block restart;
    // A depot crowded with protected workstations is a poor quarry entrance.
    Block entrance(int trip){
        for(int radius=9;radius<24;radius++)for(int i=-radius;i<=radius;i++){
            Block b=e.surface(camp.getX()+i,camp.getZ()+radius);
            if(!Work.safe(b)||!Work.treeSoil(b.getRelative(BlockFace.DOWN).getType()))continue;
            if((trip%2==0)!=(i<0))continue;
            boolean flat=true;
            for(var side:SIDES){
                Block next=b.getRelative(side);
                if(!Work.safe(next)||!Work.treeSoil(next.getRelative(BlockFace.DOWN).getType()))flat=false;
            }
            if(flat)return b;
        }
        return alder.start;
    }
    void expedition(Hand h){
        // Interleave supply trips once the furnaces have enough for both houses.
        if(restart!=null && delivered>=stoneGoal+32 && scout.trips<4){
            scout.tick();return;
        }
        if(restart!=null){
            h.mode="moving to new quarry";
            if(!approach(h,restart,1.5))return;
            restart=null;
            h.work=new Work(e.plugin,"Alder",true);
        }
        int stone=h.count(COBBLESTONE);
        if(!mining&&shipped==0){
            h.mode="timber delivery";
            if(h.count(SPRUCE_LOG)<e.needs.get(SPRUCE_LOG)/2&&h.select(false))return;
            if(chest==null){h.retry=e.tick+40;return;}
            if(!approach(h,chest,2.8))return;
            shipped=Math.max(0,h.count(SPRUCE_LOG)-25);transfer(h,SPRUCE_LOG,shipped);
            mining=true;
        }
        int remaining=e.needs.get(COBBLESTONE)+32-delivered;
        if(remaining<=0){scout.tick();return;}
        if(!mining||stone>=Math.min(160,remaining+12)||h.work.rockLimitReached()&&stone>0){
            if(mining){h.work.release();h.route.clear();mining=false;surfaced=false;shaftBase=lifts;}
            h.mode="hauling "+stone;
            if(!surfaced)surfaced=surface(h);
            if(!surfaced)return;
            if(!approach(h,chest,2.8))return;
            transfer(h,COBBLESTONE,stone);delivered+=stone;
            for(Material m:List.of(COAL,RAW_IRON,RAW_COPPER,CALCITE))transfer(h,m,h.count(m));
            if(remaining>stone){mining=true;restart=entrance(++shift);}
            return;
        }
        if(e.tick%5!=0)return;
        h.work.work(h.p);h.mode=h.work.status();
        if(h.work.rockLimitReached()&&shift<4){h.work.release();h.work=new Work(e.plugin,"Alder",true);shift++;}
    }
    void produce(Hand h){
        h.mode="stocking depot";
        if(gardener.until>0){gardener.tick();return;}
        if(bench==null){
            if(h.count(SPRUCE_LOG)<12&&h.select(false))return;
            if(approach(h,camp,1.2))station(h,CRAFTING_TABLE);
            return;
        }
        if(chest==null){if(approach(h,bench,2.4))station(h,CHEST);return;}
        for(Material m:List.of(OAK_LOG,BIRCH_LOG,DARK_OAK_LOG,ACACIA_LOG,POPPY,ALLIUM,OXEYE_DAISY,RED_TULIP,CALCITE,MOSSY_COBBLESTONE)){
            if(stored(m)>0){if(approach(h,chest,2.6))transfer(h,m,-stored(m));return;}
        }
        if(stored(SPRUCE_LOG)>0){
            if(approach(h,chest,2.6))transfer(h,SPRUCE_LOG,-stored(SPRUCE_LOG));return;
        }
        if(stored(COBBLESTONE)>0){
            if(approach(h,chest,2.6))transfer(h,COBBLESTONE,-stored(COBBLESTONE));return;
        }
        if(ovens.size()<4&&(h.count(COBBLESTONE)>=8||h.count(FURNACE)>0)){
            if(approach(h,bench,2.5))station(h,FURNACE);return;
        }
        // Reserve one empty oven for ore once the initial stone loads are underway.
        if(ovens.size()==4){
            Block forge=ovens.get(3);
            var furnace=((Furnace)forge.getState()).getInventory();
            var out=furnace.getResult();
            if(out!=null&&out.getType()==IRON_INGOT){
                if(!approach(h,forge,2.8))return;
                furnace.setResult(null);h.p.getInventory().addItem(out);mark();return;
            }
            if(stored(RAW_IRON)>0){
                if(approach(h,chest,2.6))transfer(h,RAW_IRON,-stored(RAW_IRON));
                return;
            }
            if(h.count(RAW_IRON)>0&&furnace.getSmelting()==null&&out==null){
                int n=Math.min(48,h.count(RAW_IRON)),fuel=(n*2+2)/3;
                if(!planks(h,fuel)||!approach(h,forge,2.8))return;
                h.p.getInventory().removeItem(new ItemStack(RAW_IRON,n),new ItemStack(SPRUCE_PLANKS,fuel));
                furnace.setSmelting(new ItemStack(RAW_IRON,n));furnace.setFuel(new ItemStack(SPRUCE_PLANKS,fuel));
                mark();return;
            }
            if(h.count(IRON_INGOT)>=2&&h.count(SHEARS)==0){
                craft(h,SHEARS,IRON_INGOT,null,null,null,IRON_INGOT);
                Mineions.equip(h.p,h.p.getInventory().first(SHEARS));return;
            }
        }
        Material c=COBBLESTONE;
        for(Block b:ovens){
            if(ovens.size()==4&&b.equals(ovens.get(3)))continue;
            var inv=((Furnace)b.getState()).getInventory();
            if(inv.getResult()!=null&&(inv.getResult().getAmount()>=16||inv.getSmelting()==null)){
                if(!approach(h,b,2.8))return;
                var out=inv.getResult();
                if(out.getType()!=STONE)throw new IllegalStateException("unexpected output");
                stoneCollected+=out.getAmount();inv.setResult(null);h.p.getInventory().addItem(out);mark();return;
            }
            if(loaded<stoneGoal&&inv.getSmelting()==null&&h.count(c)>0){
                int n=Math.min(48,Math.min(stoneGoal-loaded,h.count(c))),fuel=(n*2+2)/3;
                if(!planks(h,fuel)||!approach(h,b,2.8))return;
                h.p.getInventory().removeItem(new ItemStack(c,n),new ItemStack(SPRUCE_PLANKS,fuel));
                inv.setSmelting(new ItemStack(c,n));inv.setFuel(new ItemStack(SPRUCE_PLANKS,fuel));
                loaded+=n;mark();return;
            }
        }
        if(h.count(STONE)>=4){craft(h,STONE_BRICKS,STONE,STONE,null,STONE,STONE);brickBatches++;return;}
        if(deficit(SPRUCE_LOG)>0&&(shipped>0||h.count(SPRUCE_LOG)<245)&&h.select(false))return;
        if(h.count(SHEARS)>0&&gardener.trips<10&&Scout.GREEN.stream().anyMatch(m->deficit(m)>0)){
            h.route.clear();gardener.tick();return;
        }
        if(loaded==0){h.mode="awaiting stone";h.retry=e.tick+20;return;}
        if(loaded==stoneGoal && produceJoinery(h))return;
        build(h);
    }
    boolean produceJoinery(Hand h){
        Material w=SPRUCE_PLANKS;
        int fences=Collections.frequency(plan.values(),SPRUCE_FENCE)-used(SPRUCE_FENCE)-h.count(SPRUCE_FENCE);
        int tables=Collections.frequency(plan.values(),CRAFTING_TABLE)-used(CRAFTING_TABLE)-h.count(CRAFTING_TABLE);
        if(fences<=0 && tables<=0)return false;
        if(h.count(w)<4){
            if(h.count(SPRUCE_LOG)==0)return false;
            craft(h,w,SPRUCE_LOG);boards++;
        }else if(tables>0)craft(h,CRAFTING_TABLE,w,w,null,w,w);
        else if(h.count(STICK)<2)craft(h,STICK,w,null,null,w);
        else if(approach(h,bench,2.6))craft(h,SPRUCE_FENCE,w,STICK,w,w,STICK,w);
        return true;
    }
    Block anchor(Block b){
        if(Scout.FLOWERS.contains(plan.get(b))){
            var ground=b.getRelative(BlockFace.DOWN);
            return Work.treeSoil(ground.getType())?ground:null;
        }
        if(b.getRelative(BlockFace.DOWN).getType().isOccluding())return b.getRelative(BlockFace.DOWN);
        for(var side:SIDES){
            Block a=b.getRelative(side);
            if(e.plugin.placed(a)&&a.getType().isOccluding())return a;
        }
        return null;
    }
    // A worker needs an exit after the placement. Avoid sealing the work cell.
    boolean leavesExit(Hand h,Block future){
        Block start=h.p.getLocation().getBlock();
        var q=new ArrayDeque<Block>();
        var seen=new HashSet<Block>();
        q.add(start);seen.add(start);
        while(!q.isEmpty()){
            Block b=q.remove();
            if(b.getLocation().distanceSquared(start.getLocation())>=25)return true;
            for(var f:SIDES)for(int dy:new int[]{0,1,-1}){
                Block col=b.getRelative(f),a=col.getRelative(0,dy,0);
                if(a.equals(future)||a.getRelative(BlockFace.UP).equals(future)||seen.contains(a))continue;
                if(dy>0&&!open(b.getRelative(0,2,0))||dy<0&&!open(col.getRelative(BlockFace.UP)))continue;
                if(stand(a)){seen.add(a);q.add(a);}
            }
        }
        return false;
    }
    void build(Hand h){
        h.mode="building";
        if(next==null){
            double best=Double.MAX_VALUE;
            for(var entry:plan.entrySet()){
                Block b=entry.getKey();Material m=entry.getValue();
                if(b.getY()>Math.min(alder.origin.getY(),willow.origin.getY())+3&&loaded<stoneGoal)continue;
                if(built.containsKey(b)||skipped.getOrDefault(b,0)>e.tick||b.getType()==m)continue;
                if(anchor(b)==null)continue;
                if(h.count(m)==0&&(m!=SPRUCE_PLANKS||h.count(SPRUCE_LOG)==0))continue;
                double score=b.getLocation().distanceSquared(h.p.getLocation())+b.getY()*20+(m==SPRUCE_FENCE?150:0);
                if(score<best){best=score;next=b;}
            }
            if(next==null){h.retry=e.tick+60;return;}
        }
        Block b=next;Material m=plan.get(b);
        if(!approach(h,b,3.1))return;
        if(!b.isEmpty()&&h.chop(b))return;
        if(m==SPRUCE_PLANKS&&h.count(m)==0){craft(h,m,SPRUCE_LOG);boards++;}
        if(b.isEmpty()&&anchor(b)!=null&&leavesExit(h,b)&&e.plugin.placeOwned(h.p,b,m,anchor(b))){built.put(b,m);mark();}
        else skipped.put(b,e.tick+800);
        next=null;
    }
}
