package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;

/** One durable objective per companion. Only the server advances the queue. */
final class Planner {
    private static final Set<String> RESOURCES=Set.of("wood","stone","coal","iron","diamond");
    private static final String DEFAULT="Survive and upgrade tools, weapons and armor";
    private final Mineions plugin;
    private final String name;
    private final Deque<JsonObject> steps=new ArrayDeque<>();
    final FieldNotes notes;
    private final PhysicalActions physical;
    final NightShift night;
    // Old steps below a temporary insertion are safe to resume if it fails.
    private int resumeCount,reviewTicks;
    private final JsonArray outcomes=new JsonArray();
    private long sequence;
    private final OreProgress oreProgress=new OreProgress();
    private int visitTicks;
    private String goal=DEFAULT, blocked="", running="", result="";
    private int idle, retry, revision, failures;
    private String progress="";
    private final Set<String> visited=new HashSet<>();

    Planner(Mineions plugin,String name){
        this.plugin=plugin;this.name=name;
        notes=new FieldNotes(plugin,name);
        physical=new PhysicalActions(plugin,name);
        night=new NightShift(plugin,name,this);
        String saved=plugin.getConfig().getString("planner."+name);
        if(saved!=null)try{
            JsonObject q=JsonParser.parseString(saved).getAsJsonObject();
            var restored=validate(q.getAsJsonArray("steps"),12);
            goal=q.get("goal").getAsString();
            if(goal.equals("Survive and equip full iron armor"))goal=DEFAULT;
            blocked=q.get("blocked").getAsString();
            if(q.has("outcomes"))for(var event:q.getAsJsonArray("outcomes")){
                sequence=event.getAsJsonObject().get("id").getAsLong();
                outcomes.add(event);
                if(outcomes.size()>12)outcomes.remove(0);
            }
            steps.addAll(restored);
            if(q.has("resumeCount"))resumeCount=q.get("resumeCount").getAsInt();
            if(hasPhysical()){
                discardBatch();
                blocked="Physical plan interrupted by restart. Check terrain and inventory before replanning.";
            }
        }catch(RuntimeException bad){plugin.getLogger().warning("Ignoring invalid plan for "+name);}
    }
    int revision(){return revision+night.revision();}
    String currentAction(){return action();}
    JsonObject currentStep(){return night.paused()?night.step():steps.peek();}
    boolean reviewing(){return reviewTicks>0;}
    String blocker(){return blocked;}
    boolean executing(){return !night.paused() && active() && blocked.isEmpty() && reviewTicks==0;}
    boolean manual(){return PhysicalActions.known(action()) || reviewTicks>0;}
    boolean targeting(UUID id){
        return action().equals("attack") && steps.peek().get("entity").getAsString().equals(id.toString());
    }
    private boolean hasPhysical(){
        return steps.stream().anyMatch(step->PhysicalActions.known(step.get("action").getAsString()));
    }
    private void discardBatch(){
        while(!steps.isEmpty() && steps.size()>Math.max(0,resumeCount))steps.removeFirst();
        if(hasPhysical())steps.clear();
        resumeCount=reviewTicks=0;
        physical.reset();
    }
    void provisioned(){if(wantsFood())done("Food in pack");}
    boolean canUnload(){
        if(night.paused())return false;
        // Never unload stock promised for a delivery, placement or construction.
        for(var s:steps)if(!Set.of("mine","stone","iron","diamond","coal","wood","surface","food","visit","bench")
                .contains(s.get("action").getAsString()))return false;
        return true;
    }
    boolean mining(){return Set.of("mine","iron","coal","diamond").contains(action());}
    boolean wantsFood(){return action().equals("food")&&retry==0;}
    boolean building(Pavilion design){
        return action().equals("pavilion") && blocked.isEmpty() && Pavilion.read(steps.peek()).equals(design);
    }
    boolean active(){return !steps.isEmpty();}
    private String action(){return active()?steps.peek().get("action").getAsString():"mine";}
    JsonObject observation(){
        JsonObject q=new JsonObject();
        q.add("outcomes",outcomes);
        q.addProperty("goal",goal);
        q.add("steps",new Gson().toJsonTree(steps));
        q.addProperty("blocked",blocked);
        q.addProperty("lastResult",result);
        q.addProperty("canPlan",!executing());
        if(reviewTicks>0)q.addProperty("awaitingInspectionReview",true);
        if(resumeCount>0)q.addProperty("resumeCount",resumeCount);
        return q;
    }
    void prompt(Player p,JsonObject request){
        request.add("planner",observation());
        physical.prompt(request);
        night.prompt(request);
        notes.prompt(p,request,goal+" "+action()+" "+blocked+" "+request.get("message").getAsString());
    }
    void nightResult(JsonObject step,boolean success,String reason){
        record(step.deepCopy(),success,reason);
        plugin.getConfig().set("planner."+name,observation().toString());
        plugin.saveConfig();
    }
    private void record(boolean success,String reason){
        JsonObject step=active()?steps.peek().deepCopy():new JsonObject();
        step.addProperty("action",action());
        record(step,success,reason);
    }
    private void record(JsonObject step,boolean success,String reason){
        Player p=plugin.bot(name);
        if(p==null)return;
        var e=new JsonObject();
        e.addProperty("id",++sequence);
        e.addProperty("world",p.getWorld().getUID().toString());
        e.addProperty("position",plugin.coords(p.getLocation()));
        e.addProperty("success",success);
        e.addProperty("reason",reason.substring(0,Math.min(160,reason.length())));
        e.add("step",step);
        outcomes.add(e);
        if(outcomes.size()>12)outcomes.remove(0);
        if(!success)notes.mark(p,"blocked",step.get("action").getAsString()+" "+reason);
    }
    String status(){
        return (night.paused()?night.status()+" | ":"")+goal+" | "+(active()?steps.toString():"local mining")+
            (blocked.isEmpty()?"":" | blocked: "+blocked)+(result.isEmpty()?"":" | "+result);
    }
    private void save(){
        if(plugin.builder!=null)plugin.builder.release(name);
        physical.reset();
        if(steps.size()<=resumeCount)resumeCount=0;
        notes.paths.reset();oreProgress.reset();
        revision++;idle=visitTicks=0;progress="";visited.clear();
        plugin.getConfig().set("planner."+name,observation().toString());
        plugin.saveConfig();
        plugin.reconsider(name);
    }
    void clear(){
        night.reset();
        goal=DEFAULT;blocked=result=running="";steps.clear();resumeCount=reviewTicks=0;failures=retry=0;save();
    }
    void interrupt(){
        night.reset();
        notes.paths.reset();running="";idle=reviewTicks=0;revision++;
        if(hasPhysical()){
            discardBatch();
            blocked="Physical work interrupted. Check current position and supplies.";
            save();
        }
    }
    private static List<JsonObject> validate(JsonArray input,int limit){
        if(input.size()>limit)throw new IllegalArgumentException();
        List<JsonObject> list=new ArrayList<>();
        for(JsonElement e:input){
            JsonObject step=e.getAsJsonObject();
            if(!step.getAsJsonPrimitive("action").isString())throw new IllegalArgumentException();
            String a=step.get("action").getAsString();
            if(PhysicalActions.known(a)){
                PhysicalActions.validate(a,step);
                list.add(step);
                continue;
            }
            if(!RESOURCES.contains(a)&&!Crew.ERRANDS.contains(a)&&
                !Set.of("pavilion","visit","craft","surface","bench","mine","food").contains(a))throw new IllegalArgumentException();
            Set<String> keys=new HashSet<>(Set.of("action"));
            if(a.equals("pavilion")){
                keys.addAll(Set.of("wood","roof"));
                Pavilion.read(step);
            }
            if(a.equals("visit")){
                keys.add("site");
                var id=step.getAsJsonPrimitive("site");
                if(!id.isString() || !id.getAsString().matches("[a-z0-9_-]{1,32}"))throw new IllegalArgumentException();
            }
            if(a.equals("craft")){
                keys.add("recipe");
                if(!step.get("recipe").getAsString().matches("[a-z0-9_][a-z0-9_./:-]{0,127}"))throw new IllegalArgumentException();
            }
            if(a.equals("share")){
                keys.add("item");
                Material m=Material.matchMaterial(step.get("item").getAsString());
                if(m==null||!m.isItem()||m.isAir())throw new IllegalArgumentException();
            }
            if(a.equals("share")||RESOURCES.contains(a)){
                keys.add("count");
                if(!step.get("count").toString().matches("[1-9][0-9]?")||
                    step.get("count").getAsInt()>(a.equals("share")?16:32))throw new IllegalArgumentException();
            }
            if(!keys.equals(step.keySet()))throw new IllegalArgumentException();
            list.add(step);
        }
        return list;
    }
    // Local mining makes torches as soon as fuel arrives. Waiting for a
    // stockpile before resuming mine can therefore keep consuming the target.
    // Leave explicit orders and batches that spend or deliver coal intact.
    static void skipCoalQuota(List<JsonObject> next,boolean auto){
        if(!auto || next.isEmpty() || !next.getLast().get("action").getAsString().equals("mine"))return;
        for(int i=next.size()-2;i>=0;i--){
            String a=next.get(i).get("action").getAsString();
            if(a.equals("coal"))next.remove(i);
            // The mining controller restocks torches with either coal or charcoal.
            else if(a.equals("craft") && i>0 && next.get(i).has("recipe") &&
                    Set.of("torch","minecraft:torch").contains(next.get(i).get("recipe").getAsString()) &&
                    next.get(i-1).get("action").getAsString().equals("coal")){
                next.remove(i);
                next.remove(--i);
            }else if(!a.equals("stone") && !a.equals("iron"))break;
        }
    }
    boolean accept(JsonObject q,boolean auto){
        if(auto && !night.paused() && (executing()||!plugin.current(name).equals("mine")))return false;
        try{
            String mode=q.get("mode").getAsString(), title=q.get("goal").getAsString().strip();
            if(!Set.of("replace","insert").contains(mode)||title.isBlank()||title.length()>120)return false;
            var next=validate(q.getAsJsonArray("steps"),8);
            if(next.isEmpty())return false;
            if(auto && night.paused())return night.accept(mode,next);
            skipCoalQuota(next,auto);
            if(auto)for(var step:next){
                String a=step.get("action").getAsString();
                if(!IronSurvey.allowedDig(a,step.has("vertical")?step.get("vertical").getAsString():"",
                        step.has("length")?step.get("length").getAsInt():0))return false;
            }
            for(var step:next)if(step.has("site") && !notes.allowed(plugin.bot(name),step.get("site").getAsString()))return false;
            boolean insert=mode.equals("insert");
            // Models sometimes include the interrupted step again after their
            // prerequisites. Merge that overlap before spending any materials.
            if(insert && active()){
                var tail=new ArrayList<>(steps);
                for(int k=Math.min(next.size(),tail.size());k>0;k--){
                    if(next.subList(next.size()-k,next.size()).equals(tail.subList(0,k))){
                        next.subList(next.size()-k,next.size()).clear();
                        break;
                    }
                }
            }
            if(next.isEmpty() || insert && steps.size()+next.size()>12)return false;
            for(int i=0;i<next.size();i++){
                if(next.get(i).get("action").getAsString().equals("mine") &&
                    (i<next.size()-1 || insert&&active()))return false;
            }
            if(auto && !blocked.isEmpty() && active() && steps.peek().equals(next.getFirst()))return false;
            if(!active() || !auto&&!insert)goal=title;
            // Never restart a partly completed relative movement after an insertion.
            if(insert && hasPhysical() && reviewTicks==0 && blocked.isEmpty())return false;
            if(!insert)steps.clear();
            resumeCount=insert && !hasPhysical()?steps.size():0;
            reviewTicks=0;
            for(var step:next.reversed())steps.addFirst(step);
        }catch(RuntimeException invalid){return false;}
        blocked=running=result="";failures=retry=0;
        plugin.getConfig().set("holding."+name,false);
        if(!auto)night.reset();
        plugin.resumePlan(name);
        save();
        plugin.getLogger().info(name+" planned "+status());
        return true;
    }
    private void done(String outcome){
        record(true,outcome);
        boolean inspection=action().startsWith("inspect_") || action().startsWith("find_") || action().equals("scan_area");
        steps.removeFirst();running=blocked="";failures=retry=0;
        if((inspection || outcome.startsWith("Emergency shelter") || outcome.startsWith("Sealed entrance")) && (steps.isEmpty() || steps.size()==resumeCount))reviewTicks=160;
        result=outcome;
        if(!active()){result="Finished steps for "+goal+" ("+outcome+")";goal=DEFAULT;}
        save();
    }
    private void fail(String reason){
        record(false,reason);
        running="";failures++;retry=failures>=2?240:80;
        Player bot=plugin.bot(name);
        String location=bot==null?"offline":plugin.coords(bot.getLocation());
        blocked=action()+" at "+location+": "+reason;
        // A failed detour must not trap the original task if Opus is offline.
        plugin.getLogger().info(name+" blocked "+blocked);
        if(PhysicalActions.known(action())){
            discardBatch();
            failures=0;
        }else if(action().equals("visit")){
            notes.avoid(steps.removeFirst().get("site").getAsString());
            failures=0;
        }else if(resumeCount>0 && steps.size()>resumeCount && failures>=3){
            // Keep the failure receipt, but don't penalize the interrupted step.
            result="Abandoned detour after three failures: "+blocked;
            discardBatch();
            blocked="";
            retry=failures=0;
        }
        save();
    }
    void errand(String job,boolean success,String message){
        if(!job.equals(running))return;
        if(success)done(message);else fail(message);
    }
    private int stock(Player p,String resource){
        int total=0;
        for(var it:p.getInventory().getStorageContents())if(it!=null){
            Material m=it.getType();
            if(switch(resource){
                case "wood" -> Tag.LOGS.isTagged(m);
                case "stone" -> m==Material.COBBLESTONE||m==Material.COBBLED_DEEPSLATE;
                case "coal" -> m==Material.COAL;
                case "iron" -> m==Material.RAW_IRON;
                case "diamond" -> m==Material.DIAMOND;
                default -> false;
            })total+=it.getAmount();
        }
        return total;
    }
    private boolean reviewOre(Player p,Work w,String ore){
        if(ore.isEmpty())return false;
        int held=stock(p,ore);
        if(!oreProgress.stalled(ore,held,w.minedBlocks()))return false;
        if(ore.equals("iron"))w.dryBranch(p);
        w.changeRoute();
        fail("48 cuts without more "+ore+" (holding "+held+"). Try another site or change prerequisites.");
        return true;
    }
    boolean stalledErrand(Player p,Work w){
        if(running.isEmpty()||!w.ready(p))return false;
        return stalled(p,w);
    }
    private int aimless;
    private boolean stalled(Player p,Work w){
        String mark=w.progressMark()+":"+Arrays.hashCode(p.getInventory().getStorageContents());
        if(!mark.equals(progress)){progress=mark;idle=aimless=0;visited.clear();}
        // Moving in circles should not buy unlimited time on a mining step.
        if(mining() && !w.smelting() && ++aimless>=180){
            aimless=0;
            if(w.oreTarget().equals("iron"))w.dryBranch(p);
            return true;
        }
        int limit=Set.of("visit","surface","wood","mine").contains(action())?NavigationGraph.MAX_STEPS*2:128;
        if(visited.size()<limit && visited.add(plugin.coords(p.getLocation())))idle=0;
        return ++idle>=60;
    }
    private boolean ready(Player p,Work w){
        return NightShift.local(action())?w.readyLocal(p):w.ready(p);
    }
    void tick(Player p,Work w){
        if(reviewTicks>0){
            if(--reviewTicks==0)plugin.reconsider(name);
            return;
        }
        if(PhysicalActions.known(action()) && retry==0){
            boolean shelter=PhysicalActions.emergency(action());
            if(p.getGameMode()!=GameMode.SURVIVAL || p.getWorld().getEnvironment()!=World.Environment.NORMAL || p.getFireTicks()>0 ||
                    p.isInWater() || p.getFreezeTicks()>0 || !shelter && !ready(p,w)){
                w.release();fail("Unsafe for this physical action right now");return;
            }
            String outcome;
            try{outcome=physical.tick(p,w,steps.peek());}
            catch(RuntimeException e){
                plugin.getLogger().log(java.util.logging.Level.WARNING,"Failed "+action(),e);
                outcome="Execution interrupted. Inspect the result before retrying.";
            }
            if(outcome!=null){
                w.release();
                if(outcome.startsWith("OK "))done(outcome.substring(3));else fail(outcome);
            }
            return;
        }
        if(action().equals("pavilion")){
            if(!w.ready(p)){w.release();return;}
            if(retry>0 && --retry>0)return;
            if(!blocked.isEmpty()){blocked="";save();}
            String outcome=plugin.builder.tick(name,p,w,Pavilion.read(steps.peek()));
            if(outcome!=null){
                w.release();
                if(outcome.startsWith("Verified "))done(outcome);else fail(outcome);
            }
            return;
        }
        if(!ready(p,w)){
            idle=0;
            // Don't continue queued movement or digging while hurt.
            w.work(p);
            return;
        }
        if(w.recovering() && (mining() || action().equals("surface") || action().equals("wood"))){
            idle=0;
            if(w.recover(p))return;
            if(Work.openGround(p.getLocation().getBlock())){retry=failures=0;blocked="";save();}
        }
        if(action().equals("visit") && retry==0){
            String outcome=++visitTicks>NavigationGraph.MAX_STEPS*5 || stalled(p,w)?"Walking route stalled":
                notes.visit(p,w,steps.peek().get("site").getAsString());
            if(outcome!=null){
                w.release();
                if(outcome.startsWith("Reached "))done(outcome);else fail(outcome);
            }
            return;
        }
        if(retry>0){
            retry--;
            if(!active() || action().equals("mine") || failures>=2 && !action().equals("surface") && !action().equals("wood")){
                w.work(p);
                if(!active() && !progress.isEmpty() && !progress.equals(w.progressMark())){
                    blocked="";failures=retry=0;save();return;
                }
                progress=w.progressMark();
            }
            if(retry==0){
                w.release();
                if(!active()){blocked="";save();}
            }
            return;
        }
        String a=action();
        if(stalled(p,w)){
            if(mining())w.blockedMining(p);
            w.changeRoute();
            fail("no productive progress; changing route. "+w.status());
            return;
        }
        if(a.equals("food")){
            if(Meals.fed(p))done("Food in pack");
            else fail("No safe food source or missing cooking supplies");
            return;
        }
        if(a.equals("mine")){
            // A final mine step can run for the whole shift. Let Opus
            // reconsider it just like an explicit ore collection request.
            if(reviewOre(p,w,w.oreTarget()))return;
            w.work(p);
            if(w.smelting()||w.kitComplete())idle=0;
            if(w.kitComplete()&&active())done("Diamond kit equipped");
            return;
        }
        JsonObject step=steps.peek();
        if(Crew.ERRANDS.contains(a)){
            if(plugin.beginStep(name,a,step))running=a;
            else fail("Cannot start "+a);
            return;
        }
        if(a.equals("craft")){
            if(plugin.crafting==null)return;
            String outcome=plugin.crafting.request(p,name,step,true);
            if(outcome.startsWith("Crafted "))done(outcome);else fail(outcome);
            return;
        }
        if(RESOURCES.contains(a)){
            int held=stock(p,a);
            if(held>=step.get("count").getAsInt()){
                w.release();done("Collected "+held+" "+a);return;
            }
            if((a.equals("coal") || a.equals("iron") || a.equals("diamond")) && reviewOre(p,w,a))return;
        }else if(a.equals("surface")?p.isOnGround() && Work.openGround(p.getLocation().getBlock()):Gear.bench(p)!=null){
            w.release();done("Reached "+a);return;
        }
        if(!w.step(p,a)){
            if(mining() || a.equals("surface") || a.equals("wood"))w.blockedMining(p);
            w.release();fail(w.failure(p,a));}
    }
}
