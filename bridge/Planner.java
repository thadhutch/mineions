package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;

/** One durable objective per companion. Only the server advances the queue. */
final class Planner {
    private static final Set<String> RESOURCES=Set.of("wood","stone","coal","iron");
    private static final String DEFAULT="Survive and equip full iron armor";
    private final Mineions plugin;
    private final String name;
    private final Deque<JsonObject> steps=new ArrayDeque<>();
    private String goal=DEFAULT, blocked="", running="", result="";
    private int idle, retry, revision, failures;
    private String progress="";
    private final Set<String> visited=new HashSet<>();

    Planner(Mineions plugin,String name){
        this.plugin=plugin;this.name=name;
        String saved=plugin.getConfig().getString("planner."+name);
        if(saved!=null)try{
            JsonObject q=JsonParser.parseString(saved).getAsJsonObject();
            var restored=validate(q.getAsJsonArray("steps"),12);
            goal=q.get("goal").getAsString();
            blocked=q.get("blocked").getAsString();
            steps.addAll(restored);
        }catch(RuntimeException bad){plugin.getLogger().warning("Ignoring invalid plan for "+name);}
    }
    int revision(){return revision;}
    boolean executing(){return active() && blocked.isEmpty();}
    void provisioned(){if(wantsFood())done("Food in pack");}
    boolean wantsFood(){return action().equals("food")&&retry==0;}
    boolean active(){return !steps.isEmpty();}
    private String action(){return active()?steps.peek().get("action").getAsString():"mine";}
    JsonObject observation(){
        JsonObject q=new JsonObject();
        q.addProperty("goal",goal);
        q.add("steps",new Gson().toJsonTree(steps));
        q.addProperty("blocked",blocked);
        q.addProperty("lastResult",result);
        q.addProperty("canPlan",!active()||!blocked.isEmpty());
        return q;
    }
    String status(){
        return goal+" | "+(active()?steps.toString():"local mining")+
            (blocked.isEmpty()?"":" | blocked: "+blocked)+(result.isEmpty()?"":" | "+result);
    }
    private void save(){
        revision++;idle=0;progress="";visited.clear();
        plugin.getConfig().set("planner."+name,observation().toString());
        plugin.saveConfig();
        plugin.reconsider(name);
    }
    void clear(){
        goal=DEFAULT;blocked=result=running="";steps.clear();failures=retry=0;save();
    }
    void interrupt(){running="";idle=0;revision++;}
    private static List<JsonObject> validate(JsonArray input,int limit){
        if(input.size()>limit)throw new IllegalArgumentException();
        List<JsonObject> list=new ArrayList<>();
        for(JsonElement e:input){
            JsonObject step=e.getAsJsonObject();
            String a=step.get("action").getAsString();
            if(!RESOURCES.contains(a)&&!Crew.ERRANDS.contains(a)&&
                !Set.of("craft","surface","bench","mine","food").contains(a))throw new IllegalArgumentException();
            Set<String> keys=new HashSet<>(Set.of("action"));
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
    boolean accept(JsonObject q,boolean auto){
        if(auto && (active()&&blocked.isEmpty()||!plugin.current(name).equals("mine")))return false;
        try{
            String mode=q.get("mode").getAsString(), title=q.get("goal").getAsString().strip();
            if(!Set.of("replace","insert").contains(mode)||title.isBlank()||title.length()>120)return false;
            var next=validate(q.getAsJsonArray("steps"),8);
            if(next.isEmpty())return false;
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
            if(!insert)steps.clear();
            for(var step:next.reversed())steps.addFirst(step);
        }catch(RuntimeException invalid){return false;}
        blocked=running=result="";failures=retry=0;
        plugin.getConfig().set("holding."+name,false);
        plugin.resumePlan(name);
        save();
        plugin.getLogger().info(name+" planned "+status());
        return true;
    }
    private void done(String outcome){
        steps.removeFirst();running=blocked="";failures=retry=0;
        result=outcome;
        if(!active()){result="Finished steps for "+goal+" ("+outcome+")";goal=DEFAULT;}
        save();
    }
    private void fail(String reason){
        running="";failures++;retry=failures>=2?240:80;
        Player bot=plugin.bot(name);
        String location=bot==null?"offline":plugin.coords(bot.getLocation());
        blocked=action()+" at "+location+": "+reason;
        plugin.getLogger().info(name+" blocked "+blocked);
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
                default -> false;
            })total+=it.getAmount();
        }
        return total;
    }
    boolean stalledErrand(Player p,Work w){
        if(running.isEmpty()||!w.ready(p))return false;
        return stalled(p,w);
    }
    private boolean stalled(Player p,Work w){
        String mark=w.progressMark()+":"+Arrays.hashCode(p.getInventory().getStorageContents());
        if(!mark.equals(progress)){progress=mark;idle=0;visited.clear();}
        if(visited.size()<128 && visited.add(plugin.coords(p.getLocation())))idle=0;
        return ++idle>=60;
    }
    void tick(Player p,Work w){
        if(!w.ready(p)){
            idle=0;
            // Don't continue queued movement or digging while hurt.
            w.work(p);
            return;
        }
        if(retry>0){
            retry--;
            if(!active() || action().equals("mine") || failures>=2){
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
            w.changeRoute();
            fail("no progress for 15 active seconds. "+w.status());
            return;
        }
        if(a.equals("food")){
            if(Meals.fed(p))done("Food in pack");
            else fail("No safe food source or missing cooking supplies");
            return;
        }
        if(a.equals("mine")){
            w.work(p);
            if(w.smelting()||w.armored())idle=0;
            if(w.armored()&&active())done("Armor equipped");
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
            if(stock(p,a)>=step.get("count").getAsInt()){
                w.release();done("Collected "+stock(p,a)+" "+a);return;
            }
        }else if(a.equals("surface")?p.getLocation().getBlock().getLightFromSky()>=12:Gear.bench(p)!=null){
            w.release();done("Reached "+a);return;
        }
        if(!w.step(p,a)){w.release();fail("No safe way to reach "+a+" with current supplies");}
    }
}
