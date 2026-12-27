package world.mineions;

import java.util.*;
import java.nio.file.*;
import com.google.gson.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import static org.bukkit.Material.*;

/** Only compiled into a disposable world. Select an initial camp, then run real crew errands. */
final class FarmTrial {
    final Mineions plugin;
    final boolean bare;
    final World world=Bukkit.getWorlds().getFirst();
    final List<String> names=List.of("Alder","Willow");
    final Map<String,Integer> attempts=new TreeMap<>();
    Block start;
    int tick;
    String stopReason="budget";
    // Sample at ten seconds of game time. Slow work and night shelter are valid outcomes.
    private void sample(String name){
        var p=plugin.bot(name);
        var row=plugin.dashboard(name);
        row.addProperty("tick",tick);
        row.addProperty("worldTime",world.getTime());
        row.addProperty("name",name);
        row.addProperty("position",plugin.coords(p.getLocation()));
        row.addProperty("health",p.getHealth());
        row.addProperty("food",p.getFoodLevel());
        row.add("pack",new Gson().toJsonTree(SettlementMission.contents(p.getInventory())));
        try{
            Files.writeString(plugin.getDataFolder().toPath().resolve("trace.jsonl"),row+"\n",
                StandardOpenOption.CREATE,StandardOpenOption.APPEND);
        }catch(java.io.IOException error){throw new IllegalStateException(error);}
    }
    boolean opus(){return plugin.getConfig().getBoolean("trial-opus");}
    final Map<String,Integer> milestones=new TreeMap<>();
    final Map<String,String> lastJob=new TreeMap<>();
    final Map<String,Integer> shifts=new TreeMap<>();
    FarmTrial(Mineions plugin){this.plugin=plugin;bare=plugin.getConfig().getBoolean("trial-bare");}
    void command(String line){Bukkit.dispatchCommand(Bukkit.getConsoleSender(),line);}
    int cx,cz;
    boolean triedSpawn;
    void begin(){
        if(opus() && !triedSpawn){
            triedSpawn=true;
            cx=world.getSpawnLocation().getBlockX()&~15;
            cz=world.getSpawnLocation().getBlockZ()&~15;
        }
        var chunks=new ArrayList<java.util.concurrent.CompletableFuture<Chunk>>();
        for(int x=-4;x<4;x++)for(int z=-4;z<4;z++)chunks.add(world.getChunkAtAsync(x+(cx>>4),z+(cz>>4)));
        java.util.concurrent.CompletableFuture.allOf(chunks.toArray(new java.util.concurrent.CompletableFuture[0]))
            .thenRun(()->Bukkit.getScheduler().runTask(plugin,()->{
                for(var c:chunks)c.join().addPluginChunkTicket(plugin);
                choose();
            }));
    }
    void choose(){
        List<Block> water=new ArrayList<>(),trees=new ArrayList<>(),grass=new ArrayList<>(),cane=new ArrayList<>(),land=new ArrayList<>();
        for(int x=-60;x<=60;x++)for(int z=-60;z<=60;z++){
            Block b=world.getHighestBlockAt(x+cx,z+cz,HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if(b.getType()==WATER)water.add(b);
            if(Tag.LOGS.isTagged(b.getType()))trees.add(b);
            Block feet=b.getRelative(0,1,0);
            if(feet.getType()==SHORT_GRASS||feet.getType()==TALL_GRASS)grass.add(feet);
            if(feet.getType()==SUGAR_CANE||b.getType()==SUGAR_CANE)cane.add(feet);
            if(Work.treeSoil(b.getType())&&Work.safe(feet)&&feet.getLightFromSky()>=12)land.add(feet);
        }
        int best=-1;
        for(Block b:land){
            if(Math.abs(b.getX()-cx)>46||Math.abs(b.getZ()-cz)>46)continue;
            int score=near(b,water,9,4)*30+near(b,trees,16,4)*20+near(b,grass,13,100)*2+near(b,cane,12,1)*75;
            if(opus())score=10000-(int)b.getLocation().distanceSquared(world.getSpawnLocation());
            if(score>best){best=score;start=b;}
        }
        if(start==null && !triedSpawn){
            triedSpawn=true;
            var spawn=world.getSpawnLocation();
            cx=spawn.getBlockX()&~15;cz=spawn.getBlockZ()&~15;
            plugin.getLogger().info("No camp at origin. Trying world spawn "+cx+" "+cz);
            begin();return;
        }
        if(start==null)throw new IllegalStateException("No spawn site");
        plugin.setHome(start.getLocation());
        plugin.getLogger().info("Trial site "+start.getLocation()+" water="+near(start,water,14,500)+" trees="+near(start,trees,16,500)+" grass="+near(start,grass,14,500)+" cane="+near(start,cane,14,500));
        Block other=land.stream().filter(b->!b.equals(start)).min(Comparator.comparingDouble(b->b.getLocation().distanceSquared(start.getLocation()))).orElseThrow();
        for(String name:names){
            Block at=name.equals("Willow")?start:other;
            command("fp spawn "+name+" minecraft:overworld "+(at.getX()+.5)+" "+at.getY()+" "+(at.getZ()+.5));
        }
        Bukkit.getScheduler().runTaskTimer(plugin,task->{
            if(names.stream().anyMatch(n->plugin.bot(n)==null))return;
            if(tick==0){
                command("mineions stop");
                for(String n:names){
                    var p=plugin.bot(n);var bag=p.getInventory();
                    if(!bag.isEmpty())throw new IllegalStateException("unexpected equipment");
                    if(bare){
                        if(opus() && (world.getDifficulty()!=Difficulty.NORMAL || p.getGameMode()!=GameMode.SURVIVAL))
                            throw new IllegalStateException("Expected normal survival");
                        continue;
                    }
                    bag.setHelmet(new ItemStack(IRON_HELMET));bag.setChestplate(new ItemStack(IRON_CHESTPLATE));
                    bag.setLeggings(new ItemStack(IRON_LEGGINGS));bag.setBoots(new ItemStack(IRON_BOOTS));
                    if(!Progression.armored(p))throw new IllegalStateException("armor");
                }
            }
            boolean auto=plugin.getConfig().getBoolean("trial-auto");
            if(tick==0&&auto)command("mineions mine");
            for(String n:names){
                String job=plugin.current(n);
                if(bare && tick%20==0){
                    var p=plugin.bot(n);
                    var bag=new Progression(p);
                    if(opus() && tick%200==0)sample(n);
                    if(bag.workingPicks()>0)milestones.putIfAbsent(n+" stone or better",tick);
                    if(bag.plain(RAW_IRON)>0 || bag.plain(IRON_INGOT)>0 || bag.has(SHIELD))
                        milestones.putIfAbsent(n+" iron",tick);
                    if(Progression.armored(p))milestones.putIfAbsent(n+" armored",tick);
                    if(bag.cost(false)==0)milestones.putIfAbsent(n+" iron kit",tick);
                }
                if(!job.equals(lastJob.put(n,job)))shifts.merge(n+" "+job,1,Integer::sum);
            }
            if(tick%1000==0)for(String n:names){
                plugin.getLogger().info(tick+" "+n+" "+plugin.current(n)+" "+plugin.bot(n).getLocation().getBlock().getLocation());
                if(!auto&&plugin.current(n).equals("stay")&&tick<22000&&attempts.getOrDefault(n,0)<12){
                    attempts.merge(n,1,Integer::sum);
                    command("mineions task "+n+(n.equals("Willow")?" farm":" woodlot"));
                }
            }
            tick+=5;
            if(opus() && tick%20==0){
                if(names.stream().allMatch(n->Progression.armored(plugin.bot(n)) && new Progression(plugin.bot(n)).cost(false)==0))
                    stopReason="both equipped";
                if(!stopReason.equals("budget")){task.cancel();report();return;}
            }
            if(tick>=(opus()?plugin.getConfig().getInt("trial-ticks",30000):bare?60000:24000)){task.cancel();report();}
        },50,5);
    }
    static int near(Block b,List<Block> sites,int radius,int max){
        int count=0;
        for(Block s:sites)if(Math.abs(s.getX()-b.getX())<=radius&&Math.abs(s.getZ()-b.getZ())<=radius&&
            Math.abs(s.getY()-b.getY())<=8&&++count>=max)break;
        return count;
    }
    void report(){
        Map<String,Object> data=new TreeMap<>();
        data.put("stopReason",stopReason);data.put("difficulty",world.getDifficulty().name());
        data.put("shifts",shifts);data.put("auto",plugin.getConfig().getBoolean("trial-auto"));
        data.put("milestones",milestones);
        data.put("startingArmor",bare?"none":"iron");
        data.put("site",plugin.coords(start.getLocation()));data.put("ticks",tick);data.put("attempts",attempts);
        for(String n:names){
            var p=plugin.bot(n);
            var stock=new TreeMap<Material,Integer>();
            for(ItemStack item:p.getInventory().getStorageContents())if(item!=null)stock.merge(item.getType(),item.getAmount(),Integer::sum);
            data.put(n,stock);
            data.put(n+"Offhand",p.getInventory().getItemInOffHand().getType().name());
            data.put(n+"Armor",Arrays.stream(p.getInventory().getArmorContents()).map(i->i==null?"AIR":i.getType().name()).toList());
            var q=new JsonObject();plugin.homestead.observe(n,p,q);data.put(n+"View",q);
        }
        var crops=new TreeMap<Material,Integer>();
        for(Object entry:plugin.getConfig().getList("homestead.plots",List.of()))
            if(entry instanceof Location loc)crops.merge(loc.getBlock().getType(),1,Integer::sum);
        data.put("standingCrops",crops);
        var trees=new TreeMap<Material,Integer>();
        for(Object entry:plugin.getConfig().getList("homestead.trees",List.of()))
            if(entry instanceof Location loc)trees.merge(loc.getBlock().getType(),1,Integer::sum);
        data.put("treeSites",trees);
        data.put("seed",world.getSeed());
        command("mineions stop");
        try{Files.writeString(plugin.getDataFolder().toPath().resolve("result.json"),new GsonBuilder().setPrettyPrinting().create().toJson(data));}
        catch(Exception e){throw new RuntimeException(e);}
    }
}
