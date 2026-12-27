package world.mineions;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.function.Predicate;

final class Work {
    private static final int[][] DIR={{1,0},{0,1},{-1,0},{0,-1}};
    private static final Set<Material> STONE=EnumSet.of(Material.STONE,Material.DEEPSLATE);
    private static final Set<Material> DIAMOND=EnumSet.of(Material.DIAMOND_ORE,Material.DEEPSLATE_DIAMOND_ORE);
    private static final Set<Material> IRON=EnumSet.of(Material.IRON_ORE,Material.DEEPSLATE_IRON_ORE);
    private static final Set<Material> COAL=EnumSet.of(Material.COAL_ORE,Material.DEEPSLATE_COAL_ORE);
    private static final Set<Material> FILL=EnumSet.of(Material.ANDESITE,Material.GRANITE,Material.DIORITE,Material.TUFF,Material.CALCITE,Material.PACKED_ICE,Material.DRIPSTONE_BLOCK);
    private static final int MAX_ROCK=320, MAX_LOGS=32;
    final Gear gear;
    private String need="logs";
    private Block approachTarget, stepGoal, lastWaypoint;
    private int heading, routeAge, branchLength;
    private final Map<Block,Long> avoid=new HashMap<>();
    private long prospectAt, escapeAt, returnAt;
    private Block lastMine, timberReturn;
    private long shaftScan;
    private IronSurvey survey=new IronSurvey();
    private int nextCaveScan;
    boolean dry(Block b){return survey.dry(b.getX(),b.getY(),b.getZ());}
    private boolean depleted(Block b){
        return dry(b)||plugin.partnerDry(name,b);
    }
    void dryBranch(Player p){
        Block b=p.getLocation().getBlock();
        survey.record(b.getX(),b.getY(),b.getZ());
        nextCaveScan=0;scanAt=0;nextSurvey=0;nextResurvey=mined;
        plugin.getLogger().info(name+" marked dry iron branch at "+plugin.coords(b.getLocation()));
    }
    List<IronSurvey.Point> dryBranches(){return survey.recent();}
    private boolean joinMine(Player p,Block feet,long now){
        if(now<shaftScan || timberReturn!=null || feet.getY()<25)return false;
        shaftScan=now+30000;
        Player friend=plugin.bot(plugin.partner(name));
        Block goal=null;
        if(friend!=null && friend.getWorld()==p.getWorld() && plugin.current(plugin.partner(name)).equals("mine")
            && friend.getHealth()>=14 && friend.getLocation().getBlockY()<=feet.getY()-6)
            goal=friend.getLocation().getBlock();
        if(goal==null){
            Location known=plugin.getConfig().getLocation("mineLanding");
            if(known!=null && known.getWorld()==p.getWorld() && known.getBlockY()<=feet.getY()-6)
                goal=known.getBlock();
        }
        if(goal==null || depleted(goal) || !inside(goal) || !trail(p,goal,3,false))return false;
        phase="following existing mine";return true;
    }
    private int repaired,returnFailures;
    private static int planks(Player p){
        int total=0;
        for(ItemStack stack:p.getInventory().getStorageContents())
            if(stack!=null && Tag.PLANKS.isTagged(stack.getType()) && !stack.hasItemMeta())total+=stack.getAmount();
        return total;
    }
    // Count logs still waiting to be processed as well as crafted boards.
    private boolean packTimber(Player p,Block feet){
        if(quarry || packedTimber || mined>0 || logs==0 || logs>=12 || pick(p,false)<0 ||
            feet.getY()<home.getY()-6)return false;
        int boards=planks(p);
        for(ItemStack s:p.getInventory().getStorageContents())
            if(s!=null && Tag.LOGS.isTagged(s.getType()) && !s.hasItemMeta())boards+=4*s.getAmount();
        if(boards<20 && seek(p,"logs")){phase="packing timber";return true;}
        packedTimber=true;
        return false;
    }
    private boolean routing;
    private long lastTrail;
    private String timberKey(){return "timber."+name;}
    private void timber(Block b){
        timberReturn=b;
        plugin.getConfig().set(timberKey(),b==null?null:b.getLocation());
        if(b!=null)plugin.getConfig().set("mineLanding",b.getLocation());
        plugin.saveConfig();
    }
    private boolean trail(Player p,Block dest,double radius,boolean repair){
        long now=System.currentTimeMillis();
        if(now-lastTrail<800)return false;
        lastTrail=now;
        Block start=p.getLocation().getBlock();
        List<Block> found=Trail.find(plugin,start,dest,radius,avoid,
            repair?Math.min(6-repaired,Trail.supplies(p)):0);
        if(found.isEmpty() && dest!=null){
            Block leg=plugin.landmarks(name).paths.approach(start,dest);
            if(leg!=null && !leg.equals(dest)){
                found=Trail.find(plugin,start,leg,0,avoid,0);
                if(!found.isEmpty())plugin.getLogger().info(name+" following shared route via "+plugin.coords(leg.getLocation()));
            }
        }
        if(found.isEmpty() && dest==null){
            Block leg=plugin.landmarks(name).exitLeg(start);
            if(leg!=null)found=Trail.find(plugin,start,leg,0,avoid,0);
        }
        if(found.isEmpty())return false;
        route.clear();route.addAll(found);routing=true;lastWaypoint=null;routeAge=0;
        plugin.getLogger().info(name+" found "+found.size()+" steps to "+(dest==null?(openGround(found.getLast())?"daylight":"upper landing"):plugin.coords(dest.getLocation())));
        return true;
    }
    private int scanAt;
    private int blockedAttempts, escapeBudget=96, connector, bend=1;
    private boolean escaping, reclaiming;
    private Block seam, landingPoint, entrance, lastOutdoor;
    private long nextPrep, nextRescue;
    private String mineKey(){return "expeditions."+name;}
    private void remember(Block feet){
        if(feet.getLightFromSky()>=12 || !safe(feet))return;
        if(landingPoint!=null && landingPoint.getWorld()==feet.getWorld() &&
            landingPoint.getLocation().distanceSquared(feet.getLocation())<36)return;
        landingPoint=feet;
        var config=plugin.getConfig();
        if(lastOutdoor!=null){
            entrance=lastOutdoor;lastOutdoor=null;
            config.set(mineKey()+".entrance",entrance.getLocation());
        }
        config.set(mineKey()+".landing",feet.getLocation());
        config.set(mineKey()+".heading",heading);
        config.set(mineKey()+".length",branchLength);
        config.set(mineKey()+".connector",connector);
        config.set(mineKey()+".bend",bend);
        config.set("mineLanding",feet.getLocation());
        plugin.saveConfig();
    }
    boolean packFood(Player p){
        return target==null && route.isEmpty() && !escaping && !Meals.fed(p) && !NightShift.outside(p) &&
            p.getLocation().getBlock().getLightFromSky()>=12 && pick(p,true)>=0;
    }
    private boolean prepare(Player p){
        Block feet=p.getLocation().getBlock();
        if(feet.getLightFromSky()<12 || pick(p,true)<0)return false;
        lastOutdoor=feet;
        if(gear.provision(p)){phase="packing tools and lights";return true;}
        long now=System.currentTimeMillis();
        if(planks(p)<12 && logs<MAX_LOGS && now>=nextPrep){
            nextPrep=now+15000;
            if(seek(p,"logs")){phase="gathering spare wood";return true;}
        }
        if(landingPoint!=null && !depleted(landingPoint) && landingPoint.getY()<feet.getY()-5 && now>=returnAt){
            returnAt=now+15000;
            if(trail(p,landingPoint,1.5,false)){phase="returning to mine";return true;}
            if(entrance!=null && inside(entrance) && feet.getLocation().distanceSquared(entrance.getLocation())>4 &&
                path(feet,b->b.equals(entrance))){phase="returning to entrance";return true;}
        }
        return false;
    }
    void blockedMining(Player p){
        if(surveyCount>0 && route.size()>0 && !quarry){
            // A stalling route can be reissued from either end of a corridor.
            // Exclude its destination as well as its next step.
            avoid.put(route.getLast(),System.currentTimeMillis()+30000);
        }
        if(++blockedAttempts<2 || escaping || openGround(p.getLocation().getBlock()) ||
            System.currentTimeMillis()<nextRescue)return;
        release();
        escaping=true;blockedAttempts=0;lastTrail=0;
        visited.clear();skipped.clear();turn();
        plugin.getLogger().info(name+" switching to mine exit recovery at "+plugin.coords(p.getLocation()));
    }
    private boolean removable(Block b){
        return inside(b) && !plugin.camp(b) && !plugin.reserved(b) && plugin.ownStation(name,b);
    }
    private Ladders.Run ladder;
    private long retryLadder;
    private int ladderAttempts;
    private boolean buildLadder(Player p,Block feet){
        long now=System.currentTimeMillis();
        if(ladder==null){
            if(now<retryLadder || !p.isOnGround())return false;
            ladderAttempts=0;
            ladder=Ladders.find(plugin,p);
            if(ladder==null)return false;
        }
        Block next=ladder.missing(plugin,p);
        if(next!=null){
            if(p.getEyeLocation().distanceSquared(center(next).add(0,.5,0))<=4.5*4.5){
                if(plugin.placeOwned(p,next,Material.LADDER,next.getRelative(ladder.wall()))){
                    ladderAttempts=0;phase="placing ladder";
                    if(Ladders.rung(feet))p.setVelocity(new Vector(0,.16,0));
                    return true;
                }
            }
            // The roof over the approach can hide the upper rungs even when
            // they are in reach. Step onto the completed section first.
            boolean onWall=feet.getX()==ladder.base().getX() && feet.getZ()==ladder.base().getZ();
            Block onto=onWall?feet.getRelative(BlockFace.UP):ladder.base();
            if(++ladderAttempts<=24 && Ladders.rung(onto) && Ladders.stand(onto)){
                if(onWall && Ladders.rung(feet)){
                    Vector v=center(onto).subtract(p.getLocation()).toVector();
                    return Ladders.move(p,onto,v.clone().setY(0),v.getY());
                }
                route.add(onto);return true;
            }
        }else if(safe(ladder.exit())){
            var path=Trail.find(plugin,feet,ladder.exit(),0,avoid,0);
            if(!path.isEmpty()){
                route.addAll(path);ladder=null;phase="taking ladder";return true;
            }
        }
        ladder=null;retryLadder=now+15000;
        return false;
    }
    private static boolean soil(Block b){
        return switch(b.getType()){
            case DIRT,GRASS_BLOCK,COARSE_DIRT,PODZOL -> true;
            default -> false;
        };
    }
    private boolean escapeCell(Block b){
        return inside(b) && !claimed.contains(b) && !skipped.contains(b) &&
            (clear(b)||rock(b)||soil(b)&&!protectedSite(b));
    }
    private boolean canCut(Player p,Block cut){
        return (soil(cut)||pick(p,IRON.contains(cut.getType()))>=0) && sight(p,cut)!=null;
    }
    // Ascend one block at a time. Clear jump headroom first, then the two
    // destination cells. Never excavate the floor or step into an unseen drop.
    private boolean cutExit(Player p,Block feet){
        if(escapeBudget<=0 || p.getInventory().firstEmpty()<0)return false;
        Block jump=feet.getRelative(0,2,0);
        if(!escapeCell(jump)){
            // Move sideways out from under a protected overhang before climbing.
            for(int[] d:DIR){
                Block next=feet.getRelative(d[0],0,d[1]),head=next.getRelative(0,1,0);
                if(!landing(next) || !escapeCell(next) || !escapeCell(head) ||
                    !escapeCell(next.getRelative(0,2,0)) || avoid.containsKey(next))continue;
                Block cut=!clear(head)?head:!clear(next)?next:null;
                if(cut==null){
                    if(!safe(next))continue;
                    route.add(next);return true;
                }
                if(!canCut(p,cut))continue;
                base=cut;aim(cut);recess=true;phase="clearing exit approach";return true;
            }
            return false;
        }
        for(int i=0;i<4;i++,turn()){
            int[] d=DIR[heading];
            Block next=feet.getRelative(d[0],1,d[1]),head=next.getRelative(0,1,0);
            if(!landing(next)||!escapeCell(next)||!escapeCell(head)||avoid.containsKey(next))continue;
            Block cut=!clear(jump)?jump:!clear(next)?next:!clear(head)?head:null;
            if(cut==null){
                if(!safe(next))continue;
                route.add(next);return true;
            }
            if(!canCut(p,cut))continue;
            base=cut;aim(cut);recess=true;phase="cutting exit stair";return true;
        }
        return false;
    }
    boolean recovering(){return escaping;}
    static boolean openGround(Block feet){
        if(feet.getLightFromSky()<12 || !safe(feet) ||
            feet.getWorld().getHighestBlockYAt(feet.getX(),feet.getZ(),HeightMap.MOTION_BLOCKING_NO_LEAVES)>=feet.getY())return false;
        // A shaft of light overhead does not guarantee a walkable exit.
        for(int[] d:DIR){
            Block next=feet.getRelative(d[0],0,d[1]);
            if(safe(next) && next.getWorld().getHighestBlockYAt(next.getX(),next.getZ(),
                HeightMap.MOTION_BLOCKING_NO_LEAVES)<next.getY())return true;
        }
        return false;
    }
    boolean recover(Player p){
        if(!escaping)return false;
        origin(p);
        Block feet=p.getLocation().getBlock();
        if(p.isOnGround() && openGround(feet)){
            release();escaping=false;return false;
        }
        if(!route.isEmpty()){phase="climbing out";move(p);return true;}
        if(target!=null){dig(p);return true;}
        if(ladder!=null && buildLadder(p,feet))return true;
        if(p.isOnGround()?collect(p):!Ladders.rung(feet))return true;
        if(!openGround(feet) && System.currentTimeMillis()-lastTrail>=3000 &&
            trail(p,null,0,true))return true;
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)for(int y=0;y<=2;y++){
            Block b=feet.getRelative(x,y,z);
            if(!removable(b)||skipped.contains(b)||claimed.contains(b)||sight(p,b)==null ||
                b.getType()==Material.FURNACE && pick(p,false)<0)continue;
            base=b;aim(b);reclaiming=true;phase="reclaiming blocked workstation";return true;
        }
        if(buildLadder(p,feet) || p.isOnGround() && cutExit(p,feet))return true;
        escaping=false;nextRescue=System.currentTimeMillis()+30000;
        phase=failure(p,"surface");return false;
    }
    private boolean returning, fleeing;
    private long evadeAt;
    private final Set<Block> visited=new HashSet<>();
    private static final Set<Material> DANGER=EnumSet.of(Material.LAVA,Material.WATER,Material.MAGMA_BLOCK,
        Material.FIRE,Material.SOUL_FIRE,Material.CACTUS,Material.CAMPFIRE,Material.SOUL_CAMPFIRE,
        Material.SWEET_BERRY_BUSH,Material.POWDER_SNOW,Material.POINTED_DRIPSTONE);
    private static final Set<Block> claimed=new HashSet<>();
    private final Mineions plugin;
    private final String name;
    private final Deque<Block> route=new ArrayDeque<>();
    private Block base,target,home;
    private Material expected;
    private double progress;
    private int mined,delay,stuck,logs;
    private boolean coalFirst;
    private long pause;
    String snapshot(){return need+":"+mined/4+":"+logs/3+":"+phase.split(" ")[0];}
    void decision(String action){
        switch(action){
            case "coal" -> coalFirst=true;
            case "stone" -> coalFirst=false;
            case "rest" -> pause=System.currentTimeMillis()+15000;
            case "reroute" -> {if(phase.startsWith("No safe")||stuck>=3){abandon();turn();}}
        }
    }
    private Location previous;
    private String phase="starting";
    private final Set<Block> skipped=new HashSet<>();
    private long retry,notice;
    private void waitAt(String why){
        phase=why;
        if(System.currentTimeMillis()>=notice){
            plugin.routine(name,why+". I'll keep watch here.");
            notice=System.currentTimeMillis()+90000;
        }
    }
    private final boolean quarry;
    private final int surveyRadius;
    Work(Mineions plugin,String name){this(plugin,name,false);}
    Work(Mineions plugin,String name,boolean quarry){
        this.quarry=quarry;
        surveyRadius=Math.clamp(plugin.getConfig().getInt("prospectingRadius",40),40,112);
        this.plugin=plugin;this.name=name;gear=new Gear(plugin,name);
        heading=name.equals("Alder")?0:2;
    }
    String capabilities(Player p){
        String tool=diamondTool(p)?"iron+ pick, can harvest diamond":pick(p,true)>=0?"stone+ pick, can harvest iron":pick(p,false)>=0?
            "wooden pick, stone stairs only, cannot harvest iron":"no pick, cannot dig stone";
        return tool+"; surface follows walking routes and dry ladders, can place up to 16 carried ladders on a clear supported wall to a safe ledge. "+
            "Stairs remaining: "+escapeBudget+" cuts. Mining shift remaining: "+Math.max(0,MAX_ROCK-mined)+
            ". No free climbing or digging straight up. Use surface for escape.";
    }
    String failure(Player p,String action){
        if(p.getInventory().firstEmpty()<0)return "Inventory full";
        if(action.equals("surface") || action.equals("wood") && !openGround(p.getLocation().getBlock())){
            if(escapeBudget<=0)return "No route to daylight; emergency excavation budget exhausted";
            if(pick(p,false)<0)return "No route to daylight; no pickaxe for stone stairs"+
                (p.getInventory().contains(Material.LADDER)?"; checking ladder access":"; no ladders carried");
            return "No walkable route to daylight; need a safe ladder wall or clear staircase"+
                (pick(p,true)<0?" (wooden pick cannot cut iron)":"");
        }
        if(action.equals("bench"))return "No reachable table or safe placement; need a table or four planks";
        if(action.equals("wood"))return "No reachable unprotected tree";
        if(mined>=MAX_ROCK)return "Mining shift limit reached; surface travel remains available";
        if(action.equals("diamond") && !diamondTool(p))return "Diamond requires iron or better pickaxe";
        if(pick(p,action.equals("iron"))<0)return action.equals("iron")?"Iron requires a stone or better pickaxe":"Missing pickaxe";
        return "No safe exposed "+action+" or tunnel route within the work area";
    }
    String status(){return phase+(escaping?" exit cuts left="+escapeBudget:"")+" logs="+logs+" mined="+mined+" need="+need+" "+gear.status();}
    void release(){
        visitTarget=surveyGoal=null;
        if(base!=null) claimed.remove(base);
        if(target!=null)claimed.remove(target);
        ladder=null;reclaiming=false;recess=false;routing=false;target=base=stepGoal=null; progress=0; route.clear();routeAge=0;lastWaypoint=null;
    }
    static boolean clear(Block b){
        Material m=b.getType();
        return m.isAir() || m==Material.TORCH || m==Material.WALL_TORCH ||
            m==Material.SOUL_TORCH || m==Material.SOUL_WALL_TORCH || m==Material.SHORT_GRASS || m==Material.FERN || m==Material.LEAF_LITTER ||
            m==Material.SNOW && b.getBlockData() instanceof org.bukkit.block.data.type.Snow s && s.getLayers()==1;
    }
    static boolean safe(Block b){
        if(!clear(b)||!clear(b.getRelative(0,1,0))) return false;
        Block floor=b.getRelative(0,-1,0);
        if(!floor.getType().isOccluding() || floor.getType().hasGravity()) return false;
        return hazardFree(b);
    }
    static boolean hazardFree(Block b){
        for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            Block a=b.getRelative(x,y,z);
            if(DANGER.contains(a.getType())||a.isLiquid()) return false;
        }
        return true;
    }
    private static boolean artificial(Block b){
        Material m=b.getType();
        if(m.isAir()) return false;
        String t=m.name();
        return b.getState(false) instanceof TileState || t.contains("TORCH") || t.contains("PLANKS") ||
            t.contains("DOOR") || t.contains("GLASS") || t.contains("FENCE") || t.contains("BED") ||
            t.contains("RAIL") || t.contains("LADDER") || t.contains("BRICK") || t.contains("STAIRS") ||
            t.contains("SLAB") || t.contains("REDSTONE") || m==Material.COBBLESTONE || m==Material.CRAFTING_TABLE;
    }
    private boolean protectedSite(Block b){
        if(plugin.placed(b)||plugin.camp(b)||plugin.reserved(b)||!inside(b) ||
            b.getRelative(0,1,0).getType().name().endsWith("TORCH")) return true;
        for(int y=-1;y<=2;y++)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            Block a=b.getRelative(x,y,z);
            if((artificial(a)&&!(a.getType()==Material.TORCH && plugin.ownLight(a)))||a.isLiquid()||DANGER.contains(a.getType())||
                (y>0 && a.getType().hasGravity())) return true;
        }
        return !b.getWorld().getNearbyEntities(b.getLocation().add(.5,1.6,.5),.49,.65,.49,
            e->e instanceof LivingEntity).isEmpty();
    }
    // Paper 26.4.1 excludes grass blocks and podzol from the dirt tag.
    static boolean treeSoil(Material type){
        return Tag.DIRT.isTagged(type) || type==Material.GRASS_BLOCK || type==Material.PODZOL ||
            type==Material.MYCELIUM || type==Material.MOSS_BLOCK;
    }
    private boolean tree(Block b){
        if(!Tag.LOGS.isTagged(b.getType()) || !b.getType().name().endsWith("_LOG") ||
           !treeSoil(b.getRelative(0,-1,0).getType())) return false;
        int h=1;
        while(h<10 && b.getRelative(0,h,0).getType()==b.getType()) h++;
        if(h<3 || h>6 || !Tag.LEAVES.isTagged(b.getRelative(0,h,0).getType())) return false;
        for(int i=0;i<h;i++) if(protectedSite(b.getRelative(0,i,0))) return false;
        return true;
    }
    private boolean rock(Block b){
        Material type=b.getType();
        return (STONE.contains(type)||COAL.contains(type)||IRON.contains(type)||DIAMOND.contains(type)&&need.equals("diamond")||FILL.contains(type)) && !protectedSite(b);
    }
    private final Map<String,Block> offered=new LinkedHashMap<>();
    private Block selected;
    private Vector sight(Player p,Block b) {
        Location eye=p.getEyeLocation();
        for(double height:new double[]{.5,.1,.9}){
            Vector ray=center(b).add(0,height,0).subtract(eye).toVector();
            if(ray.lengthSquared()>4.45*4.45 || ray.lengthSquared()<.01)continue;
            var hit=p.getWorld().rayTraceBlocks(eye,ray,4.5,FluidCollisionMode.ALWAYS,true);
            if(hit!=null && b.equals(hit.getHitBlock()))return ray;
        }
        return null;
    }
    private boolean inside(Block b){
        if(home==null || home.getWorld()!=b.getWorld())return false;
        long dx=b.getX()-home.getX(), dz=b.getZ()-home.getZ();
        int radius=quarry || surveyCount==0 ? 40 : surveyRadius;
        return dx*dx+dz*dz<=radius*radius && b.getY()>=Math.min(galleryLevel()-1,home.getY()-1);
    }
    private boolean eligible(Material type, String resource){
        return switch(resource){
            case "stone" -> STONE.contains(type) || COAL.contains(type) && coalFirst;
            case "iron" -> IRON.contains(type);
            case "diamond" -> DIAMOND.contains(type);
            case "coal" -> COAL.contains(type);
            default -> false;
        };
    }
    private boolean landing(Block b){
        Block floor=b.getRelative(0,-1,0);
        return floor.getType().isOccluding() && !floor.getType().hasGravity()
            && !DANGER.contains(floor.getType()) && !claimed.contains(floor);
    }
    private boolean floorSafe(Block b,Block feet){
        if(b.getY()>=feet.getY()){
            // Head-height faces may overhang air, but refuse drops into an abyss.
            for(int y=b.getY();y>=feet.getY()-1;y--){
                Block candidate=b.getRelative(0,y-b.getY(),0);
                if(landing(candidate))return true;
                if(!clear(candidate.getRelative(0,-1,0)))return false;
            }
            return false;
        }
        if(b.getY()!=feet.getY()-1 || !landing(b) ||
            !clear(b.getRelative(0,1,0)) || !clear(b.getRelative(0,2,0)))return false;
        int dx=Math.abs(b.getX()-feet.getX()),dz=Math.abs(b.getZ()-feet.getZ());
        return dx+dz==1 && b.getWorld().getNearbyEntities(center(b).add(0,1.5,0),.52,1,.52,
            e->e instanceof LivingEntity).isEmpty();
    }
    private List<Block> faces(Player p){
        List<Block> result=new ArrayList<>();
        Block feet=p.getLocation().getBlock();
        if(pick(p,false)<0 || mined>=MAX_ROCK || need.equals("logs"))return result;
        for(int y=2;y>=-1;y--)for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            if(x==0 && z==0 && y!=2)continue;
            Block b=feet.getRelative(x,y,z);
            if(!eligible(b.getType(),need) || claimed.contains(b) || skipped.contains(b))continue;
            if(y==0 && !landing(b) || y==2 && !IRON.contains(b.getType()) && !DIAMOND.contains(b.getType()) && !COAL.contains(b.getType()))continue;
            if(floorSafe(b,feet) && sight(p,b)!=null && rock(b))result.add(b);
        }
        Vector facing=p.getEyeLocation().getDirection();
        result.sort(java.util.Comparator.comparingDouble(b->{
            Vector ray=center(b).subtract(p.getLocation()).toVector();
            double vein=seam!=null && (IRON.contains(b.getType()) || DIAMOND.contains(b.getType())) &&
                b.getLocation().distanceSquared(seam.getLocation())<=3?40:0;
            return ray.lengthSquared()-vein-ray.dot(facing)*1.3-(coalFirst&&COAL.contains(b.getType())?50:0);
        }));
        return result;
    }
    Map<String,String> offer(Player p){
        offered.clear();
        Map<String,String> choices=new LinkedHashMap<>();
        for(Block b:faces(p)){
            String key="b"+offered.size();
            offered.put(key,b);
            choices.put(key,b.getType().name()+" "+b.getX()+" "+b.getY()+" "+b.getZ());
            if(offered.size()==8)break;
        }
        return choices;
    }
    void choose(String key){
        selected=offered.get(key);
        if(selected!=null)delay=0;
    }
    private static Location center(Block b){return b.getLocation().add(.5,0,.5);}
    private int surveyCount,soilCuts,nextSurvey,nextResurvey=48;
    private Block surveyGoal;
    private boolean caveGoal,packedTimber,surveyGoalReached;
    boolean shortOnStone(){return need.equals("stone") && target==null;}
    private void logArrival(Player p){
        if(surveyGoal==null || !surveyGoal.equals(p.getLocation().getBlock()))return;
        surveyGoalReached=true;
        String note=caveGoal?"Potential cave, downhill rock opening":"Prospecting waypoint";
        plugin.landmarks(name).mark(p,"waypoint",note);
        plugin.landmarks(plugin.partner(name)).mark(p,"waypoint",note+" reported by "+name);
        surveyGoal=null;
    }
    private final Set<Long> surveyed=new HashSet<>();
    private static long sector(Block b){
        return ((long)(b.getX()>>3)<<32) ^ ((b.getZ()>>3)&0xffffffffL);
    }
    // Rank reachable landings, never buried ore. Prefer downhill openings in
    // exposed rock, then unexplored ridges. Split initial headings by miner.
    private boolean cave(Player p){
        if(quarry || !need.equals("iron") || mined<nextCaveScan)return false;
        nextCaveScan=mined+12;
        Block feet=p.getLocation().getBlock();
        var parents=new LinkedHashMap<Block,Block>();
        search(feet,b->false,parents);
        int best=0;
        Block goal=null;
        for(Block b:parents.keySet()){
            int distance=Math.abs(b.getX()-feet.getX())+Math.abs(b.getZ()-feet.getZ());
            if(distance<6 || b.getLightFromSky()>=10 || surveyed.contains(sector(b)) || depleted(b))continue;
            Material floor=b.getRelative(0,-1,0).getType();
            if(!STONE.contains(floor)&&!FILL.contains(floor))continue;
            int exits=0;
            for(int[] d:DIR){
                Block side=b.getRelative(d[0],0,d[1]);
                if(parents.containsKey(side)||parents.containsKey(side.getRelative(0,1,0))||
                   parents.containsKey(side.getRelative(0,-1,0)))exits++;
            }
            int score=IronSurvey.score(b.getY(),feet.getY()-b.getY(),distance,exits,b.getLightFromSky());
            if(score>best){best=score;goal=b;}
        }
        if(goal==null)return false;
        follow(feet,goal,parents);
        surveyed.add(sector(goal));surveyGoal=goal;caveGoal=true;
        phase="scouting cave";
        plugin.getLogger().info(name+" "+phase+" "+plugin.coords(goal.getLocation()));
        return true;
    }
    private boolean scout(Player p){
        int now=p.getTicksLived();
        if(quarry || now<nextSurvey || surveyCount>=16 || !need.equals("iron") && !need.equals("stone") && !need.equals("logs"))return false;
        Block feet=p.getLocation().getBlock();
        if(feet.getY()<home.getY()-12 || feet.getLightFromSky()<8)return false;
        if(!need.equals("logs") && surveyCount>=8 && mined<nextResurvey)return false;
        if(surveyCount>=8 && !need.equals("logs"))nextResurvey=mined+48;
        nextSurvey=now+180;surveyCount++;
        surveyed.add(sector(feet));
        int best=0;
        Block goal=null;
        var parents=new LinkedHashMap<Block,Block>();
        search(feet,b->false,parents);
        for(Block b:parents.keySet()){
            int dx=b.getX()-feet.getX(),dz=b.getZ()-feet.getZ(),drop=feet.getY()-b.getY();
            int dist=Math.abs(dx)+Math.abs(dz);
            if(dist<6 || surveyed.contains(sector(b)) || need.equals("iron") && depleted(b))continue;
            Material floor=b.getRelative(0,-1,0).getType();
            boolean rock=STONE.contains(floor)||FILL.contains(floor);
            boolean cave=rock && drop>=2 && b.getLightFromSky()<10;
            // Sweep back across the origin after the first outward leg.
            int headingBias=(name.equals("Alder")?dx:-dx)*(surveyCount<=6?1:-1)/2;
            int score=need.equals("logs") ? (treeSoil(floor)?50:0)+Math.min(dist,24)+headingBias :
                (cave?150:0)+(rock?50:0)+Math.min(16,drop)*3+Math.min(dist,24)
                +headingBias;
            if(score>best){goal=b;best=score;caveGoal=cave&&!need.equals("logs");}
        }
        if(goal==null)return false;
        follow(feet,goal,parents);
        surveyed.add(sector(goal));
        surveyGoal=goal;
        phase="scouting "+(caveGoal?"cave":need.equals("logs")?"wood":"rock");
        plugin.getLogger().info(name+" "+phase+" "+plugin.coords(goal.getLocation()));
        return true;
    }
    private void follow(Block start,Block goal,Map<Block,Block> parents){
        routing=false;route.clear();routeAge=0;lastWaypoint=null;
        for(Block r=goal;!r.equals(start);r=parents.get(r))route.addFirst(r);
    }
    private boolean path(Block start,Predicate<Block> goal){
        return search(start,goal,new HashMap<>());
    }
    private boolean search(Block start,Predicate<Block> goal,Map<Block,Block> from){
        var queue=new ArrayDeque<Block>();
        queue.add(start); from.put(start,null);
        long now=System.currentTimeMillis();
        avoid.values().removeIf(t->t<now);
        Set<Block> rejected=new HashSet<>();
        while(!queue.isEmpty() && from.size()<1500){
            Block b=queue.remove();
            if(goal.test(b)){
                follow(start,b,from);
                return true;
            }
            for(int[] d:DIR)for(int dy:new int[]{0,1,-1}){
                Block next=b.getRelative(d[0],dy,d[1]);
                if(from.containsKey(next)||avoid.containsKey(next)||rejected.contains(next)||!inside(next)||
                   !next.getWorld().isChunkLoaded(next.getX()>>4,next.getZ()>>4)) continue;
                if(dy>0&&!clear(b.getRelative(0,2,0)) || dy<0&&!clear(next.getRelative(0,2,0))) continue;
                if(!Ladders.stand(next)){rejected.add(next);continue;}
                from.put(next,b);queue.add(next);break;
            }
        }
        return false;
    }
    // Pack an idle field table before leaving. Only reclaim our own tracked
    // station with a clear, safe pickup square and no nearby users or supports.
    private boolean packBench(Player p){
        if(quarry || p.getInventory().contains(Material.CRAFTING_TABLE) ||
            p.getInventory().firstEmpty()<0 || pick(p,false)<0)return false;
        Block b=Gear.bench(p);
        if(b==null || !removable(b) || claimed.contains(b) || skipped.contains(b) ||
            !b.getRelative(BlockFace.UP).getType().isAir() ||
            b.equals(p.getLocation().getBlock().getRelative(BlockFace.DOWN)) || !landing(b) || !hazardFree(b) ||
            !b.getWorld().getNearbyEntities(center(b),4,3,4,e->e instanceof Player && e!=p).isEmpty())return false;
        for(int[] d:DIR)if(artificial(b.getRelative(d[0],0,d[1])))return false;
        base=b;aim(b);reclaiming=true;phase="packing field table";return true;
    }
    private boolean returnToBench(Block feet){
        return path(feet,stand->{
            if(stand.equals(feet))return false;
            for(int[] d:DIR)for(int y=-1;y<=1;y++){
                Block b=stand.getRelative(d[0],y,d[1]);
                if(b.getType()==Material.CRAFTING_TABLE && canSeeStation(stand,b))return true;
            }
            return false;
        });
    }
    private boolean seek(Player p,String resource){
        boolean wood=resource.equals("logs");
        return path(p.getLocation().getBlock(),stand->{
            for(int dy=wood?0:2;dy>=(wood?0:-1);dy--)for(int[] d:DIR){
                Block b=stand.getRelative(d[0],dy,d[1]);
                if(claimed.contains(b)||skipped.contains(b))continue;
                if(wood?tree(b):eligible(b.getType(),resource) && rock(b) &&
                    floorSafe(b,stand) && (dy!=0 || landing(b)) &&
                    (dy!=0 || clear(b.getRelative(0,1,0))) &&
                    (dy!=2 || !STONE.contains(b.getType()))){
                    phase=wood?"approaching tree":"approaching "+resource;
                    base=b;claimed.add(b);aim(wood?b.getRelative(0,1,0):b);return true;
                }
            }
            return false;
        });
    }
    private void turn(){
        heading=(heading+(name.equals("Alder")?1:3))%4;
        connector=branchLength=0;stepGoal=null;
    }
    // Cut a walkable, reversible staircase. Never dig beneath the miner.
    private boolean prospect(Player p){
        Block feet=p.getLocation().getBlock();
        visited.add(feet);
        if(feet.getY()<=galleryLevel()){
            // Parallel galleries separated by two unmined columns.
            if(connector==0 && branchLength>=24){
                heading=(heading+bend)%4;connector=3;branchLength=0;
            }else if(connector>0 && branchLength>=connector){
                heading=(heading+bend)%4;bend=4-bend;connector=branchLength=0;
            }
        }else if(branchLength>=10)turn();
        for(int i=0;i<4;i++){
            int[] d=DIR[heading];
            Block lower=feet.getRelative(d[0],0,d[1]);
            Block upper=lower.getRelative(0,1,0);
            Block down=lower.getRelative(0,-1,0);
            if(!inside(lower)||visited.contains(lower)||visited.contains(upper)||visited.contains(down)||
                avoid.containsKey(lower)||avoid.containsKey(down)||
                !landing(lower)||!validCell(lower)||!validCell(upper)){
                turn();continue;
            }
            Block cut=null;
            if(!clear(upper))cut=upper;
            else if(!clear(lower))cut=lower;
            else if(feet.getY()>galleryLevel() && validCell(down) && floorSafe(down,feet))cut=down;
            if(cut!=null){
                if(sight(p,cut)==null){turn();continue;}
                stepGoal=feet.getY()>galleryLevel()?down:null;
                base=cut;aim(cut);phase="prospecting";return true;
            }
            if(!safe(lower)){turn();continue;}
            route.add(lower);branchLength++;return true;
        }
        // A new opening at a previous landing can launch another branch.
        return path(feet,stand->{
            if(stand.equals(feet))return false;
            for(int[] d:DIR){
                Block front=stand.getRelative(d[0],0,d[1]);
                if(!visited.contains(stand)&&!avoid.containsKey(stand)&&inside(front)&&landing(front)&&rock(front)&&validCell(front)&&validCell(front.getRelative(0,1,0)))return true;
            }
            return false;
        });
    }
    // Project miners may expose buried stone through a short soil staircase.
    private boolean overburden(Block b){
        boolean starter=!quarry && (need.equals("stone") || need.equals("iron")) && soilCuts<16;
        return (starter || quarry && mined<24 && need.equals("stone")) && soil(b) && !protectedSite(b);
    }
    private boolean validCell(Block b){
        return !claimed.contains(b)&&!skipped.contains(b)&&!plugin.camp(b)&&
            (clear(b)||rock(b)||overburden(b));
    }
    private void aim(Block b){target=b;expected=b.getType();progress=0;claimed.add(b);}
    private void abandon(){
        if(base!=null)skipped.add(base);
        if(surveyGoal!=null){
            surveyed.add(sector(surveyGoal));surveyGoal=null;
        }
        if(!route.isEmpty())avoid.put(route.peek(),System.currentTimeMillis()+15000);
        release();stuck=0;delay=4;
    }
    // Only step off a ledge as a fallback. Check both the shaft and the landing.
    private boolean descend(Block feet) {
        for(int[] d:DIR){
            Block next=feet.getRelative(d[0],-2,d[1]);
            if(!inside(next)||avoid.containsKey(next)||!safe(next)||
                !clear(next.getRelative(0,2,0))||!clear(next.getRelative(0,3,0)))continue;
            if(!next.getWorld().getNearbyEntities(center(next),.6,1,.6,e->e instanceof LivingEntity).isEmpty())continue;
            route.add(next);phase="descending ledge";return true;
        }
        return false;
    }
    boolean evade(Player p,Location danger){
        if(!fleeing){release();fleeing=true;evadeAt=0;}
        origin(p);
        long now=System.currentTimeMillis();
        if(route.isEmpty() && now>=evadeAt){
            evadeAt=now+1000;
            Block feet=p.getLocation().getBlock();
            double distance=p.getLocation().distance(danger);
            path(feet,b->b.getY()>=feet.getY() && center(b).distance(danger)>=distance+4);
        }
        if(route.isEmpty())return false;
        phase="retreating";move(p);return true;
    }
    private void move(Player p) {
        Location l=p.getLocation();
        Block next=route.peek();
        if(!next.equals(lastWaypoint)){lastWaypoint=next;routeAge=0;}
        if(++routeAge>20){abandon();return;}
        if(!Ladders.stand(next)){
            if(visitTarget==null && routing && repaired<6 && p.isOnGround() && next.getY()>=l.getBlockY() &&
                Trail.repairable(plugin,next)){
                Block step=next.getRelative(0,-1,0);
                Material m=p.getInventory().contains(Material.COBBLESTONE)?Material.COBBLESTONE:Material.COBBLED_DEEPSLATE;
                if(plugin.placeOwned(p,step,m)){
                    repaired++;phase="repairing step";
                    plugin.getLogger().info(name+" repaired step at "+plugin.coords(step.getLocation()));
                    return;
                }
            }
            abandon();return;
        }
        Vector v=center(next).subtract(l).toVector();
        double dy=v.getY(); v.setY(0);
        if(v.length()<.34 && Math.abs(dy)<.55){
            route.remove();stuck=0;
            if(route.isEmpty()){routing=false;logArrival(p);}
            else if(Ladders.rung(l.getBlock()))move(p);
            return;
        }
        if(previous!=null && previous.getWorld()==l.getWorld() && l.distanceSquared(previous)<.015) stuck++; else stuck=0;
        previous=l;
        if(stuck>10 || v.length()>2.3 || dy>1.6 || dy< -2.1){abandon();return;}
        if(Ladders.move(p,next,v,dy)){phase=dy<0?"descending ladder":"climbing ladder";return;}
        if(v.length()<.02)return;
        if(!p.isOnGround()){
            if(dy<=0 && dy>-.6 && v.length()<1.5){
                double airSpeed=Math.min(.16,v.length()*.21);
                p.setVelocity(v.normalize().multiply(airSpeed).setY(p.getVelocity().getY()));
            }
            return;
        }
        double speed=Math.min(.25,v.length()*.45);
        v.normalize();
        p.setRotation(l.setDirection(v).getYaw(),0);
        if(dy>.55){
            if(!Ladders.passable(l.getBlock().getRelative(0,2,0))){abandon();return;}
            p.setVelocity(v.multiply(.14).setY(.42));
        } else p.setVelocity(v.multiply(speed));
    }
    private int pick(Player p,boolean needStone){
        int slot=Equipment.best(p,"PICKAXE");
        if(slot<0 || !needStone)return slot;
        return switch(p.getInventory().getItem(slot).getType()){
            case STONE_PICKAXE,COPPER_PICKAXE,IRON_PICKAXE,DIAMOND_PICKAXE,NETHERITE_PICKAXE -> slot;
            default -> -1;
        };
    }
    private boolean diamondTool(Player p){
        int slot=pick(p,true);
        return slot>=0 && Equipment.rank(p.getInventory().getItem(slot).getType(),"PICKAXE")>=Equipment.rank(Material.IRON_PICKAXE,"PICKAXE");
    }
    private boolean oreGoal(){return need.equals("iron") || need.equals("diamond");}
    private int galleryLevel(){
        if(quarry && home!=null)return home.getY()-10;
        return need.equals("diamond")?-53:16;
    }
    boolean returnFromQuarry(Player p){
        if(!quarry)return false;
        if(!escaping){release();escaping=true;lastTrail=0;}
        return recover(p);
    }
    private boolean recess;
    private boolean openRecess(Player p){
        if(mined>=MAX_ROCK || pick(p,false)<0)return false;
        Block feet=p.getLocation().getBlock();
        for(int[] d:DIR){
            Block b=feet.getRelative(d[0],1,d[1]);
            if((STONE.contains(b.getType())||FILL.contains(b.getType())) && landing(b) &&
                !claimed.contains(b)&&!skipped.contains(b)&&rock(b)&&sight(p,b)!=null){
                base=b;aim(b);recess=true;phase="cutting workstation recess";return true;
            }
        }
        return false;
    }
    private void dig(Player p){
        boolean wood=Tag.LOGS.isTagged(expected);
        Location eye=p.getEyeLocation();
        Vector ray=sight(p,target);
        boolean earth=escaping && recess && soil(target) || overburden(target) && floorSafe(target,p.getLocation().getBlock());
        if(target.getType()!=expected || ray==null || (reclaiming ? !removable(target) :
            protectedSite(target) || (!wood && (!earth&&!rock(target)||!floorSafe(target,p.getLocation().getBlock()))))){

            abandon();return;
        }
        PlayerInventory inv=p.getInventory();
        if(earth){
            int shovel=Equipment.best(p,"SHOVEL");
            if(shovel>=0)Mineions.equip(p,shovel);
            else for(int i=0;i<9;i++)if(inv.getItem(i)==null){inv.setHeldItemSlot(i);break;}
        }else if(!wood && expected!=Material.CRAFTING_TABLE){
            int i=pick(p,IRON.contains(expected));
            if(i<0 || DIAMOND.contains(expected) && !diamondTool(p)){abandon();return;}
            Mineions.equip(p,i);
            if(!target.isPreferredTool(inv.getItemInMainHand())){abandon();return;}
        }else{
            int axe=Equipment.best(p,"AXE");
            if(axe>=0)Mineions.equip(p,axe);
            else for(int i=0;i<9;i++) if(inv.getItem(i)==null){inv.setHeldItemSlot(i);break;}
        }
        p.setRotation(eye.setDirection(ray).getYaw(),eye.getPitch());
        p.swingMainHand();
        progress+=5*target.getBreakSpeed(p);
        if(progress<1)return;
        if(!p.breakBlock(target)){plugin.getLogger().info("Could not break "+target);abandon();return;}
        plugin.getLogger().info(name+" harvested "+expected);
        if(reclaiming){release();lastTrail=0;delay=3;return;}
        if(earth && !escaping)soilCuts++;
        if(IRON.contains(expected)||DIAMOND.contains(expected))seam=target;
        blockedAttempts=0;
        if(!target.equals(base))claimed.remove(target);
        if(!wood){
            if(escaping && recess)escapeBudget--;else mined++;
            if(recess){release();return;}
            lastMine=p.getLocation().getBlock();
            remember(lastMine);
            Block low=target.getRelative(0,-1,0);
            if(target.getY()<p.getLocation().getBlockY() && safe(target)){
                Block step=target;
                release();route.add(step);branchLength++;return;
            }
            if(stepGoal!=null && low.equals(stepGoal) && mined<MAX_ROCK && validCell(low)
               && floorSafe(low,p.getLocation().getBlock()) && sight(p,low)!=null){
                aim(low);return;
            }
            if(!IRON.contains(expected) && !DIAMOND.contains(expected) && mined<MAX_ROCK && low.getY()==p.getLocation().getBlockY() && !claimed.contains(low) && rock(low) && (!IRON.contains(low.getType()) || pick(p,true)>=0) && low.getRelative(0,-1,0).getType().isOccluding()){
                aim(low);return;
            }
        }else logs++;
        if(wood && target.getY()==base.getY()+1){aim(base);return;}
        Block above=target.getRelative(0,wood && target.equals(base)?2:1,0);
        if(logs<MAX_LOGS && wood && above.getType()==expected && above.getY()-base.getY()<6){
            aim(above);
            if(above.getY()-base.getY()==2 && safe(base))route.add(base);
        } else {release();delay=4;}
    }
    private void origin(Player p){
        Block feet=p.getLocation().getBlock();
        if(home==null || home.getWorld()!=feet.getWorld()){
            Location saved=plugin.getConfig().getLocation(timberKey());
            timberReturn=saved!=null && saved.getWorld()==feet.getWorld()?saved.getBlock():null;
            var cfg=plugin.getConfig();
            Location outside=cfg.getLocation(mineKey()+".entrance");
            entrance=outside!=null && outside.getWorld()==p.getWorld()?outside.getBlock():null;
            lastOutdoor=null;
            Location mine=cfg.getLocation(mineKey()+".landing");
            landingPoint=mine!=null && mine.getWorld()==p.getWorld()?mine.getBlock():null;
            if(landingPoint!=null){
                heading=cfg.getInt(mineKey()+".heading",heading)&3;
                branchLength=cfg.getInt(mineKey()+".length");
                connector=cfg.getInt(mineKey()+".connector");
                bend=cfg.getInt(mineKey()+".bend")==3?3:1;
            }
            seam=null;
            survey=new IronSurvey();nextCaveScan=0;surveyed.clear();surveyCount=soilCuts=nextSurvey=0;
            packedTimber=surveyGoalReached=false;nextResurvey=48;
            release();home=feet;lastMine=null;previous=null;visited.clear();skipped.clear();approachTarget=null;
        }
    }
    private Block visitTarget;
    boolean walkToSite(Player p,Block goal){
        origin(p);
        if(!goal.equals(visitTarget)){
            release();
            visitTarget=goal;
            lastTrail=0;
        }
        if(route.isEmpty() && !trail(p,goal,0,false))return false;
        if(!p.getWorld().isChunkLoaded(route.peek().getX()>>4,route.peek().getZ()>>4))return false;
        move(p);
        return true;
    }
    boolean approach(Player p,Block goal,double radius){
        if(goal==null || p.getWorld()!=goal.getWorld())return false;
        origin(p);
        if(!goal.equals(approachTarget)){release();returning=false;approachTarget=goal;}
        if(radius<1)radius=Math.min(.46,radius);
        double range=radius*radius;
        if(p.getLocation().distanceSquared(center(goal))<=range){route.clear();return true;}
        if(route.isEmpty() && !trail(p,goal,radius,false) &&
            !path(p.getLocation().getBlock(),b->center(b).distanceSquared(center(goal))<=range))return false;
        if(!route.isEmpty())move(p);
        return true;
    }
    private boolean canSeeStation(Block b,Block dest){
        Location eye=center(b).add(0,1.62,0);
        var hit=b.getWorld().rayTraceBlocks(eye,center(dest).add(0,.5,0).subtract(eye).toVector(),4.5,FluidCollisionMode.ALWAYS,true);
        return hit!=null && dest.equals(hit.getHitBlock());
    }
    private boolean collect(Player p){
        for(Entity e:p.getNearbyEntities(4,2,4)) if(e instanceof Item item && item.getOwner()==null && !PackManager.ignore(p,item)){
            Material t=item.getItemStack().getType();
            if((Tag.LOGS.isTagged(t)||t==Material.COBBLESTONE||t==Material.COBBLED_DEEPSLATE||t==Material.COAL||t==Material.CRAFTING_TABLE||t==Material.FURNACE||t==Material.RAW_IRON||t==Material.DIAMOND) &&
               safe(item.getLocation().getBlock()) && item.getLocation().distanceSquared(p.getLocation())>1 &&
               path(p.getLocation().getBlock(),b->b.equals(item.getLocation().getBlock())) && !route.isEmpty())return true;
        }
        return false;
    }
    boolean gatherStone(Player p){return gather(p,"stone");}
    boolean felling(){return target!=null&&expected!=null&&Tag.LOGS.isTagged(expected);}
    boolean gatherWood(Player p){return gather(p,"logs");}
    private boolean gather(Player p,String resource){
        origin(p);
        if(p.getHealth()<14||p.getFoodLevel()<=12||p.getInventory().firstEmpty()<0 ||
           p.getWorld().getEnvironment()!=World.Environment.NORMAL || mined>=MAX_ROCK || logs>=MAX_LOGS)return false;
        if(delay>0){delay--;return true;}
        if(!route.isEmpty()){move(p);return true;}
        if(target!=null){dig(p);return true;}
        if(!p.isOnGround()||collect(p))return true;
        if(resource.equals("stone") && pick(p,false)<0){
            if(gear.tick(p))return true;
            if(!gear.need(p).equals("logs"))return false;
            resource="logs";
        }
        need=resource;
        if(resource.equals("stone")){
            var visible=faces(p);
            if(!visible.isEmpty()){base=visible.get(0);aim(base);return true;}
        }
        return seek(p,resource);
    }
    int minedBlocks(){return mined;}
    String oreTarget(){
        if(target!=null || !route.isEmpty() || escaping)return "";
        return switch(need){
            case "iron","diamond","coal" -> need;
            default -> "";
        };
    }
    boolean rockLimitReached(){return mined>=MAX_ROCK;}
    String progressMark(){return mined+":"+logs+":"+escapeBudget;}
    boolean kitComplete(){return need.equals("done");}
    boolean smelting(){return gear.status().startsWith("smelting ");}
    boolean terrainAvailable(Block b){return mined<MAX_ROCK && !claimed.contains(b);}
    void terrainMined(){mined++;}
    boolean ready(Player p){return readyLocal(p) && !NightShift.outside(p);}
    boolean readyLocal(Player p){
        return p.getHealth()>=14 && p.getFoodLevel()>12 && p.getFireTicks()<=0 &&
            !p.isInWater()&&p.getFreezeTicks()==0&&p.getWorld().getEnvironment()==World.Environment.NORMAL &&
            System.currentTimeMillis()>=pause;
    }
    void changeRoute(){abandon();turn();visited.clear();lastTrail=0;}
    boolean toDaylight(Player p){
        origin(p);
        if(!route.isEmpty()){move(p);return true;}
        return System.currentTimeMillis()-lastTrail<800 || trail(p,null,0,true);
    }
    boolean step(Player p,String action){
        origin(p);
        if(delay>0){delay--;return true;}
        if(!route.isEmpty()){move(p);return true;}
        if(target!=null){dig(p);return true;}
        if(!p.isOnGround() && !Ladders.rung(p.getLocation().getBlock()) || collect(p))return true;
        Block feet=p.getLocation().getBlock();
        phase="planned "+action;
        if(action.equals("bench")){
            if(returnToBench(feet))return true;
            if(gear.prepareBench(p,p.getInventory().getStorageContents()))return true;
            return gear.relocate() && openRecess(p);
        }
        if(action.equals("surface")||action.equals("wood")&&!openGround(feet)){
            if(System.currentTimeMillis()-lastTrail<800)return true;
            if(trail(p,null,0,true)){
                if(timberReturn==null)timber(feet);
                return true;
            }
            return false;
        }
        if(action.equals("wood"))return gatherWood(p);
        if(mined>=MAX_ROCK || p.getInventory().firstEmpty()<0)return false;
        if(action.equals("diamond") && !diamondTool(p)){work(p);return true;}
        if(pick(p,action.equals("iron"))<0){
            // A resource step still needs the normal tool crafting and bench logic.
            if(action.equals("iron")){work(p);return true;}
            return false;
        }
        if(packTimber(p,feet))return true;
        if(!action.equals("stone")){
            if(feet.getLightFromSky()<12 && gear.illuminate(p)){phase="lighting tunnel";return true;}
            if(prepare(p))return true;
        }
        need=action;coalFirst=false;
        // Explicit ore steps need the same portable bench handling as mine.
        if(oreGoal() && packBench(p))return true;
        var visible=faces(p);
        if(!visible.isEmpty()){base=visible.getFirst();aim(base);return true;}
        long now=System.currentTimeMillis();
        if(now>=retry){skipped.clear();retry=now+30000;}
        if(now>=prospectAt || mined>=scanAt){
            prospectAt=now+10000;scanAt=mined+6;
            if(seek(p,action))return true;
        }
        return action.equals("iron") && (cave(p) || joinMine(p,feet,now)) || scout(p) || prospect(p);
    }
    void work(Player p){
        origin(p);
        if(fleeing){release();fleeing=false;}
        if(System.currentTimeMillis()<pause)return;
        if(delay>0){delay--;return;}
        Block feet=p.getLocation().getBlock();
        boolean outside=NightShift.outside(p);
        boolean emergency=p.getFireTicks()>0 || p.isInWater() || p.getFreezeTicks()>0;
        boolean hungry=p.getFoodLevel()<=12 && feet.getY()<home.getY()-4 && !NightShift.outside(p);
        if(emergency || hungry){
            if(!returning){release();returning=true;escapeAt=0;}
            long now=System.currentTimeMillis();
            if(route.isEmpty() && now>=escapeAt){
                escapeAt=now+3000;
                path(feet,b->!b.equals(feet) && (emergency ? safe(b) :
                    b.getY()>=feet.getY()+5 || b.getLightFromSky()>8));
            }
            if(!route.isEmpty()){phase="leaving danger";move(p);return;}
            if(emergency){waitAt("No safe escape found");return;}
        } else if(returning){release();returning=false;}
        if(p.getHealth()<14||p.getFoodLevel()<=12||p.getInventory().firstEmpty()<0||
           p.getWorld().getEnvironment()!=World.Environment.NORMAL || outside){
            if(p.getFoodLevel()<=12)waitAt("Hungry, please toss me food");
            else if(p.getHealth()<14 && p.getFoodLevel()<18)
                waitAt("I need food to heal at "+plugin.coords(p.getLocation()));
            else if(p.getHealth()<14)waitAt("Hurt, resting");
            else if(outside)waitAt("Waiting for safer conditions");
            else if(p.getInventory().firstEmpty()<0)waitAt("Inventory full");
            else phase="resting";
            if(target!=null)release();
            return;
        }
        approachTarget=null;
        if(!route.isEmpty()){phase="walking to "+route.peek().getLocation().toVector();move(p);return;}
        if(target!=null){phase="breaking "+expected;dig(p);return;}
        if(!p.isOnGround())return;
        if(collect(p))return;
        // Keep a portable reserve before leaving the trees for the first shaft.
        if(packTimber(p,feet))return;
        if(mined>0 && gear.illuminate(p)){phase="lighting tunnel";return;}
        if(gear.tick(p)){phase="crafting";return;}
        need=gear.need(p);
        if(need.equals("done")){phase="diamond kit ready";return;}
        if(need.equals("wait")){
            phase="workstation";
            Block dest=gear.destination(p);
            if(dest!=null && dest.getWorld()==p.getWorld()){
                // The furnace may be on a different level. Route to the
                // placement stance, then verify actual access in Gear.smelt.
                if(!path(feet,b->!b.equals(feet) && center(b).distanceSquared(center(dest))<=16 &&
                    canSeeStation(b,dest))){
                    Block stance=gear.furnaceApproach(p,dest);
                    if(stance!=null && !canSeeStation(stance,dest))stance=null;
                    if(trail(p,stance==null?dest:stance,stance==null?2:0,false))phase="returning to furnace approach";
                    else delay=8;
                }
            } else if(gear.relocate()){
                if(gear.status().endsWith("CRAFTING_TABLE") && returnToBench(feet)){
                    phase="returning to bench";
                }else if((gear.status().endsWith("CRAFTING_TABLE") || gear.status().endsWith("FURNACE")) && openRecess(p)){
                    return;
                }else if(!openGround(feet) && trail(p,null,0,true)){
                    if(timberReturn==null && planks(p)<4)timber(feet);
                    phase="climbing out of cramped tunnel";
                }else if(!path(feet,b->center(b).distanceSquared(center(feet))>=9 && !plugin.camp(b)))delay=8;
            }
            return;
        }
        if(mined>=MAX_ROCK || logs>=MAX_LOGS && need.equals("logs")){waitAt("Reached the work limit. Use /mineions mine for another shift");return;}
        long now=System.currentTimeMillis();
        if(now>=retry){skipped.clear();retry=now+30000;}
        if(timberReturn!=null){
            // A table near the exit may let us replace a pick before finding a tree.
            // Bring enough boards back for another bench and replacement handles.
            if(planks(p)<(logs>0?8:12) && logs<MAX_LOGS)need="logs";
            else if(center(feet).distanceSquared(center(timberReturn))<=4)timber(null);
            else if(now-lastTrail<800){delay=3;return;}
            else if(trail(p,timberReturn,1.5,false)){
                phase="returning to mine";returnFailures=0;return;
            }else if(++returnFailures<3){delay=12;return;}
            else {timber(null);returnFailures=0;waitAt("The old mining route is blocked. I'll try another opening");}
        }
        if((oreGoal()||need.equals("coal")) && prepare(p))return;
        if((need.equals("stone") || need.equals("iron") || need.equals("coal")) && packBench(p))return;
        if(need.equals("logs")){
            if(!openGround(feet) && trail(p,null,0,true)){
                if(timberReturn==null)timber(feet);
                phase="climbing for timber";return;
            }
            if(gear.status().endsWith("bench") && Gear.bench(p)==null && returnToBench(feet)){phase="returning to bench";return;}
            if(!seek(p,"logs")){
                if(scout(p))return;
                if(!openGround(feet) && path(feet,b->b.getY()>=feet.getY()+4 && !b.equals(feet))){
                    phase="climbing for timber";return;
                }
                blockedMining(p);waitAt("No safe tree nearby");delay=24;}
            return;
        }
        // Get off a camp ledge before mining out of pickup range.
        if(plugin.camp(feet) && descend(feet))return;
        List<Block> visible=faces(p);
        if(!visible.isEmpty()){
            base=visible.contains(selected)?selected:visible.get(0);
            selected=null;aim(base);phase="approaching "+need;return;
        }
        if(need.equals("coal")){
            if(seek(p,"coal")||logs<MAX_LOGS && seek(p,"logs"))return;
        }
        if(need.equals("stone") || oreGoal() && (now>=prospectAt || mined>=scanAt || surveyGoalReached)){
            surveyGoalReached=false;prospectAt=now+15000;scanAt=mined+6;
            if(seek(p,need))return;
        }
        if(cave(p) || oreGoal() && joinMine(p,feet,now))return;
        if(scout(p))return;
        // After a wood trip, return to the mine rather than wandering on grass.
        if(feet.getLightFromSky()>8 && now>=returnAt &&
           (oreGoal() || need.equals("coal"))){
            returnAt=now+8000;
            if(lastMine!=null && lastMine.getWorld()==feet.getWorld() && !depleted(lastMine) &&
               lastMine.getY()<feet.getY()-3 &&
               path(feet,b->center(b).distanceSquared(center(lastMine))<=2)){
                phase="returning to mine";return;
            }
            if(path(feet,b->!feet.equals(b) && b.getY()<=feet.getY() &&
                STONE.contains(b.getRelative(0,-1,0).getType()) &&
                !protectedSite(b.getRelative(0,-1,0)))){
                phase="seeking stone slope";return;
            }
        }
        if(!prospect(p)){
            if(descend(feet))return;
            blockedMining(p);waitAt("No safe route to "+need+" nearby");
            visited.clear();turn();delay=16;
        }
    }
}
