package world.mineions;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * An exposed outdoor job can yield to one short, local plan. Keep the daytime
 * queue and its physical executor intact, even part way through a relative dig.
 * Night work is deliberately ephemeral. Already consumed items and furnace
 * contents remain in the world, but a restart cannot replay an edit or transfer.
 */
final class NightShift {
    private static final List<String> LOCAL=List.of("craft","smelt","cook","equip",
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
    private boolean ready;
    private JsonObject failed;
    private long retryAfter;

    NightShift(Mineions plugin,String name,Planner planner){
        this.plugin=plugin;
        this.name=name;
        this.planner=planner;
        physical=new PhysicalActions(plugin,name);
    }
    static boolean local(String action){return LOCAL.contains(action);}
    static boolean exposed(long time,int sky){return time>=12000 && time<24000 && sky>8;}
    static boolean outside(Player p){
        return p.getWorld().getEnvironment()==World.Environment.NORMAL &&
            exposed(p.getWorld().getTime(),p.getLocation().getBlock().getLightFromSky());
    }
    static boolean permits(String mode,List<JsonObject> plan){
        if(!"insert".equals(mode) || plan.isEmpty() || plan.size()>8)return false;
        for(var step:plan)if(!local(step.get("action").getAsString()))return false;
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
        info.add("allowed",new Gson().toJsonTree(LOCAL));
        state.add("nightShift",info);
        state.addProperty("canPlan",ready && steps.isEmpty() && ticksToDawn>200);
    }
    void prompt(JsonObject request){
        if(!paused())return;
        describe(request.getAsJsonObject("planner"));
        physical.prompt(request);
    }

    /** Planner has already checked each action's schema and quantities. */
    boolean accept(String mode,List<JsonObject> plan){
        if(!paused() || !ready || !steps.isEmpty() || !permits(mode,plan))return false;
        Player p=plugin.bot(name);
        if(p==null || p.getWorld().getTime()<12000 || p.getWorld().getEnvironment()!=World.Environment.NORMAL)return false;
        if(plan.getFirst().equals(failed) && now()<retryAfter)return false;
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
        ready=false;failed=null;nextAsk=retryAfter=0;
        revision++;
        plugin.reconsider(name);
    }
    private void finish(boolean ok,String detail){
        JsonObject step=steps.removeFirst();
        String action=step.get("action").getAsString();
        if(!ok){
            steps.clear();
            failed=step;
            retryAfter=now()+90_000;
        }
        lastResult=action+" "+(ok?"completed":"blocked")+" — "+detail;
        nextAsk=now()+(ok?10_000:20_000);
        physical.reset();
        revision++;
        plugin.getLogger().info(name+" night "+lastResult);
        planner.nightResult(step,ok,detail);
    }

    /** True when the daytime controller must yield this tick. */
    boolean tick(Player p,Work w,String daytimeAction){
        long time=p.getWorld().getTime();
        if(time<12000 || p.getWorld().getEnvironment()!=World.Environment.NORMAL){
            if(paused() && !steps.isEmpty())finish(false,"Dawn or world change. Check pending furnace work.");
            reset();
            return false;
        }
        if(!paused()){
            if(local(daytimeAction) || !outside(p))return false;
            pausedAction=daytimeAction;
            revision++;
            w.release();
            plugin.reconsider(name);
        }
        ticksToDawn=24000-time;
        ready=w.readyLocal(p) && p.getGameMode()==GameMode.SURVIVAL && p.isOnGround() &&
            Work.safe(p.getLocation().getBlock());
        if(p.getFireTicks()>0 || p.isInWater() || p.getFreezeTicks()>0){
            if(!steps.isEmpty())finish(false,"Escaping environmental danger");
            w.work(p);
            return true;
        }
        if(!ready || steps.isEmpty())return true;
        JsonObject step=steps.peek();
        String action=step.get("action").getAsString();
        String outcome;
        try{
            if(action.equals("craft")){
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
