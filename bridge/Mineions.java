package world.mineions;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

public final class Mineions extends JavaPlugin implements Listener {
    private static final List<String> NAMES = List.of("Alder","Willow");
    static final Set<String> FOOD = Set.of("BREAD","APPLE","COOKED_BEEF","COOKED_CHICKEN",
        "BAKED_POTATO","CARROT","COOKED_PORKCHOP","COOKED_MUTTON","COOKED_COD","COOKED_SALMON","SWEET_BERRIES","GLOW_BERRIES","DRIED_KELP","MELON_SLICE","BEETROOT","POTATO");
    private final Map<String,String> tasks = new HashMap<>();
    private final Map<String,Long> alerts = new HashMap<>();
    private final Map<String,Pending> waiting = new HashMap<>();
    private record Pending(String id, long time, UUID player,boolean autonomous,UUID enemy,boolean social,int revision,ItemStack[] slots) {}
    private final Map<String,String> lastState=new HashMap<>(), notes=new HashMap<>();
    private final Map<String,Long> nextTurn=new HashMap<>();
    private final Map<String,Deque<Long>> turns=new HashMap<>();
    private boolean allowance(Map<String,Deque<Long>> ledger,String name,int max){
        var calls=ledger.computeIfAbsent(name,k->new ArrayDeque<>());
        long now=System.currentTimeMillis();
        while(!calls.isEmpty() && calls.peekFirst()<now-300000)calls.remove();
        if(calls.size()>=max)return false;
        calls.add(now);return true;
    }
    private void cancel(String n){
        var old=waiting.remove(n);
        if(old==null)return;
        try{
            Files.deleteIfExists(queue.resolve(old.id()+".ask"));
            Files.deleteIfExists(queue.resolve(old.id()+".reply"));
        }catch(Exception e){getLogger().warning(e.toString());}
    }
    private final Map<String,PackManager> packs=new HashMap<>();
    private final Map<String,Meals> meals=new HashMap<>();
    private final CombatReflexes reflexes=new CombatReflexes(this);
    boolean blastDanger(String n){return contacts.get(n) instanceof Creeper;}
    private final Map<String,Defense> defenses=new HashMap<>();
    private final Map<String,Planner> planners=new HashMap<>();
    void reconsider(String n){lastState.remove(n);nextTurn.remove(n);}
    void resumePlan(String n){
        if(!current(n).equals("mine"))job(n,"mine");
        meals.get(n).stop();
        Work w=workers.get(n);
        if(w!=null)w.release();
    }
    boolean building(String name,Pavilion design){
        return current(name).equals("mine") && planners.get(name).building(design) && bot(name)!=null;
    }
    boolean beginStep(String n,String job,JsonObject step){return crew.begin(n,job,false,step,true);}
    void outcome(String n,String job,boolean ok,String message){
        planners.get(n).errand(job,ok,message);
        if(settlement!=null)settlement.receipt(n,job,ok,message);
    }
    void complete(String n,String message){crew.finish(n,message,true);}
    private void think(String n,Player p){
        Work w=workers.get(n);
        if(w==null || planners.get(n).executing() && p.getHealth()>=14 && p.getFoodLevel()>12 || waiting.containsKey(n) ||
           System.currentTimeMillis()<nextTurn.getOrDefault(n,0L)) return;
        NightShift night=planners.get(n).night;
        if(night.paused()&&!night.due())return;
        String state=w.snapshot()+":"+p.getFoodLevel()+":"+(int)p.getHealth();
        if(!night.paused() && state.equals(lastState.get(n)))return;
        lastState.put(n,state);
        if(!allowance(turns,n,13)){lastState.remove(n);return;}
        nextTurn.put(n,System.currentTimeMillis()+5000);
        if(night.paused())night.asked();
        ask(n,"",null);
    }
    private final Map<String,Work> workers=new HashMap<>();
    private boolean lab;
    private Location camp;
    boolean camp(org.bukkit.block.Block b){
        return camp!=null && b.getWorld()==camp.getWorld() && Math.abs(camp.getBlockX()-b.getX())<=3 &&
            Math.abs(camp.getBlockZ()-b.getZ())<=3 && Math.abs(camp.getBlockY()-b.getY())<=4;
    }
    private UUID owner;
    private final Set<String> placed=new HashSet<>();
    boolean placed(org.bukkit.block.Block b){return placed.contains(coords(b.getLocation()));}
    @EventHandler(ignoreCancelled=true,priority=EventPriority.MONITOR)
    public void placedBlock(org.bukkit.event.block.BlockPlaceEvent event){
        if((Tag.SAPLINGS.isTagged(event.getBlock().getType()) || Homestead.crop(event.getBlock().getType()) || event.getBlock().getType()==Material.SUGAR_CANE) && NAMES.stream().anyMatch(n->event.getPlayer().equals(bot(n))))return;
        var block=event.getBlock();
        String key=stationKey(block);
        if(getConfig().contains(key)){
            getConfig().set(key,null);
            saveConfig();
        }
        if(placed.add(coords(block.getLocation()))){
            getConfig().set("placed",new ArrayList<>(placed));
            saveConfig();
        }
    }
    private String stationKey(org.bukkit.block.Block b){
        return "miningStations."+b.getWorld().getUID()+"."+b.getX()+"_"+b.getY()+"_"+b.getZ();
    }
    void trackStation(String name,org.bukkit.block.Block b){
        getConfig().set(stationKey(b),name+" "+b.getType());
        saveConfig();
    }
    boolean tracked(String name,org.bukkit.block.Block b){
        return (name+" "+b.getType()).equals(getConfig().getString(stationKey(b)));
    }
    boolean ownStation(String name,org.bukkit.block.Block b){
        if(b.getType()!=Material.CRAFTING_TABLE && b.getType()!=Material.FURNACE)return false;
        if(!tracked(name,b))return false;
        if(b.getState() instanceof org.bukkit.block.Furnace f)
            return f.getBurnTime()==0 && f.getInventory().isEmpty() && f.getInventory().getViewers().isEmpty();
        return true;
    }
    @EventHandler(ignoreCancelled=true,priority=EventPriority.MONITOR)
    public void stationBroken(org.bukkit.event.block.BlockBreakEvent event){
        var b=event.getBlock();
        for(var planner:planners.values())planner.notes.broken(b);
        if(!getConfig().contains(stationKey(b)))return;
        getConfig().set(stationKey(b),null);
        placed.remove(coords(b.getLocation()));
        getConfig().set("placed",new ArrayList<>(placed));
        saveConfig();
    }
    void job(String n,String task){
        if(builder!=null)builder.release(n);
        meals.get(n).stop();
        crew.cancel(n);suspended.remove(n);projects.reset(n);
        Work w=workers.remove(n);
        if(w!=null) w.release();
        tasks.put(n,task);lastState.remove(n);nextTurn.remove(n);
    }
    static void equip(Player p,int i){
        var inv=p.getInventory();
        if(i<9)inv.setHeldItemSlot(i);
        else {
            ItemStack selected=inv.getItemInMainHand();
            inv.setItemInMainHand(inv.getItem(i));
            inv.setItem(i,selected);
        }
    }
    private Path queue;
    Crafting crafting;
    private Projects projects;
    Builder builder;
    Homestead homestead;
    SettlementMission settlement;
    private Crew crew;
    private final Map<String,Work> suspended=new HashMap<>();
    private final Map<String,Long> nextErrandDecision=new HashMap<>();
    private Location base;
    Location home(){return base==null?null:base.clone();}
    void setHome(Location loc){
        base=loc.clone();
        getConfig().set("home",base);
        saveConfig();
    }
    boolean reserved(org.bukkit.block.Block b){return projects!=null&&projects.reserved(b)||builder!=null&&builder.reserved(b);}
    boolean placeOwned(Player p,org.bukkit.block.Block spot,Material material){
        return placeOwned(p,spot,material,spot.getRelative(0,-1,0));
    }
    boolean placeOwned(Player p,org.bukkit.block.Block spot,Material material,org.bukkit.block.Block support){
        Location center=spot.getLocation().add(.5,.5,.5);
        if(!material.isBlock() || !spot.getType().isAir() || p.getWorld()!=spot.getWorld() ||
            camp(spot)||placed(spot)||!spot.getWorld().getWorldBorder().isInside(center)||
            p.getEyeLocation().distanceSquared(center)>4.5*4.5||!visibleSpot(p,spot)||
            !spot.getWorld().getNearbyEntities(center,.5,.5,.5,e->e instanceof LivingEntity).isEmpty())return false;
        var below=spot.getRelative(0,-1,0);
        if(Homestead.crop(material) && below.getType()!=Material.FARMLAND)return false;
        Material cost=Homestead.seed(material);
        ItemStack unit=new ItemStack(cost);
        var inv=p.getInventory();
        if(!inv.containsAtLeast(unit,1))return false;
        var old=spot.getState();
        if(material==Material.LADDER){
            var face=support.getFace(spot);
            if(face==null || face.getModY()!=0 || !support.getType().isOccluding() || reserved(spot))return false;
            var data=(org.bukkit.block.data.Directional)material.createBlockData();
            if(!data.getFaces().contains(face))return false;
            data.setFacing(face);
            spot.setBlockData(data,false);
        }else spot.setType(material,false);
        var event=new org.bukkit.event.block.BlockPlaceEvent(spot,old,support,unit.clone(),p,true,EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(event);
        if(event.isCancelled() || !event.canBuild() || spot.getType()!=material ||
            !inv.containsAtLeast(unit,1) || !inv.removeItem(unit).isEmpty()){
            old.update(true,false);return false;
        }
        p.swingMainHand();
        return true;
    }
    private static boolean visibleSpot(Player p,org.bukkit.block.Block spot){
        Location at=spot.getLocation();
        for(double y:new double[]{.5,.9,.1})for(double x:new double[]{.5,.1,.9})for(double z:new double[]{.5,.1,.9})
            if(p.hasLineOfSight(at.clone().add(x,y,z)))return true;
        return false;
    }
    boolean partnerDry(String name,org.bukkit.block.Block b){
        Work other=workers.get(partner(name));
        Player friend=bot(partner(name));
        return other!=null && friend!=null && friend.getWorld()==b.getWorld() && other.dry(b);
    }
    FieldNotes landmarks(String n){return planners.get(n).notes;}
    String current(String n){return tasks.getOrDefault(n,"mine");}
    void progress(String n,String text){crew.progress(n,text);}
    void finish(String n,String message){crew.finish(n,message);}
    void suspend(String n,String task){
        Work w=workers.remove(n);
        if(w!=null){w.release();suspended.put(n,w);}
        tasks.put(n,task);
        lastState.remove(n);
        nextErrandDecision.put(n,System.currentTimeMillis()+12000);
    }
    void restore(String n,String task){
        Work w=suspended.remove(n);
        job(n,task);
        if(w!=null)workers.put(n,w);
    }
    @Override public void onDisable(){
        for(var planner:planners.values())planner.notes.flush();
        if(crew!=null)crew.save();
    }
    private final Set<String> lights=new HashSet<>();
    boolean ownLight(org.bukkit.block.Block b){return lights.contains(coords(b.getLocation()));}
    void light(org.bukkit.block.Block b){
        lights.add(coords(b.getLocation()));
        getConfig().set("lights",new ArrayList<>(lights));
        saveConfig();
    }

    Player leader(){return Bukkit.getPlayer(owner);}
    boolean nightPaused(String n){return planners.get(n).night.paused();}
    private static void activity(JsonObject q,String kind,String detail){
        q.addProperty("activity",kind);
        q.addProperty("progress",detail);
    }
    // Use the same server observation for chat, /status and the dashboard.
    private void describeActivity(String n,Player p,JsonObject q){
        if(p==null){activity(q,"offline","Offline");return;}
        String cover=defenses.get(n).status();
        Enemy threat=contacts.get(n);
        Planner plan=planners.get(n);
        String food=meals.get(n).status();
        boolean mine=current(n).equals("mine") || plan.night.paused();
        JsonObject step=mine?plan.currentStep():null;
        String batch=StationAwareness.progress(q,step);
        String station=StationAwareness.summary(q);
        if(!station.isEmpty())q.addProperty("stationSummary",station);
        if(reflexes.guarding(p))activity(q,"defense","Blocking incoming arrow");
        else if(!cover.isEmpty())activity(q,"defense",cover);
        else if(threat!=null)activity(q,"defense","Defending against "+threat.getType());
        else if(reflexes.looting(p))activity(q,"loot","Collecting mob drops");
        else if(p.hasActiveItem() && FOOD.contains(p.getActiveItem().getType().name()))
            activity(q,"eating","Eating "+p.getActiveItem().getType().name().toLowerCase(Locale.ROOT).replace('_',' '));
        else if(mine && plan.night.paused() && !plan.night.working())
            activity(q,"night",plan.night.status());
        else if(mine && !plan.night.paused() && !plan.blocker().isEmpty())
            activity(q,"blocked",plan.blocker());
        else if(!batch.isEmpty())activity(q,"furnace",batch);
        else if(mine && plan.night.paused())activity(q,"night",plan.night.status());
        else if(mine && plan.reviewing())activity(q,"review","Reviewing recent observations");
        else if(step!=null && PhysicalActions.known(plan.currentAction()))
            activity(q,"physical",plan.currentAction().replace('_',' '));
        else if(!food.isEmpty())activity(q,"meal",food);
        else if(Crew.ERRANDS.contains(current(n)))activity(q,"errand",crew.status(n));
        else if(mine && workers.containsKey(n))activity(q,"work",workers.get(n).status());
        else activity(q,"job",current(n));
    }
    JsonObject dashboard(String n){
        JsonObject state=planners.get(n).observation();
        state.remove("outcomes");
        state.addProperty("job",current(n));
        Player p=bot(n);
        planners.get(n).night.describe(state);
        if(p!=null){Progression.observe(p,state);packs.get(n).describe(p,state);}
        StationAwareness.observe(this,n,p,state);
        describeActivity(n,p,state);
        state.addProperty("thinking",waiting.containsKey(n));
        return state;
    }
    public void onEnable() {
        lights.addAll(getConfig().getStringList("lights"));
        Bukkit.getScheduler().runTask(this,()->crafting=new Crafting(this));
        lab=getConfig().getBoolean("lab");
        var xyz=getConfig().getIntegerList("camp");
        if(xyz.size()==3)camp=new Location(Bukkit.getWorlds().get(0),xyz.get(0),xyz.get(1),xyz.get(2));
        placed.addAll(getConfig().getStringList("placed"));
        owner = UUID.fromString(getConfig().getString("owner","00000000-0000-0000-0000-000000000000"));
        queue = getDataFolder().toPath().resolve("queue");
        queue.toFile().mkdirs();
        base=getConfig().getLocation("home");
        crew=new Crew(this);
        for(String n:NAMES){
            packs.put(n,new PackManager());
            defenses.put(n,new Defense(this,n));
            planners.put(n,new Planner(this,n));
            meals.put(n,new Meals(this,n));
            if(getConfig().getBoolean("holding."+n))tasks.put(n,"stay");
        }
        projects=new Projects(this);
        builder=new Builder(this);
        homestead=new Homestead(this);
        try{settlement=new SettlementMission(getDataFolder().toPath());}
        catch(IllegalStateException error){getLogger().warning(error.getMessage());}
        Bukkit.getPluginManager().registerEvents(this,this);
        Bukkit.getPluginManager().registerEvents(reflexes,this);
        Bukkit.getScheduler().runTaskTimer(this,reflexes::tick,10,1);
        Bukkit.getScheduler().runTaskTimer(this,this::pulse,10,5);
        Bukkit.getScheduler().runTaskTimer(this,new Telemetry(this)::tick,20,20);
    }
    Player bot(String name) {
        Player p = Bukkit.getPlayerExact("NPC_"+name);
        return p != null && !p.isOp() && p.getGameMode()==GameMode.SURVIVAL && !p.isDead() ? p : null;
    }
    String coords(Location l) {
        return l.getWorld().getName()+" "+l.getBlockX()+" "+l.getBlockY()+" "+l.getBlockZ();
    }
    void say(String name,String message) {
        String text = "["+name+"] "+message.replaceAll("[\\p{Cntrl}§]"," ");
        crew.remember(text);
        Bukkit.getOnlinePlayers().forEach(p -> p.sendMessage(text));
        getLogger().info(text);
    }
    @EventHandler(ignoreCancelled=true,priority=EventPriority.MONITOR)
    public void chat(AsyncPlayerChatEvent event) {
        if (!event.getPlayer().getUniqueId().equals(owner)) return;
        var request=ChatPolicy.parse(event.getMessage());
        if(request==null)return;
        var sender=event.getPlayer();
        Bukkit.getScheduler().runTask(this,()->{
            if(sender.isOnline()&&sender.getUniqueId().equals(owner))address(sender,request);
        });
    }
    private void address(Player sender,ChatPolicy.Request request){
        String name=request.name(),prompt=request.prompt(),action=request.action();
        if(prompt.length()>220){sender.sendMessage("Use 220 characters or fewer.");return;}
        crew.remember("Owner to "+name+": "+prompt);
        if(action.equals("remember")){
            crew.tell(prompt.substring(9).strip());
            sender.sendMessage("["+name+"] Saved that for both of us.");return;
        }
        if(action.equals("ask")){ask(name,prompt,sender);return;}
        Player worker=bot(name);
        if(worker==null){sender.sendMessage(name+" is offline.");return;}
        if(action.equals("status")){
            sender.sendMessage("["+name+"] "+current(name)+" · "+dashboard(name).get("progress").getAsString()+
                " · "+coords(worker.getLocation()));return;
        }
        if(contacts.containsKey(name)&&!action.equals("stay")){
            sender.sendMessage("["+name+"] Busy defending. Ask again when it's safe.");return;
        }
        cancel(name);
        if(Crew.ERRANDS.contains(action)){
            planners.get(name).interrupt();
            if(!crew.begin(name,action,true,new JsonObject())){
                sender.sendMessage("["+name+"] Couldn't start "+action+".");return;
            }
        }else{
            getConfig().set("holding."+name,action.equals("stay"));
            planners.get(name).clear();job(name,action);
        }
        sender.sendMessage("["+name+"] Starting "+action+".");
    }
    void routine(String name,String message){if(crew.report())say(name,message);}
    // fakeplayer's remove command disconnects the NPC and saves its inventory.
    // Its default spawn uses world spawn, so preserve the exact logout location here.
    private void park(){
        if(lab || Bukkit.getPlayer(owner)!=null)return;
        for(String n:NAMES){
            Player p=bot(n);
            if(p==null || p.getWorld().getEnvironment()!=World.Environment.NORMAL)continue;
            getConfig().set("logout."+n,p.getLocation());
            saveConfig();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"fp kill NPC_"+n);
        }
    }
    @EventHandler
    public void joined(PlayerJoinEvent event) {
        Player p=event.getPlayer();
        if(!owner.equals(p.getUniqueId()))return;
        crew.greet();
        boolean first=getConfig().getBoolean("firstJoin");
        Bukkit.getScheduler().runTaskLater(this,()->{
            if(!p.isOnline() || p.getWorld().getEnvironment()!=World.Environment.NORMAL) return;
            getConfig().set("firstJoin",false);
            saveConfig();
            spawn(p,p);
            if(first)p.sendMessage("Try: Alder, follow me  |  Willow, stand guard  |  /mineions status");
        },60);
    }
    @EventHandler(ignoreCancelled=true)
    public void pickup(EntityPickupItemEvent event) {
        if(!(event.getEntity() instanceof Player p)) return;
        for(String n:NAMES) if(p.getName().equals("NPC_"+n)) {
            var item=event.getItem();
            if(PackManager.ignore(p,item)){event.setCancelled(true);return;}
            String type=item.getItemStack().getType().name();
            boolean work=current(n).equals("mine") || Crew.ERRANDS.contains(current(n));
            if((item.getOwner()!=null && !p.getUniqueId().equals(item.getOwner())) || (!FOOD.contains(type) &&
                !reflexes.recoveringDrop(p,item) &&
                !(work && (Meals.RAW.contains(item.getItemStack().getType()) || type.endsWith("_SAPLING") || type.endsWith("_LOG") || type.endsWith("_PLANKS") || type.endsWith("_PICKAXE") ||
                    type.endsWith("_SHOVEL") || type.endsWith("_HOE") || type.endsWith("_SWORD") || type.endsWith("_AXE") || type.equals("SHIELD") ||
                    Set.of("DIAMOND","LAPIS_LAZULI","STRING","BOOK","OBSIDIAN","GOLD_INGOT","NETHERITE_SCRAP","NETHERITE_INGOT","NETHERITE_UPGRADE_SMITHING_TEMPLATE","BOW","ARROW","BUCKET","WATER_BUCKET","DIAMOND_HELMET","DIAMOND_CHESTPLATE","DIAMOND_LEGGINGS","DIAMOND_BOOTS","COBBLESTONE","COAL","RAW_IRON","IRON_INGOT","COBBLED_DEEPSLATE","WHEAT","WHEAT_SEEDS","SUGAR_CANE","LEATHER","CHEST",
                        "STICK","CRAFTING_TABLE","FURNACE","CHARCOAL","IRON_HELMET","IRON_CHESTPLATE",
                        "IRON_LEGGINGS","IRON_BOOTS","TORCH").contains(type))) &&
                !(type.endsWith("_LOG") && "gather".equals(tasks.get(n))))) event.setCancelled(true);
        }
    }
    private final Map<String,Deque<Long>> revivals=new HashMap<>();
    @EventHandler
    public void quit(org.bukkit.event.player.PlayerQuitEvent event){
        Player player=event.getPlayer();
        if(owner.equals(player.getUniqueId())){NAMES.forEach(this::cancel);crew.save();}
        for(String n:NAMES)if(player.getName().equals("NPC_"+n)){
            cancel(n);
            defenses.get(n).reset();
            reflexes.clear(player);
            planners.get(n).interrupt();
            meals.get(n).stop();
            Work w=workers.remove(n);
            if(w!=null)w.release();
        }
    }
    @EventHandler
    public void death(PlayerDeathEvent event) {
        Player p = event.getEntity();
        for (String name:NAMES) if (p.getName().equals("NPC_"+name)) {
            getConfig().set("logout."+name,null);
            String at = coords(p.getLocation());
            planners.get(name).notes.mark(p,"death","died here");
            getConfig().set("lastDeath."+name,at);
            saveConfig();
            boolean working=current(name).equals("mine") || Crew.ERRANDS.contains(current(name));
            defenses.get(name).reset();
            reflexes.clear(p);
            planners.get(name).interrupt();
            job(name,working?"mine":"stay");
            if(working && !lab && allowance(revivals,name,2)){
                Bukkit.getScheduler().runTaskLater(this,()->{
                    if(Bukkit.getPlayer(owner)!=null && Bukkit.getPlayerExact("NPC_"+name)==null &&
                        "mine".equals(tasks.get(name)))Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"fp spawn "+name);
                },300);
            }
            cancel(name);
            String other = name.equals("Alder") ? "Willow":"Alder";
            say(bot(other)==null ? "Mineions" : other, name+" fell at "+at+". Death location saved.");
        }
    }
    public boolean onCommand(CommandSender s, Command c,String label,String[] a) {
        if (!(s instanceof ConsoleCommandSender || s instanceof RemoteConsoleCommandSender ||
              (s instanceof Player p && owner.equals(p.getUniqueId())))) return true;
        if (a.length==0) return false;
        if(a[0].equalsIgnoreCase("quiet") || a[0].equalsIgnoreCase("chat")){
            crew.quiet(a[0].equalsIgnoreCase("quiet"));
            s.sendMessage(crew.quiet()?"Casual conversation off.":"Casual conversation on.");return true;
        }
        if(a[0].equalsIgnoreCase("sethome") && s instanceof Player player){
            if(player.getWorld().getEnvironment()!=World.Environment.NORMAL||!Work.safe(player.getLocation().getBlock())){
                s.sendMessage("Stand on safe ground in the Overworld.");return true;
            }
            setHome(player.getLocation().getBlock().getLocation());
            s.sendMessage("Companion home set at "+coords(base));return true;
        }
        if(a[0].equalsIgnoreCase("task") && a.length>=3){
            for(String n:NAMES)if(n.equalsIgnoreCase(a[1])){
                String task=a[2].toLowerCase(Locale.ROOT);
                if(!Crew.ERRANDS.contains(task)||bot(n)==null)return false;
                JsonObject order=new JsonObject();
                if(task.equals("share")){
                    if(a.length<4)return false;
                    order.addProperty("item",a[3].toUpperCase(Locale.ROOT));
                    if(a.length>4 && a[4].matches("[0-9]{1,2}"))order.addProperty("count",Integer.parseInt(a[4]));
                }
                cancel(n);
                planners.get(n).interrupt();
                s.sendMessage(crew.begin(n,task,true,order)?n+" is starting "+task+".":"Could not start "+task+".");
                return true;
            }
            return false;
        }
        if(a[0].equalsIgnoreCase("plan")){
            for(String n:NAMES)s.sendMessage(n+" ["+current(n)+"] "+planners.get(n).status());
            return true;
        }
        if(a[0].equalsIgnoreCase("usage")){usage(s,false);return true;}
        if (a[0].equalsIgnoreCase("stop")) {
            NAMES.forEach(this::cancel);
            for(String n:NAMES){
                defenses.get(n).reset();
                if(bot(n)!=null)reflexes.clear(bot(n));
                getConfig().set("holding."+n,true);
                planners.get(n).clear();
            }
            NAMES.forEach(n -> job(n,"stay"));
            s.sendMessage("Both companions holding position.");
            return true;
        }
        if (a[0].equalsIgnoreCase("mine")) {
            NAMES.forEach(this::cancel);
            for(String n:NAMES){
                getConfig().set("holding."+n,false);
                planners.get(n).clear();
            }

            NAMES.forEach(n -> job(n,"mine"));
            s.sendMessage("Starting a new mining shift.");
            return true;
        }
        if (a[0].equalsIgnoreCase("summon")) {
            Player p=Bukkit.getPlayer(owner);
            if (p==null || p.getWorld().getEnvironment()!=World.Environment.NORMAL) {
                s.sendMessage("Owner must be online in the Overworld."); return true;
            }
            spawn(p,s);
            return true;
        }
        for (String n:NAMES) {
            Player p=bot(n);
            if (a[0].equalsIgnoreCase("status")) {
                s.sendMessage(n+" "+(p==null?"offline":coords(p.getLocation())+" hp="+p.getHealth()+
                    " food="+p.getFoodLevel()+" "+tasks.getOrDefault(n,"mine"))+
                    (p==null?"":" "+dashboard(n).get("progress").getAsString())+" last death="+getConfig().getString("lastDeath."+n,"none"));
            } else if (a[0].equalsIgnoreCase(n) && a.length>1) {
                ask(n,String.join(" ",Arrays.copyOfRange(a,1,a.length)),s);
                return true;
            }
        }
        return a[0].equalsIgnoreCase("status");
    }
    private boolean safe(Location l) {
        return Work.safe(l.getBlock());
    }
    private void spawn(Player ownerPlayer,CommandSender s) {
        List<Location> spots=new ArrayList<>();
        for(int r=2;r<=5;r++) for(int x=-r;x<=r;x++) for(int z=-r;z<=r;z++) {
            if(Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            for(int y:new int[]{0,1,-1}) {
                Location l=ownerPlayer.getLocation().getBlock().getLocation().add(x+.5,y,z+.5);
                if(safe(l) && l.getWorld().getNearbyEntities(l,1,2,1).isEmpty()
                   && spots.stream().noneMatch(t->t.distanceSquared(l)<4)) spots.add(l);
            }
        }
        for(String name:NAMES) {
            if(Bukkit.getPlayerExact("NPC_"+name)!=null) continue;
            Location saved=getConfig().getLocation("logout."+name);
            if(saved!=null && saved.getWorld()==ownerPlayer.getWorld()){
                String resume="fp spawn "+name+" minecraft:overworld "+saved.getX()+" "+saved.getY()+" "+saved.getZ();
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),resume);
                continue;
            }
            if(spots.isEmpty()){s.sendMessage("Need clear ground nearby.");break;}
            Location l=spots.remove(0);
            String line="fp spawn "+name+" minecraft:overworld "+l.getX()+" "+l.getY()+" "+l.getZ();
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),line);
            s.sendMessage("Requested "+name+" at "+coords(l));
        }
    }
    private List<Enemy> threats(Player p) {
        return p.getNearbyEntities(18,8,18).stream().filter(Enemy.class::isInstance)
            .map(Enemy.class::cast)
            .filter(e->(Defense.ranged(e) && e instanceof Mob m && p.equals(m.getTarget())) ||
                (Math.abs(e.getLocation().getX()-p.getLocation().getX())<=12 &&
                 Math.abs(e.getLocation().getZ()-p.getLocation().getZ())<=12 &&
                 Math.abs(e.getLocation().getY()-p.getLocation().getY())<=6))
            .filter(e->p.hasLineOfSight(e) || e instanceof Creeper c && (c.getFuseTicks()>0 || c.isIgnited()) && c.getLocation().distanceSquared(p.getLocation())<64)
            .filter(m-> m instanceof Mob mob && mob.getTarget() instanceof Player ||
                (!(m instanceof Enderman || m instanceof PigZombie || m instanceof Piglin) &&
                 m.getLocation().distanceSquared(p.getLocation())<64))
            // A distant melee mob across a ravine must not monopolize the work loop.
            .filter(m-> !(m instanceof Zombie || m instanceof Spider || m instanceof Silverfish)
                || m.getLocation().distanceSquared(p.getLocation())<25)
            .sorted(Comparator.comparingDouble(m->m.getLocation().distanceSquared(p.getLocation())-(m instanceof Creeper?400:0))).toList();
    }
    private void ask(String n,String prompt,CommandSender sender) {
        ask(n,prompt,sender,null);
    }
    private void ask(String n,String prompt,CommandSender sender,Enemy enemy) {
        ask(n,prompt,sender,enemy,false);
    }
    private void ask(String n,String prompt,CommandSender sender,Enemy enemy,boolean social) {
        Player p=bot(n);
        if(sender!=null && waiting.containsKey(n) && waiting.get(n).autonomous())cancel(n);
        if(p==null || waiting.containsKey(n)) {if(sender!=null)sender.sendMessage(n+" is offline or busy.");return;}
        if(prompt.length()>220){sender.sendMessage("Use 220 characters or fewer.");return;}
        var q=new JsonObject();
        q.addProperty("name",n);
        q.addProperty("message",prompt);
        q.addProperty("autonomous",sender==null);
        crew.prompt(q,n,social);
        if(enemy==null){
            q.addProperty("miningRole",n.equals("Willow")?
                "Forager and surface scout. Secure meals for both, then mine exposed iron. Deliver food to a hurt partner.":
                "Lead miner and smith. Supply tools and torches. Check food, wood, spare pick and light before descent.");
            q.addProperty("foodRun",nightPaused(n)?"":meals.get(n).status());
            if(!meals.get(n).obstacle().isEmpty())q.addProperty("lastFoodObstacle",meals.get(n).obstacle());
        }
        if(enemy==null)planners.get(n).prompt(p,q);
        if(base!=null)q.addProperty("home",coords(base));
        if(enemy==null){
            packs.get(n).describe(p,q);
            Progression.observe(p,q);
            homestead.observe(n,p,q);
            if(settlement!=null)settlement.observe(q);
            StationAwareness.observe(this,n,p,q);
            String peer=partner(n);
            if(bot(peer)!=null)Progression.observe(bot(peer),q.getAsJsonObject("team"));
            q.getAsJsonObject("team").add("stations",StationAwareness.stations(this,peer,bot(peer)));
            projects.observe(n,p,q);
            builder.observe(q);
        }
        if(enemy!=null){
            q.addProperty("defense",defenses.get(n).status());
            if(enemy instanceof Creeper c){
                q.addProperty("safeCreeperDuel",defenses.get(n).canHunt(p,c));
                q.addProperty("charged",c.isPowered());
                q.addProperty("ignited",c.isIgnited());
                q.addProperty("fuseTicks",c.getFuseTicks());
            }
            q.addProperty("enemy",enemy.getType().name());
            q.addProperty("enemyId",enemy.getUniqueId().toString());
            q.addProperty("enemyPosition",coords(enemy.getLocation()));
            q.addProperty("enemyHealth",enemy.getHealth());
            q.addProperty("enemyDistance",Math.round(enemy.getLocation().distance(p.getLocation())));
            q.addProperty("teamPlan",tactics.getOrDefault(n,"screen"));
            Player ally=ally(n,p);
            if(ally!=null)q.addProperty("allyHealth",ally.getHealth());
        }
        q.addProperty("dayTick",p.getWorld().getTime());
        JsonObject inventory=new JsonObject(), terrain=new JsonObject();
        for(ItemStack stack:p.getInventory().getStorageContents()) if(stack!=null)
            inventory.addProperty(stack.getType().name(),stack.getAmount()+
                (inventory.has(stack.getType().name())?inventory.get(stack.getType().name()).getAsInt():0));
        q.add("inventory",inventory);
        q.addProperty("offHand",p.getInventory().getItemInOffHand().getType().name());
        q.addProperty("light",p.getLocation().getBlock().getLightLevel());
        if(enemy==null && crafting!=null)crafting.observe(p,n,q);
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)for(int y=-1;y<=3;y++){
            var b=p.getLocation().getBlock().getRelative(x,y,z);
            String type=b.getType().name();
            if(type.equals("STONE") || type.endsWith("_LOG") || type.endsWith("_ORE") ||
                Set.of("WATER","LAVA","LADDER","CRAFTING_TABLE","ENCHANTING_TABLE","SMITHING_TABLE","FIRE","MAGMA_BLOCK").contains(type)){
                if(!terrain.has(type))terrain.addProperty(type,coords(b.getLocation()));
            }
        }
        q.add("nearbySamplesNotNecessarilyReachable",terrain);
        for(String other:NAMES)if(notes.containsKey(other)) q.addProperty(other+"LastReport",notes.get(other));
        if(Bukkit.getPlayer(owner)!=null)q.addProperty("ownerPosition",coords(Bukkit.getPlayer(owner).getLocation()));
        q.addProperty("health",p.getHealth());
        q.addProperty("food",p.getFoodLevel());
        q.addProperty("position",coords(p.getLocation()));
        q.addProperty("armor",Arrays.stream(p.getInventory().getArmorContents()).filter(Objects::nonNull)
            .map(i->i.getType().name()).toList().toString());
        if(workers.containsKey(n)){
            q.addProperty("movement",workers.get(n).capabilities(p));
            if(enemy==null){
                var dry=new TreeMap<String,Object>();
                for(var entry:workers.entrySet())if(!entry.getValue().dryBranches().isEmpty())
                    dry.put(entry.getKey(),entry.getValue().dryBranches());
                if(!dry.isEmpty())q.add("dryIronBranches",new Gson().toJsonTree(dry));
            }
            if(enemy==null)q.add("reachableFaces",new Gson().toJsonTree(workers.get(n).offer(p)));
        }
        describeActivity(n,p,q);
        q.addProperty("job",tasks.getOrDefault(n,"mine"));
        q.addProperty("nearbyThreats",threats(p).size());
        q.addProperty("lastDeath",getConfig().getString("lastDeath."+n,"none"));
        for(String other:NAMES) if(bot(other)!=null) q.addProperty(other,coords(bot(other).getLocation()));
        String id=UUID.randomUUID().toString();
        try {
            Path tmp=queue.resolve(id+".writing");
            Files.writeString(tmp,q.toString());
            Files.move(tmp,queue.resolve(id+".ask"),StandardCopyOption.ATOMIC_MOVE);
            waiting.put(n,new Pending(id,System.currentTimeMillis(),p.getUniqueId(),sender==null,enemy==null?null:enemy.getUniqueId(),social,planners.get(n).revision(),
                Arrays.stream(p.getInventory().getStorageContents()).map(i->i==null?null:i.clone()).toArray(ItemStack[]::new)));
            if(sender!=null)sender.sendMessage(n+" is thinking...");
        } catch(Exception e) {getLogger().warning(e.toString());}
    }
    private void receive(String n,Player p) {
        Pending pend=waiting.get(n);
        if(pend==null) return;
        if(System.currentTimeMillis()-pend.time()>100000 || p==null || !pend.player().equals(p.getUniqueId())) {
            waiting.remove(n);return;
        }
        Path path=queue.resolve(pend.id()+".reply");
        if(!Files.isRegularFile(path)) return;
        waiting.remove(n);
        try {
            var q=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            Files.delete(path);
            String action=q.get("action").getAsString(), message=q.get("say").getAsString();
            if(pend.autonomous()&&!lab&&Bukkit.getPlayer(owner)==null)return;
            Planner planner=planners.get(n);
            Work active=workers.get(n);
            if(pend.autonomous() && pend.enemy()==null){
                if(planner.night.paused()){
                    if(!Set.of("plan","report","recipe").contains(action))return;
                }else if(active!=null && active.recovering())return;
            }
            if(pend.autonomous()&&pend.enemy()==null&&!pend.social()&&pend.revision()!=planner.revision())return;
            if(pend.enemy()==null&&q.has("plan"))crew.plan(n,q.get("plan").getAsString());
            if(action.equals("plan")){
                if(pend.enemy()!=null||pend.social()||contacts.containsKey(n)||
                    !planner.accept(q,pend.autonomous())){
                    if(!pend.autonomous())say(n,"I couldn't start that plan safely.");
                    return;
                }
            }else if(pend.autonomous()&&planner.active()&&pend.enemy()==null&&
                !Set.of("report","rest","reroute","recipe").contains(action))return;
            else if(Crew.ERRANDS.contains(action)){
                if(pend.enemy()!=null || contacts.containsKey(n)){
                    if(!pend.autonomous())say(n,"Let me get clear of this fight first.");
                    return;
                }
                if(!pend.autonomous())planner.interrupt();
                if(!crew.begin(n,action,!pend.autonomous(),q)){
                    if(!pend.autonomous())say(n,"I need a valid task and supplies for that.");
                    return;
                }
                if(action.equals("share"))message=partner(n)+", I'll try to bring you "+
                    q.get("count").getAsInt()+" "+q.get("item").getAsString().toLowerCase(Locale.ROOT).replace('_',' ')+".";
            }else if(action.equals("craft")||action.equals("recipe")){
                if(crafting==null || pend.enemy()!=null || !lab && Bukkit.getPlayer(owner)==null)return;
                if(contacts.containsKey(n) || p.hasActiveItem()){
                    if(!pend.autonomous())say(n,"Busy defending or eating. Try again shortly.");
                    return;
                }
                if(q.has("grid") && !Arrays.equals(pend.slots(),p.getInventory().getStorageContents())){
                    if(!pend.autonomous())say(n,"My pack changed. I need to check the crafting slots again.");
                    reconsider(n);
                    return;
                }
                String status=crafting.request(p,n,q,pend.autonomous());
                if(!pend.autonomous())say(n,status);
                lastState.remove(n);
                return;
            }
            else if(pend.autonomous()){
                if(!lab && Bukkit.getPlayer(owner)==null)return;
                if(pend.enemy()!=null){
                    Enemy current=contacts.get(n);
                    if(current==null || !pend.enemy().equals(current.getUniqueId()))return;
                    if(action.equals("attack") && current.getUniqueId().toString().equals(q.get("entity").getAsString())
                        && canStrike(n,p,current)){
                        String result=MotionActions.attack(p,current.getUniqueId());
                        if(result!=null)getLogger().info("Opus "+n+" strike "+result);
                        return;
                    }
                    if(Set.of("retreat","screen","fight","cover").contains(action)){
                        tactics.put(n,action);
                        Player ally=ally(n,p);
                        if(ally!=null && action.equals("retreat"))tactics.put(partner(n),action);
                        getLogger().info("Opus "+n+" combat "+action);
                    }
                }else {
                if(contacts.containsKey(n))return;
                Work worker=workers.get(n);
                if(worker!=null){
                    worker.decision(action);
                    if(q.has("target"))worker.choose(q.get("target").getAsString());
                }
                getLogger().info("Opus "+n+" chose "+action);
                }
            }else if(Set.of("stay","guard","follow","gather","mine").contains(action)){
                getConfig().set("holding."+n,action.equals("stay"));
                planner.clear();job(n,action);
            }
            if(message.isBlank() || message.length()>150 || pend.autonomous() &&
               (message.equals(notes.get(n)) || crew.quiet()&&pend.enemy()==null))return;
            // Local combat alerts already cover immediate danger.
            if(pend.autonomous() && (pend.enemy()!=null || !pend.social()&&!crew.report()))return;
            if(pend.enemy()==null)crew.spoken(n,message,pend.social());
            notes.put(n,message);
            if(message.length()<=150) say(n,message);
        } catch(Exception e){getLogger().warning(e.toString());}
    }
    private final Map<String,Enemy> contacts=new HashMap<>();
    private final Map<String,String> tactics=new HashMap<>(), reported=new HashMap<>();
    private final Map<String,Long> battleTurn=new HashMap<>();
    private final Map<String,Deque<Long>> battleCalls=new HashMap<>();
    String partner(String n){return n.equals("Alder")?"Willow":"Alder";}
    private Player ally(String n,Player p){
        Player a=bot(partner(n));
        return a!=null && a.getWorld()==p.getWorld() && a.getLocation().distanceSquared(p.getLocation())<18*18?a:null;
    }
    private void observe(){
        contacts.clear();
        for(String n:NAMES){
            Player p=bot(n);
            if(p==null)continue;
            var seen=threats(p);
            if(!seen.isEmpty())contacts.put(n,seen.get(0));
        }
        for(String n:NAMES){
            Player p=bot(n);
            if(p==null)continue;
            Enemy shared=contacts.get(partner(n));
            if(ally(n,p)!=null && shared!=null && shared.getLocation().distanceSquared(p.getLocation())<81 &&
                    (!contacts.containsKey(n) || shared instanceof Creeper && !(contacts.get(n) instanceof Creeper)))
                contacts.put(n,shared);
            if(!(contacts.get(n) instanceof Creeper))defenses.get(n).endEscape();
            if(!contacts.containsKey(n)){tactics.remove(n);reported.remove(n);}
        }
    }
    private boolean canStrike(String n,Player p,Enemy e){
        Player ally=ally(n,p);
        return !current(n).equals("stay") && !(e instanceof Creeper) && p.getHealth()>=14 && p.getFoodLevel()>12
            && (ally==null || ally.getHealth()>10) && (!p.hasActiveItem() || p.getActiveItem().getType()==Material.SHIELD)
            && !"cover".equals(tactics.get(n)) && !"retreat".equals(tactics.get(n)) && !"retreat".equals(tactics.get(partner(n)))
            && threats(p).stream().noneMatch(t->t instanceof Creeper);
    }
    private void battle(String n,Player p,Enemy e){
        long now=System.currentTimeMillis();
        Player a=ally(n,p);
        Location here=p.getLocation(), there=e.getLocation();
        double distance=here.distance(there);
        boolean blast=e instanceof Creeper;
        boolean hurt=p.getHealth()<=10 || a!=null && a.getHealth()<=10;
        boolean hunt=blast && !hurt && !current(n).equals("stay") &&
            !Set.of("cover","retreat","screen").contains(tactics.getOrDefault(n,"")) &&
            !(a!=null && "retreat".equals(tactics.get(partner(n)))) && defenses.get(n).canHunt(p,(Creeper)e);
        boolean flee="stay".equals(tasks.get(n)) || blast && !hunt || hurt || "cover".equals(tactics.get(n)) || "retreat".equals(tactics.get(n)) ||
            "retreat".equals(tactics.get(partner(n))) && a!=null;
        String state=e.getUniqueId()+":"+hurt+":"+(distance<3);
        if(!state.equals(reported.get(n)) && now>=battleTurn.getOrDefault(n,0L)
            && (lab || Bukkit.getPlayer(owner)!=null)
            && !"stay".equals(tasks.get(n))){
            Pending old=waiting.get(n);
            if(old==null || old.autonomous() && old.enemy()==null){
                if(allowance(battleCalls,n,8)){
                cancel(n);
                battleTurn.put(n,now+3500);
                reported.put(n,state);
                ask(n,"",null,e);
                }
            }
        }
        if(now-alerts.getOrDefault(n,0L)>60000){
            alerts.put(n,now);
            say(n,(a==null?"":partner(n)+", ")+e.getType()+" at "+coords(there)+
                (flee?". Fall back!":hunt?". Give me room to strike and back off.":". Stay together!"));
        }
        if(e instanceof Creeper creeper && defenses.get(n).escape(p,creeper,workers.computeIfAbsent(n,k->new Work(this,k)),hunt))return;
        if(!current(n).equals("stay") && defenses.get(n).defend(p,e,
                workers.computeIfAbsent(n,k->new Work(this,k)),tactics.getOrDefault(n,"")))return;
        boolean pressing=e instanceof Mob mob && (p.equals(mob.getTarget()) || a!=null && a.equals(mob.getTarget()));
        boolean strike=!blast && pressing && distance<2.8 && p.hasLineOfSight(e) && p.getAttackCooldown()>.92;
        Equipment.fight(p,e,strike);
        if(strike && p.getAttackCooldown()>.92){
            Vector look=there.toVector().subtract(here.toVector());
            if(look.lengthSquared()>.01)p.setRotation(here.setDirection(look).getYaw(),0);
            p.swingMainHand();p.attack(e);
        }
        if(flee || distance<2 || (a==null && distance<7 && !"fight".equals(tactics.get(n)))){
            Work worker=workers.get(n);
            if(worker!=null && distance<11 && worker.evade(p,there))return;
            Vector away=here.toVector().subtract(there.toVector()).setY(0);
            if(away.lengthSquared()<.01)away.setX(1);
            away.normalize();
            if(a!=null){
                Vector toward=a.getLocation().toVector().subtract(here.toVector()).setY(0);
                if(toward.lengthSquared()>9)away.add(toward.normalize().multiply(.45));
            }
            if(distance<11)walk(p,here.clone().add(away),0);
            else if(a!=null)walk(p,a.getLocation(),3);
        }else if(pressing && distance>2.5 && (a!=null || "fight".equals(tactics.get(n)))){
            walk(p,there,2.4);
        }else if(a!=null && here.distanceSquared(a.getLocation())>16){
            walk(p,a.getLocation(),3);
        }
    }
    private long lastUsage;
    private void usage(CommandSender s,boolean warn){
        Path path=queue.resolve("usage.txt");
        if(!Files.isRegularFile(path))return;
        try {
            String summary=Files.readString(path).trim();
            if(!warn || summary.startsWith("High activity")){
                s.sendMessage(summary);
                if(warn)lastUsage=System.currentTimeMillis()+900000;
            }
        } catch(Exception e){getLogger().warning(e.toString());}
    }
    private void pulse() {
        Player human=Bukkit.getPlayer(owner);
        if(human!=null && System.currentTimeMillis()>lastUsage){
            lastUsage=System.currentTimeMillis()+15000;
            usage(human,true);
        }
        if(!lab && human==null){
            if(Bukkit.getCurrentTick()%20<5)park();
            return;
        }
        observe();
        for(String n:NAMES) {
            Player p=bot(n);
            receive(n,p);
            if((lab||human!=null) && crew.due(n)){
                if(p==null || current(n).equals("stay"))crew.skip(n);
                else if(!waiting.containsKey(n)&&!contacts.containsKey(n)){
                    if(allowance(turns,n,16)){
                        nextTurn.put(n,System.currentTimeMillis()+5000);
                        ask(n,"",null,null,true);
                    }else crew.skip(n);
                }
            }
            if(p!=null) {
                planners.get(n).notes.paths.track(p);
                // Include manual movement, defense and errands on a mining trip.
                Work trip=suspended.getOrDefault(n,workers.get(n));
                if(trip!=null && p.isOnGround())trip.breadcrumb(p.getLocation().getBlock());
                if(Bukkit.getCurrentTick()%20<5)planners.get(n).notes.sample(p);
                if (!p.isSleepingIgnored()) p.setSleepingIgnored(true);
                act(n,p);
            }
        }
    }
    private void walk(Player p,Location to,double stop) {
        Location here=p.getLocation();
        if(here.getWorld()!=to.getWorld() || here.distanceSquared(to)>24*24) return;
        Vector d=to.toVector().subtract(here.toVector()).setY(0);
        if(d.lengthSquared()<=stop*stop || !p.isOnGround()) return;
        d.normalize();
        for(double turn:new double[]{0,.55,-.55,1.15,-1.15,1.52,-1.52}) {
            Vector step=d.clone().rotateAroundY(turn);
            if(!Work.safe(here.clone().add(step.clone().multiply(.5)).getBlock()) ||
               !safe(here.clone().add(step.clone().multiply(1.15)))) continue;
            p.setRotation(here.setDirection(step).getYaw(),0);
            p.setVelocity(step.multiply(.34));
            return;
        }
    }
    private final Map<String,Long> foodScan=new HashMap<>();
    private final Map<String,org.bukkit.block.Block> fruit=new HashMap<>();
    private boolean forage(String n,Player p,Work w){
        if(p.getFoodLevel()>=18 && !(current(n).equals("mine") && planners.get(n).mining() && w.packFood(p)))return false;
        var inv=p.getInventory();
        Player friend=ally(n,p);
        if(friend!=null && friend.getLocation().distanceSquared(p.getLocation())<=9 && p.hasLineOfSight(friend)){
            for(ItemStack stack:friend.getInventory().getStorageContents()){
                if(stack!=null && stack.getAmount()>1 && FOOD.contains(stack.getType().name()) && inv.firstEmpty()>=0){
                    ItemStack gift=stack.clone();gift.setAmount(1);
                    if(inv.addItem(gift).isEmpty()){stack.setAmount(stack.getAmount()-1);return true;}
                }
            }
        }
        var drop=p.getNearbyEntities(9,4,9).stream().filter(Item.class::isInstance).map(Item.class::cast)
            .filter(i->i.getOwner()==null && FOOD.contains(i.getItemStack().getType().name()))
            .min(Comparator.comparingDouble(i->i.getLocation().distanceSquared(p.getLocation())));
        if(drop.isPresent() && inv.firstEmpty()>=0 && w.approach(p,drop.get().getLocation().getBlock(),.8))return true;
        long now=System.currentTimeMillis();
        if(!fruit.containsKey(n) && now>foodScan.getOrDefault(n,0L)){
            foodScan.put(n,now+6000);
            var feet=p.getLocation().getBlock();
            scan: for(int r=1;r<=10;r++) for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
                if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
                for(int y=-3;y<=3;y++){
                    var b=feet.getRelative(x,y,z);
                    if(b.getType()==Material.SWEET_BERRY_BUSH && !camp(b) && !placed(b) &&
                       b.getBlockData() instanceof org.bukkit.block.data.Ageable age && age.getAge()==age.getMaximumAge()){
                        fruit.put(n,b);break scan;
                    }
                }
            }
        }
        var b=fruit.get(n);
        if(b==null)return false;
        if(p.getWorld()!=b.getWorld() || b.getType()!=Material.SWEET_BERRY_BUSH){fruit.remove(n);return false;}
        if(p.getLocation().distanceSquared(b.getLocation().add(.5,0,.5))>9){
            if(w.approach(p,b,2.8))return true;
            fruit.remove(n);return false;
        }
        fruit.remove(n);
        var age=(org.bukkit.block.data.Ageable)b.getBlockData();
        if(age.getAge()!=age.getMaximumAge()||inv.firstEmpty()<0||!p.hasLineOfSight(b.getLocation().add(.5,.6,.5)))return false;
        age.setAge(1);b.setBlockData(age);p.swingMainHand();
        inv.addItem(new ItemStack(Material.SWEET_BERRIES,2));
        return true;
    }
    private boolean expedition(String n,Player p,Work w,Planner plan){
        if(!plan.currentAction().equals("mine") || plan.manual() || w.recovering() ||
            !w.ready(p) || getConfig().getBoolean("lab-mission"))return false;
        var stage=w.stage(p);
        var meal=meals.get(n);
        if(stage==Expedition.Stage.FOOD && forage(n,p,w))return true;
        String peer=partner(n);
        Player friend=bot(peer);
        Work partnerWork=workers.get(peer);
        if(friend!=null && friend.getWorld()==p.getWorld() && !friend.isDead() &&
            current(peer).equals("mine") && partnerWork!=null && !partnerWork.recovering() &&
            planners.get(peer).currentAction().equals("mine") && !planners.get(peer).manual() &&
            !meal.onTask() && Meals.RAW.stream().noneMatch(t->p.getInventory().contains(t)) &&
            Expedition.follows(n.equals("Willow"),stage,partnerWork.stage(friend),
                p.getLocation().distanceSquared(friend.getLocation())) && w.followMiner(p,friend))return true;
        if(stage==Expedition.Stage.SCOUT)return false;
        if(stage==Expedition.Stage.FOOD){
            if(meal.tick(p,w,true))return true;
            if(!Meals.outdoors(p.getLocation().getBlock())){
                if(!w.toDaylight(p))w.blockedMining(p);
            }
            return true;
        }
        // Finish an available meal even when a lost tool sends us back to TOOLS.
        if(meal.tick(p,w,false))return true;
        plan.tick(p,w);
        return true;
    }
    private final Map<String,Integer> nextRelief=new HashMap<>();
    private boolean relief(String n,Player p){
        int tick=Bukkit.getCurrentTick();
        if(tick<nextRelief.getOrDefault(n,0) || p.getHealth()<14 || p.getFoodLevel()<18)return false;
        String partner=partner(n);
        Player other=bot(partner);
        if(other==null || other.getWorld()!=p.getWorld() || !current(partner).equals("mine") ||
            other.getInventory().firstEmpty()<0 || p.getLocation().distanceSquared(other.getLocation())>48*48)return false;
        // A nearby partner also needs a packed meal before descending.
        boolean urgent=other.getFoodLevel()<18;
        boolean hungry=!Meals.fed(other) && (urgent || p.getLocation().distanceSquared(other.getLocation())<=64 &&
            planners.get(partner).currentAction().equals("mine") && other.getInventory().contains(Material.STONE_PICKAXE));
        for(ItemStack s:p.getInventory().getStorageContents()){
            if(s==null || s.hasItemMeta())continue;
            Material type=s.getType();
            int count=0;
            if(hungry && FOOD.contains(type.name()) && (s.getAmount()>1 || urgent && other.getHealth()<14))count=1;
            else if(!hungry && p.getLocation().distanceSquared(other.getLocation())<=64 &&
                    !other.getInventory().contains(type)){
                if(type==Material.TORCH && s.getAmount()>=12)count=4;
                if(type==Material.STICK && s.getAmount()>=8)count=4;
                if(type==Material.COAL && s.getAmount()>=6)count=2;
            }
            if(count==0)continue;
            var request=new JsonObject();
            request.addProperty("item",type.name());request.addProperty("count",count);
            nextRelief.put(n,tick+1200);
            return beginStep(n,"share",request);
        }
        return false;
    }
    private int nextStoneGift,waitUntil;
    private String stoneDonor;
    // Reserve the donor's own furnace and tools. Only pause an idle mining
    // partner for a bounded rendezvous, never a directed task or emergency.
    private boolean starterStone(String n,Player p){
        int tick=Bukkit.getCurrentTick();
        String partner=partner(n);
        if(stoneDonor!=null && (!current(stoneDonor).equals("share") || tick>=waitUntil))stoneDonor=null;
        if(stoneDonor!=null)return partner.equals(stoneDonor) && p.isOnGround() && !p.isInWater() && p.getFireTicks()==0;
        if(tick<nextStoneGift || tick%20>=5 || !current(partner).equals("mine") ||
            planners.get(partner).active() || planners.get(partner).manual())return false;
        Work recipient=workers.get(partner);
        Player other=bot(partner);
        if(recipient==null || !recipient.shortOnStone() || other==null || p.getWorld()!=other.getWorld() ||
            p.getLocation().distanceSquared(other.getLocation())>32*32 ||
            !p.getInventory().contains(Material.COBBLESTONE,32) ||
            other.getInventory().contains(Material.COBBLESTONE,8))return false;
        var order=new JsonObject();
        order.addProperty("item","COBBLESTONE");order.addProperty("count",16);
        if(!beginStep(n,"share",order))return false;
        stoneDonor=n;waitUntil=tick+600;nextStoneGift=tick+2400;
        return true;
    }
    private void act(String n,Player p) {
        Enemy danger=contacts.get(n);
        String job=tasks.getOrDefault(n,"mine");
        if(!(danger instanceof Creeper) && reflexes.guarding(p))return;
        if(danger==null)Equipment.lower(p);
        if(!p.hasActiveItem())Equipment.wear(p);
        if(danger!=null){
            if(job.equals("mine") && !Defense.ranged(danger) && planners.get(n).targeting(danger.getUniqueId()) && canStrike(n,p,danger)){
                planners.get(n).tick(p,workers.computeIfAbsent(n,k->new Work(this,k)));
                return;
            }
            battle(n,p,danger);
            // Fighting can cancel item use. Never restart a meal on the same combat tick.
            return;
        }
        if(p.hasActiveItem()) return;
        if(planners.get(n).wantsFood() && current(n).equals("mine") && Meals.fed(p))
            planners.get(n).provisioned();
        if(p.getFoodLevel()<20){
            int meal=Meals.rations(p).meal();
            if(meal>=0){
                equip(p,meal);
                p.startUsingItem(EquipmentSlot.HAND);
                return;
            }
        }
        Player leader=Bukkit.getPlayer(owner);
        if(defenses.get(n).recovering(p))return;
        if(!lab && leader==null)return;
        if(!job.equals("stay") && reflexes.collect(p))return;
        // Housekeeping runs locally even if the model is busy or unavailable.
        if(job.equals("mine") || Crew.ERRANDS.contains(job))
            packs.get(n).tick(this,n,p,job.equals("mine") && planners.get(n).canUnload());
        if(Crew.ERRANDS.contains(job)){
            Work w=workers.computeIfAbsent(n,k->new Work(this,k));
            if(planners.get(n).night.tick(p,w,job)){think(n,p);return;}
            if(forage(n,p,w)||meals.get(n).tick(p,w,false))return;
            if(p.getHealth()<10 || p.getFoodLevel()<=10){
                finish(n,"I need to recover before I can finish "+job+".");return;
            }
            if(planners.get(n).stalledErrand(p,w)){
                finish(n,"No progress on "+job+". I'll try a different approach.");return;
            }
            if(crew.tick(n,p,w))return;
            if(job.equals("woodlot")||job.equals("farm")||job.equals("store")||job.equals("home"))homestead.tick(n,p,w,job);
            else projects.tick(n,p,w,job);
            long now=System.currentTimeMillis();
            if(current(n).equals(job) && now>=nextErrandDecision.getOrDefault(n,0L)){
                nextErrandDecision.put(n,now+25000);
                think(n,p);
            }
            return;
        }
        if(job.equals("mine")){
            Work w=workers.computeIfAbsent(n,k->new Work(this,k));
            Planner planner=planners.get(n);
            if(planner.night.tick(p,w,planner.currentAction())){
                think(n,p);
                return;
            }
            if(!getConfig().getBoolean("lab-mission") && !planner.manual() && planner.mining() &&
                w.ready(p) && !w.recovering() && relief(n,p))return;
            if(!getConfig().getBoolean("lab-mission") && !planner.active() && !planner.manual() && !w.recovering() &&
                p.getHealth()>=14 && p.getFoodLevel()>12 && starterStone(n,p))return;
            if(expedition(n,p,w,planner))return;
            if(!planner.active() && !planner.manual() && !planner.wantsFood() && !w.recovering() &&
                w.ready(p) && homestead.starter.due(n,p) &&
                crew.begin(n,n.equals("Alder")?"woodlot":"farm",false,new JsonObject()))return;
            if(planner.manual() || NightShift.outside(p) && NightShift.local(planner.currentAction()) ||
                    !forage(n,p,w) && !meals.get(n).tick(p,w,planner.wantsFood() || planner.mining() && w.packFood(p)))
                planner.tick(p,w);
            think(n,p);
        }
        if(job.equals("follow") && leader!=null) walk(p,leader.getLocation(),2.3);
        if(job.equals("gather")) p.getNearbyEntities(8,3,8).stream()
            .filter(Item.class::isInstance).map(Item.class::cast)
            .filter(i->i.getOwner()==null && (FOOD.contains(i.getItemStack().getType().name()) ||
                 i.getItemStack().getType().name().endsWith("_LOG")))
            .min(Comparator.comparingDouble(i->i.getLocation().distanceSquared(p.getLocation())))
            .ifPresent(i->walk(p,i.getLocation(),.6));
    }
}
