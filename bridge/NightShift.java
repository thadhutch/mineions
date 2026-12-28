package world.mineions;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * An exposed outdoor job can yield to one short, local plan. Keep the daytime
 * queue and its physical executor intact, even part way through a relative dig.
 * Night work is deliberately ephemeral. Already consumed items and furnace
 * contents remain in the world, but a restart cannot replay an edit or transfer.
 */
final class NightShift {
    private static final List<String> LOCAL=List.of("craft","smelt","cook","equip","smith","enchant",
        "place_torch","seal_entrance","emergency_shelter","inspect_inventory",
        "inspect_container","withdraw","deposit","scan_area","inspect_block",
        "inspect_direction","inspect_route","find_blocks","find_entities","look_at");
    private final Mineions plugin;
    private final String name;
    private final Planner planner;
    private final PhysicalActions physical;
    private final Deque<JsonObject> steps=new ArrayDeque<>();
    private String pausedAction="",lastResult="";
    private int revision;
    private long nextAsk,ticksToDawn;
    private boolean ready,opening,checkedExit,recovering;
    private final TerrainActions shelter;
    private Block anchor;
    private final Map<JsonObject,Long> failed=new HashMap<>();
    private long fallbackAt;
    private List<NightRisk.Option> options=List.of();

    NightShift(Mineions plugin,String name,Planner planner){
        this.plugin=plugin;
        this.name=name;
        this.planner=planner;
        physical=new PhysicalActions(plugin,name);
        shelter=new TerrainActions(plugin,name);
    }
    static boolean local(String action){return LOCAL.contains(action);}
    static boolean deferWork(String action,boolean exposed,boolean ownShelter){
        return !local(action) && (exposed || ownShelter);
    }
    static boolean exposed(long time,int sky){return time>=NightRisk.DUSK && time<24000 && sky>8;}
    static boolean outside(Player p){
        Block feet=p.getLocation().getBlock();
        if(p.getWorld().getEnvironment()!=World.Environment.NORMAL ||
            !exposed(p.getWorld().getTime(),feet.getLightFromSky()))return false;
        var risk=NightRisk.assess(p);
        return risk.restrict() && !risk.litCave(Work.rockRoof(feet));
    }
    static boolean permits(String mode,List<JsonObject> plan,List<NightRisk.Option> options){
        if(!"insert".equals(mode) || plan.isEmpty() || plan.size()>8)return false;
        for(var step:plan){
            if(local(step.get("action").getAsString()))continue;
            if(step!=plan.getFirst() || options.stream().noneMatch(o->o.walk().equals(step)))return false;
        }
        return true;
    }
    private static long now(){return System.nanoTime()/1_000_000L;}
    boolean paused(){return !pausedAction.isEmpty();}
    boolean working(){return ready && !steps.isEmpty();}
    int revision(){return revision;}
    JsonObject step(){return steps.peek();}
    boolean due(){return paused() && ready && steps.isEmpty() && ticksToDawn>200 && now()>=nextAsk;}
    void asked(){if(paused())nextAsk=now()+60_000;}
    String status(){
        if(!paused())return "";
        if(opening)return "Opening shelter at dawn";
        if(!ready)return "Night watch, waiting for safe footing and recovery";
        if(steps.isEmpty())return "Night watch, "+pausedAction+" resumes at dawn";
        var first=steps.peek();
        String action=first.get("action").getAsString();
        if(first.has("recipe"))action+=" "+first.get("recipe").getAsString();
        if(first.has("item"))action+=" "+first.get("item").getAsString();
        return "Night work, "+action;
    }
    void describe(JsonObject state){
        if(!paused())return;
        var info=new JsonObject();
        info.addProperty("pausedAction",pausedAction);
        info.addProperty("status",status());
        info.addProperty("running",!steps.isEmpty());
        info.addProperty("ticksToDawn",ticksToDawn);
        info.addProperty("lastResult",lastResult);
        info.add("steps",new Gson().toJsonTree(steps));
        var allowed=new ArrayList<>(LOCAL);
        if(recovering)allowed.removeIf(a->!PhysicalActions.emergency(a));
        else if(!options.isEmpty())allowed.add("walk_to");
        info.add("allowed",new Gson().toJsonTree(allowed));
        state.add("nightShift",info);
        state.addProperty("canPlan",ready && steps.isEmpty() && ticksToDawn>200);
    }
    void prompt(JsonObject request){
        Player p=plugin.bot(name);
        if(p!=null && p.getWorld().getEnvironment()==World.Environment.NORMAL && p.getWorld().getTime()>=NightRisk.DUSK){
            options=NightRisk.options(p,anchor==null?p.getLocation().getBlock():anchor,shelter);
            request.add("nightRisk",NightRisk.describe(p,options,shelter));
        }
        if(!paused())return;
        describe(request.getAsJsonObject("planner"));
        physical.prompt(request);
    }

    /** Planner has already checked each action's schema and quantities. */
    boolean accept(String mode,List<JsonObject> plan){
        if(!paused() || !ready || !steps.isEmpty() || !permits(mode,plan,options))return false;
        if(recovering && plan.stream().anyMatch(s->!PhysicalActions.emergency(s.get("action").getAsString())))return false;
        Player p=plugin.bot(name);
        if(p==null || p.getWorld().getTime()<NightRisk.DUSK || p.getWorld().getEnvironment()!=World.Environment.NORMAL)return false;
        failed.values().removeIf(expiry->expiry<=now());
        if(failed.containsKey(plan.getFirst()))return false;
        for(JsonObject step:plan)steps.addLast(step.deepCopy());
        revision++;
        plugin.getLogger().info(name+" planned night work "+steps+" before resuming "+pausedAction);
        return true;
    }
    void reset(){
        if(!paused())return;
        pausedAction=lastResult="";
        steps.clear();
        physical.reset();
        opening=ready=false;failed.clear();nextAsk=fallbackAt=0;anchor=null;options=List.of();
        revision++;
        plugin.reconsider(name);
    }
    private void finish(boolean ok,String detail){
        JsonObject step=steps.removeFirst();
        String action=step.get("action").getAsString();
        if(!ok){
            steps.clear();
            failed.put(step.deepCopy(),now()+90_000);
        }
        if(ok && action.equals("walk_to"))failed.clear();
        lastResult=action+" "+(ok?"completed":"blocked")+" — "+detail;
        nextAsk=now()+(ok?10_000:20_000);
        physical.reset();
        revision++;
        plugin.getLogger().info(name+" night "+lastResult);
        planner.nightResult(step,ok,detail);
    }

    private void seekCover(Player p,Block feet){
        if(!outside(p) || TerrainActions.enclosed(feet))return;
        var build=new JsonObject();
        build.addProperty("action","emergency_shelter");
        if(shelter.canShelter(p,feet) && accept("insert",List.of(build)))return;
        if(recovering)return;
        options=NightRisk.options(p,anchor,shelter);
        for(var site:options){
            if(site.shelterSite() && accept("insert",List.of(site.walk(),build)))return;
            if((site.roof() || site.blockLight()>=8) && accept("insert",List.of(site.walk())))return;
        }
    }

    /** True when the daytime controller must yield this tick. */
    boolean tick(Player p,Work w,String daytimeAction){
        long time=p.getWorld().getTime();
        if(p.getWorld().getEnvironment()!=World.Environment.NORMAL){reset();return false;}
        if(time<NightRisk.DUSK){
            if(!opening){
                if(paused() && !steps.isEmpty())finish(false,"Dawn. Check pending furnace work.");
                reset();
                if(checkedExit || !p.isOnGround())return false;
                checkedExit=true;
                if(!TerrainActions.enclosed(p.getLocation().getBlock()))return false;
                steps.addAll(shelter.exitSteps(p));
                if(steps.isEmpty())return false;
                pausedAction=daytimeAction;
                opening=true;
                ticksToDawn=0;
                revision++;
                w.release();
            }else if(steps.isEmpty()){
                reset();
                return false;
            }
        }else checkedExit=false;
        Block feet=p.getLocation().getBlock();
        if(!opening && paused() && steps.isEmpty() && !outside(p) &&
                !(TerrainActions.enclosed(feet) && shelter.hasExit(p))){
            reset();
            return false;
        }
        if(!paused()){
            // A shelter finished before dusk blocks skylight. Don't send a
            // miner through its own seal while waiting for the dawn exit.
            boolean sealed=TerrainActions.enclosed(feet) && shelter.hasExit(p);
            if(!deferWork(daytimeAction,outside(p),sealed))return false;
            if(!sealed && Set.of("mine","iron","coal","diamond").contains(daytimeAction) &&
                NightRisk.assess(p).canEnterCave() && w.enterAtDusk(p))return true;
            pausedAction=daytimeAction;
            anchor=feet;
            fallbackAt=now()+15000;
            revision++;
            w.release();
            plugin.reconsider(name);
        }
        // Combat can displace us well beyond the previously checked sites.
        if(!opening && !NightRisk.nearby(anchor,feet)){
            w.release();
            if(!steps.isEmpty())finish(false,"Displaced from shelter site. Check local footing again.");
            anchor=feet;
            options=List.of();
            failed.clear();
            revision++;
            nextAsk=0;
            fallbackAt=now()+5000;
        }
        ticksToDawn=opening?0:24000-time;
        // Injury blocks ordinary work, but must not prevent a stationary seal or a safe exit.
        recovering=p.getHealth()<14 || p.getFoodLevel()<=12;
        if(recovering && !opening && !steps.isEmpty() && !PhysicalActions.emergency(step().get("action").getAsString())){
            w.release();
            finish(false,"Recover before continuing night work");
        }
        ready=(recovering || w.readyLocal(p)) && p.getGameMode()==GameMode.SURVIVAL && p.isOnGround() && Work.safe(feet);
        if(p.getFireTicks()>0 || p.isInWater() || p.getFreezeTicks()>0){
            ready=false;
            if(!steps.isEmpty())finish(false,"Escaping environmental danger");
            w.work(p);
            return true;
        }
        // Give Opus first choice. A quiet model or repeated failed torch plans
        // must not leave a vulnerable bot standing in the open indefinitely.
        if(ready && steps.isEmpty() && now()>=fallbackAt && ticksToDawn>300){
            fallbackAt=now()+30000;
            seekCover(p,feet);
        }
        if(!ready || steps.isEmpty())return true;
        JsonObject step=steps.peek();
        String action=step.get("action").getAsString();
        String outcome;
        try{
            if(action.equals("walk_to") && (!NightRisk.nearby(anchor,feet) ||
                    options.stream().noneMatch(o->o.walk().equals(step)))){
                outcome="Shelter route changed, check nearby exits again";
            }else if(action.equals("craft")){
                if(plugin.crafting==null)return true;
                outcome=plugin.crafting.request(p,name,step,true);
                if(outcome.startsWith("Crafted "))outcome="OK "+outcome;
            }else outcome=physical.tick(p,w,step);
        }catch(RuntimeException failure){
            plugin.getLogger().log(java.util.logging.Level.WARNING,"Night action failed "+action,failure);
            outcome="Interrupted. Check actual inventory before retrying.";
        }
        if(outcome!=null){
            w.release();
            boolean success=outcome.startsWith("OK ");
            finish(success,success?outcome.substring(3):outcome);
        }
        return true;
    }
}
