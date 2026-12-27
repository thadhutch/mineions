package lab;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.command.*;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import net.minecraft.world.InteractionHand;

public final class Gather extends JavaPlugin {
    final Gson json = new GsonBuilder().setPrettyPrinting().create();
    final List<Worker> crew = new ArrayList<>();
    World world;
    int tick;
    boolean running;
    record Row(int x, Material item, int goal, int length, List<Cow> cows) {}
    Block tile(int x,int y,int z){return world.getBlockAt(x,y,z);}
    void put(int x,int y,int z,Material m){tile(x,y,z).setType(m,false);}
    void write(String name,String text){
        try { Files.writeString(getDataFolder().toPath().resolve(name),text); }
        catch(Exception e){throw new RuntimeException(e);}
    }
    static Material source(Material item){
        return switch(item){
            case COBBLESTONE -> Material.STONE;
            case RAW_IRON -> Material.IRON_ORE;
            case RAW_COPPER -> Material.COPPER_ORE;
            case COAL -> Material.COAL_ORE;
            case STRING -> Material.COBWEB;
            case CLAY_BALL -> Material.CLAY;
            case WHEAT_SEEDS -> Material.WHEAT;
            case WATER_BUCKET -> Material.WATER;
            default -> item;
        };
    }
    static Material tool(Material item){
        if(item.name().endsWith("_LOG"))return Material.DIAMOND_AXE;
        if(item.name().endsWith("_LEAVES") || item.name().endsWith("_WOOL"))return Material.SHEARS;
        return switch(item){
            case FERN, SHORT_GRASS -> Material.SHEARS;
            case WATER_BUCKET -> Material.BUCKET;
            case STRING, LEATHER -> Material.DIAMOND_SWORD;
            case CLAY_BALL,SAND -> Material.DIAMOND_SHOVEL;
            default -> Material.DIAMOND_PICKAXE;
        };
    }
    class Worker {
        final String name;
        final List<Row> rows=new ArrayList<>();
        final Map<Material,Integer> bank=new TreeMap<>();
        Player player;
        int index,node,waitUntil,broken,kills,finished,swings;
        boolean returning;
        double progress;
        Worker(String name,int sign,JsonObject jobs){
            this.name=name;
            for(var entry:jobs.entrySet()){
                Material item=Material.matchMaterial(entry.getKey());
                int goal=entry.getValue().getAsInt();
                int supply=item==Material.WATER_BUCKET?1:item==Material.LEATHER?goal*2:goal+goal/10+3;
                int limit=item==Material.LEATHER?16:48;
                for(;supply>0;supply-=limit){
                    int x=sign*(5+rows.size()*2);
                    if(Math.abs(x)>125)throw new IllegalArgumentException("fixture too wide");
                    Row row=new Row(x,item,goal,Math.min(supply,limit),new ArrayList<>());
                    rows.add(row);
                    put(x,180,-1,Material.BARREL);
                    for(int i=0;i<row.length;i++){
                        int z=2+i*(item==Material.LEATHER?3:1);
                        if(item==Material.LEATHER){
                            row.cows.add(world.spawn(new Location(world,x+.5,180,z+.5),Cow.class,c->{
                                c.setAdult();c.setAI(false);c.setPersistent(true);
                            }));
                        } else if(item==Material.WATER_BUCKET)put(x,179,z,Material.WATER);
                        else {
                            if(item==Material.SUGAR_CANE){
                                put(x,179,z,Material.DIRT);put(x+sign,178,z,Material.STONE);put(x+sign,179,z,Material.WATER);
                            }
                            if(item==Material.WHEAT_SEEDS)put(x,179,z,Material.FARMLAND);
                            put(x,180,z,source(item));
                        }
                    }
                }
            }
        }
        void start(){
            player=Objects.requireNonNull(Bukkit.getPlayerExact("NPC_"+name));
            var inv=player.getInventory();
            if(!inv.isEmpty())throw new IllegalStateException("expected empty inventory");
            for(Material m:List.of(Material.DIAMOND_AXE,Material.DIAMOND_PICKAXE,Material.DIAMOND_SHOVEL,
                Material.DIAMOND_SWORD,Material.SHEARS,Material.SHEARS,Material.SHEARS,Material.BUCKET))
                inv.addItem(new ItemStack(m));
        }
        boolean walk(double x,double z){
            Location l=player.getLocation();
            var v=new Vector(x-l.getX(),0,z-l.getZ());
            double dist=v.length();
            if(dist>.09){
                player.setVelocity(v.normalize().multiply(Math.min(dist,.20)).setY(player.getVelocity().getY()));
                return false;
            }
            player.setVelocity(new Vector(0,player.getVelocity().getY(),0));
            return player.isOnGround();
        }
        void look(Vector target){
            Location eye=player.getEyeLocation();
            Vector v=target.clone().subtract(eye.toVector());
            if(v.length()>4.49)throw new IllegalStateException("reach");
            eye.setDirection(v);
            player.setRotation(eye.getYaw(),eye.getPitch());
        }
        void unload(Row r){
            Block block=tile(r.x,180,-1);
            look(block.getLocation().add(.5,.5,.5).toVector());
            var store=((Barrel)block.getState()).getInventory();
            var inv=player.getInventory();
            for(int slot=0;slot<36;slot++){
                ItemStack stack=inv.getItem(slot);
                if(stack==null || stack.getType()!=r.item && stack.getType()!=Material.BEEF)continue;
                int count=stack.getAmount();
                if(!store.addItem(stack.clone()).isEmpty())throw new IllegalStateException("full");
                inv.clear(slot);
                bank.merge(stack.getType(),count,Integer::sum);
            }
            getLogger().info(tick+" "+name+" "+index+" "+r.item+" "+bank.get(r.item)+"/"+r.goal);
            index++; node=0; returning=false;
            while(index<rows.size() && rows.get(index).item==r.item && bank.getOrDefault(r.item,0)>=r.goal)index++;
        }
        void step(){
            if(finished!=0)return;
            if(player.getGameMode()!=GameMode.SURVIVAL || player.isOp() || player.isDead() || player.getY()<179)
                throw new IllegalStateException("invalid actor "+name+" "+player.getLocation());
            if(index==rows.size()){finished=tick;return;}
            if(tick<waitUntil)return;
            Row r=rows.get(index);
            if(returning){
                if(walk(r.x+.5,.5))unload(r);
                return;
            }
            if(node==0 && Math.abs(player.getX()-r.x-.5)>.09){walk(r.x+.5,.5);return;}
            var inv=player.getInventory();
            boolean cow=r.item==Material.LEATHER,water=r.item==Material.WATER_BUCKET;
            int z=2+node*(cow?3:1);
            if(node==r.length || inv.contains(r.item,r.goal-bank.getOrDefault(r.item,0))){
                if(node==0 || water || walk(r.x+.5,z-(cow?3:1)+.5)){
                    returning=true;waitUntil=tick+20;
                }
                return;
            }
            if(!walk(r.x+.5,z-.5))return;
            int slot=inv.first(tool(r.item));
            if(slot<0 || slot>8)throw new IllegalStateException("missing tool "+r.item);
            inv.setHeldItemSlot(slot);
            if(cow){
                Cow target=r.cows.get(node);
                look(target.getEyeLocation().toVector());
                if(!player.hasLineOfSight(target))throw new IllegalStateException("sight");
                player.attack(target);swings++;waitUntil=tick+15;
                if(!target.isDead())return;
                kills++;
            }else if(water){
                look(new Vector(r.x+.5,179.9,z+.5));
                var n=((CraftPlayer)player).getHandle();
                n.gameMode.useItem(n,n.level(),n.getMainHandItem(),InteractionHand.MAIN_HAND);
                if(!inv.contains(Material.WATER_BUCKET))throw new IllegalStateException("bucket");
            }else{
                Block b=tile(r.x,180,z);
                if(b.getType()!=source(r.item))throw new IllegalStateException("unexpected "+b);
                var shape=b.getBoundingBox();
                look(shape.getVolume()>0?shape.getCenter():b.getLocation().add(.5,.25,.5).toVector());
                if(!b.equals(player.getTargetBlockExact(4)))throw new IllegalStateException("aim "+b);
                progress+=b.getBreakSpeed(player);
                if(progress<1)return;
                if(!player.breakBlock(b))throw new IllegalStateException("break "+b);
                broken++;progress=0;
            }
            node++;
        }
        Object report(){
            return Map.of("name",name,"ticks",finished,"blocks",broken,"cows",kills,"attacks",swings,"bank",bank);
        }
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(sender instanceof Player || args.length!=1)return false;
        try{
            if(args[0].equals("prepare") && crew.isEmpty()){
                world=Bukkit.getWorlds().getFirst();
                var jobs=JsonParser.parseString(Files.readString(getDataFolder().toPath().resolve("plan.json")))
                    .getAsJsonObject().getAsJsonObject("jobs");
                for(int x=-127;x<=127;x++)for(int z=-2;z<53;z++)put(x,179,z,Material.GRASS_BLOCK);
                crew.add(new Worker("Alder",-1,jobs.getAsJsonObject("Alder")));
                crew.add(new Worker("Willow",1,jobs.getAsJsonObject("Willow")));
            }else if(args[0].equals("start") && crew.size()==2 && !running){
                running=true;
                crew.forEach(Worker::start);
                Bukkit.getScheduler().runTaskTimer(this,task->{
                    try{
                        tick++;
                        crew.forEach(Worker::step);
                        if(tick%1000==0)for(var w:crew)getLogger().info(tick+" "+w.name+" "+w.index+" "+w.node+" "+w.player.getLocation());
                        if(tick>95000)throw new IllegalStateException("timeout");
                        if(crew.stream().allMatch(w->w.finished!=0)){
                            write("result.json",json.toJson(crew.stream().map(Worker::report).toList()));
                            task.cancel();
                        }
                    }catch(Exception e){task.cancel();fail(e);}
                },1,1);
            }
        }catch(Exception e){fail(e);}
        return true;
    }
    void fail(Exception e){e.printStackTrace();write("error",tick+" "+e);}
}
