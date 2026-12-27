package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shared facts, conversation turns and short errands. All mutations run on Paper's main thread. */
final class Crew {
    static final Set<String> ERRANDS=Set.of("meet","share","farm","woodlot","store","home","build","explore");
    record Errand(String job,String resume,boolean directed,Material item,int count,long started) {}
    private final Mineions plugin;
    private final Map<String,Errand> errands=new HashMap<>();
    private final Deque<String> history=new ArrayDeque<>();
    private final Map<String,String> plans=new HashMap<>(),results=new HashMap<>(),progress=new HashMap<>();
    private final Map<String,Long> retry=new HashMap<>(),lastErrand=new HashMap<>();
    private record Blocked(Location from,Location to,long until) {
        boolean unchanged(Player p,Player other,long now){
            return now<until && p!=null && other!=null && p.getWorld()==from.getWorld() &&
                other.getWorld()==to.getWorld() && p.getLocation().distanceSquared(from)<100 &&
                other.getLocation().distanceSquared(to)<100;
        }
    }
    private final Map<String,Blocked> blocked=new HashMap<>();
    private record Attempt(double best,long time,int failures){}
    private final Map<String,Attempt> attempts=new HashMap<>();
    private String nextSpeaker="Alder",replyTo="";
    private long nextChat,replyExpires;
    private int replies;
    private boolean quiet;
    private final ChatPolicy chat=new ChatPolicy();
    boolean report(){return chat.report(System.currentTimeMillis(),quiet);}
    void tell(String fact){
        var facts=plugin.getConfig().getStringList("ownerNotes");
        facts.remove(fact);facts.add(fact);
        while(facts.size()>5)facts.removeFirst();
        plugin.getConfig().set("ownerNotes",facts);plugin.saveConfig();
    }
    private static final Gson JSON=new Gson();
    Crew(Mineions plugin){
        this.plugin=plugin;
        quiet=plugin.getConfig().getBoolean("quiet");
        for(String s:plugin.getConfig().getStringList("conversation"))remember(s);
        for(String n:List.of("Alder","Willow"))plans.put(n,plugin.getConfig().getString("plans."+n,""));
        greet();
    }
    void save(){
        plugin.getConfig().set("conversation",new ArrayList<>(history));
        plugin.getConfig().set("quiet",quiet);
        plans.forEach((n,s)->plugin.getConfig().set("plans."+n,s));
        plugin.saveConfig();
    }
    void remember(String line){
        if(line.isBlank() || line.equals(history.peekLast()))return;
        history.add(line.substring(0,Math.min(line.length(),250)));
        while(history.size()>14)history.removeFirst();
    }
    void greet(){nextChat=System.currentTimeMillis()+ChatPolicy.SOCIAL;replies=0;replyTo="";}
    void quiet(boolean value){quiet=value;greet();if(!value)nextChat=System.currentTimeMillis()+9000;save();}
    boolean quiet(){return quiet;}
    boolean due(String name){
        long now=System.currentTimeMillis();
        if(replies>0 && now>replyExpires){replies=0;replyTo="";nextChat=now+ChatPolicy.SOCIAL;}
        return !quiet && now>=nextChat && name.equals(nextSpeaker);
    }
    void skip(String n){
        nextSpeaker=plugin.partner(n);
        nextChat=System.currentTimeMillis()+15000;
        replies=0;replyTo="";
    }
    void prompt(JsonObject q,String n,boolean social){
        q.add("ownerNotes",JSON.toJsonTree(plugin.getConfig().getStringList("ownerNotes")));
        q.add("history",JSON.toJsonTree(history));
        q.addProperty("social",social);
        q.addProperty("quiet",quiet);
        if(social){
            q.addProperty("replyTo",replyTo);
            if(replies>0)replies--;
            else replies=1;
            replyTo="";
            nextSpeaker=plugin.partner(n);
            nextChat=System.currentTimeMillis()+ChatPolicy.SOCIAL;
            replyExpires=System.currentTimeMillis()+35000;
        }
        String partner=plugin.partner(n);
        Player other=plugin.bot(partner);
        var team=new JsonObject();
        team.addProperty("partner",partner);
        team.addProperty("job",other==null?"offline":plugin.current(partner));
        team.addProperty("plan",plans.getOrDefault(partner,""));
        team.addProperty("ownPlan",plans.getOrDefault(n,""));
        team.addProperty("lastResult",results.getOrDefault(n,""));
        team.addProperty("progress",progress.getOrDefault(n,""));
        team.addProperty("partnerProgress",progress.getOrDefault(partner,""));
        team.addProperty("ownerTask",directed(n));
        team.addProperty("routeBlocked",blocked.containsKey(n)&&blocked.get(n).unchanged(
            plugin.bot(n),other,System.currentTimeMillis()));
        if(other!=null){
            team.addProperty("health",other.getHealth());
            team.addProperty("food",other.getFoodLevel());
            Map<String,Integer> items=new TreeMap<>();
            for(ItemStack i:other.getInventory().getStorageContents())if(i!=null&&!i.isEmpty())
                items.merge(i.getType().name(),i.getAmount(),Integer::sum);
            team.add("inventory",JSON.toJsonTree(items));
        }
        q.add("team",team);
    }
    void spoken(String n,String line,boolean social){
        if(quiet||line.isBlank())return;
        long now=System.currentTimeMillis();
        if(!social)return;
        if(replies<=0)return;
        nextSpeaker=plugin.partner(n);
        replyTo=n+": "+line;
        nextChat=now+2800;
        replyExpires=now+28000;
    }
    void plan(String n,String line){
        plans.put(n,line.substring(0,Math.min(140,line.length())));
    }
    boolean directed(String n){return errands.containsKey(n)&&errands.get(n).directed;}
    String status(String n){return progress.getOrDefault(n,"");}
    void progress(String n,String s){progress.put(n,s);}
    void cancel(String n){attempts.remove(n);errands.remove(n);retry.remove(n);progress.remove(n);}
    boolean begin(String n,String job,boolean directed,JsonObject q){
        return begin(n,job,directed,q,false);
    }
    boolean begin(String n,String job,boolean directed,JsonObject q,boolean planned){
        long now=System.currentTimeMillis();
        if(!directed && (errands.containsKey(n) || !plugin.current(n).equals("mine") ||
            !planned && now-lastErrand.getOrDefault(n,0L)<45000))return false;
        if(!directed && (job.equals("share")||job.equals("meet")) && blocked.containsKey(n) &&
            blocked.get(n).unchanged(plugin.bot(n),plugin.bot(plugin.partner(n)),now))return false;
        Material item=null;
        int count=1;
        if(job.equals("share")){
            item=q.has("item")?Material.matchMaterial(q.get("item").getAsString()):null;
            if(item==null || !item.isItem() || item.isAir())return false;
            count=q.has("count")?Math.max(1,Math.min(16,q.get("count").getAsInt())):1;
        }
        String resume=errands.containsKey(n)?errands.get(n).resume:plugin.current(n);
        if(errands.containsKey(n))plugin.restore(n,resume);
        plugin.suspend(n,job);
        errands.put(n,new Errand(job,resume,directed,item,count,now));
        progress.put(n,"starting "+job);
        lastErrand.put(n,now);
        return true;
    }
    void finish(String n,String message){finish(n,message,false);}
    void finish(String n,String message,boolean ok){
        Errand old=errands.get(n);
        if(old==null)return;
        results.put(n,message);
        lastErrand.put(n,System.currentTimeMillis());
        plugin.restore(n,old.resume);
        plugin.outcome(n,old.job,ok,message);
        if(!message.isBlank()&&(old.directed||report()))plugin.say(n,message);
    }
    boolean tick(String n,Player p,Work w){
        Errand task=errands.get(n);
        if(task==null)return false;
        long now=System.currentTimeMillis();
        if(now-task.started> (task.job.equals("build")?600000:240000)){
            finish(n,"I couldn't finish "+task.job+". Back to "+task.resume+".");return true;
        }
        if(!task.job.equals("share")&&!task.job.equals("meet"))return false;
        if(now<retry.getOrDefault(n,0L))return true;
        String partner=plugin.partner(n);
        Player other=plugin.bot(partner);
        if(other==null||other.getWorld()!=p.getWorld()){finish(n,"I can't reach "+partner+" right now.");return true;}
        if(p.getLocation().distanceSquared(other.getLocation())>6.25 || !p.hasLineOfSight(other)){
            double distance=p.getLocation().distance(other.getLocation());
            Attempt a=attempts.computeIfAbsent(n,k->new Attempt(distance,now,0));
            if(distance<a.best-.75)a=new Attempt(distance,now,0);
            if(now-a.time>=15000 || a.failures>=2){
                blocked.put(n,new Blocked(p.getLocation(),other.getLocation(),now+180000));
                finish(n,"I can't reach "+partner+" safely from "+plugin.coords(p.getLocation())+
                    (task.job.equals("share")?". I'm keeping the supplies for now.":"."));
                return true;
            }
            progress.put(n,"heading to "+partner);
            if(!w.approach(p,other.getLocation().getBlock(),1.7)){
                a=new Attempt(a.best,a.time,a.failures+1);
                retry.put(n,now+2500);
                progress.put(n,"looking for a safe route to "+partner);
            }
            attempts.put(n,a);
            return true;
        }
        if(task.job.equals("meet")){plugin.complete(n,"Made it to "+partner+".");return true;}
        // Inventory may have changed during travel. Recheck automatic gear
        // gifts at handoff so a broken tool cannot leave us without a backup.
        if(!task.directed && !new Progression(p).canSpare(task.item,task.count)){
            finish(n,"I need to keep my remaining equipment.");return true;
        }
        ItemStack gift=new ItemStack(task.item,task.count);
        var from=p.getInventory();
        var to=other.getInventory();
        if(!from.containsAtLeast(gift,task.count)){finish(n,"I don't have "+task.count+" "+task.item+".");return true;}
        if(to.firstEmpty()<0){finish(n,partner+"'s pack is full.");return true;}
        var before=Arrays.stream(from.getStorageContents()).map(i->i==null?null:i.clone()).toArray(ItemStack[]::new);
        var receiver=Arrays.stream(to.getStorageContents()).map(i->i==null?null:i.clone()).toArray(ItemStack[]::new);
        if(!from.removeItem(gift.clone()).isEmpty()||!to.addItem(gift.clone()).isEmpty()){
            from.setStorageContents(before);to.setStorageContents(receiver);
            finish(n,"Couldn't pass those over.");return true;
        }
        p.swingMainHand();
        plugin.complete(n,"Handed "+partner+" "+task.count+" "+task.item.name().toLowerCase(Locale.ROOT).replace('_',' ')+".");
        return true;
    }
}
