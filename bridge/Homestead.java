package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import static org.bukkit.Material.*;
import static org.bukkit.block.BlockFace.*;

/** A shared pantry and small, rain-independent wheat plots. All growth and drops are vanilla. */
final class Homestead {
    private static final String STORE="homestead.chest", PLOTS="homestead.plots";
    private final Mineions plugin;
    private final NamespacedKey key;
    private final Set<Location> plots=new LinkedHashSet<>();
    private final Map<String,Block> targets=new HashMap<>();
    private final Map<String,Long> collectUntil=new HashMap<>();

    Homestead(Mineions plugin){
        this.plugin=plugin;
        key=new NamespacedKey(plugin,"pantry");
        for(Object entry:plugin.getConfig().getList(PLOTS,List.of()))
            if(entry instanceof Location l && l.isWorldLoaded())plots.add(l);
    }
    private static String pos(Location l){ return l.getBlockX()+" "+l.getBlockY()+" "+l.getBlockZ(); }
    private static boolean loaded(Location l){
        return l!=null && l.isWorldLoaded() && l.getWorld().isChunkLoaded(l.getBlockX()>>4,l.getBlockZ()>>4);
    }
    private static boolean ripe(Block b){
        return b.getType()==WHEAT && b.getBlockData() instanceof Ageable a && a.getAge()==a.getMaximumAge();
    }
    void observe(String name,Player p,JsonObject q){
        Location home=plugin.home(),loc=plugin.getConfig().getLocation(STORE);
        if(home!=null)q.addProperty("home",pos(home));
        if(loc!=null)q.addProperty("pantry",pos(loc));
        q.addProperty("farmPlots",plots.size());
        q.addProperty("ripeWheat",plots.stream().filter(Homestead::loaded).filter(l->ripe(l.getBlock())).count());
        Chest chest=pantry(loc);
        if(chest!=null && p.getWorld()==loc.getWorld() && p.getLocation().distanceSquared(loc)<25){
            JsonObject supply=new JsonObject();
            for(ItemStack i:chest.getBlockInventory().getStorageContents())if(i!=null && !i.isEmpty()){
                String k=i.getType().name();
                supply.addProperty(k,i.getAmount()+(supply.has(k)?supply.get(k).getAsInt():0));
            }
            q.add("sharedSupplies",supply);
        }
    }
    private boolean complete(String n,String message){
        targets.remove(n);collectUntil.remove(n);
        plugin.complete(n,message);
        return true;
    }
    private boolean finish(String n,String message){
        targets.remove(n);collectUntil.remove(n);
        plugin.finish(n,message);
        return true;
    }
    private boolean move(String n,Player p,Work w,Block b,double range,String description){
        plugin.progress(n,description+" at "+pos(b.getLocation()));
        if(!w.approach(p,b,range))return finish(n,"No safe path to "+pos(b.getLocation()));
        return true;
    }
    private boolean protectedSite(Block b){
        return plugin.camp(b)||plugin.placed(b)||plugin.reserved(b)||!b.getWorld().getWorldBorder().isInside(b.getLocation());
    }
    private static int count(Inventory inv,Material type){
        int total=0;
        for(ItemStack i:inv.getStorageContents())if(i!=null && i.getType()==type && !i.hasItemMeta())total+=i.getAmount();
        return total;
    }
    private boolean craft(String n,Player p,String recipe){
        JsonObject request=new JsonObject();
        request.addProperty("action","craft");request.addProperty("recipe",recipe);
        String answer=plugin.crafting.request(p,n,request,true);
        if(!answer.startsWith("Crafted"))return finish(n,answer);
        plugin.progress(n,answer);
        return true;
    }
    private boolean prepare(String n,Player p,Work w,Material output){
        var bag=p.getInventory();
        int boards=0;
        Material log=null;
        for(ItemStack i:bag.getStorageContents())if(i!=null && !i.hasItemMeta()){
            if(Tag.PLANKS.isTagged(i.getType()))boards+=i.getAmount();
            if(Tag.LOGS.isTagged(i.getType()))log=i.getType();
        }
        boolean sticks=output==WOODEN_HOE && count(bag,STICK)<2;
        int need=output==CHEST?8:output==WOODEN_HOE?(sticks?4:2):0;
        if(Gear.bench(p)==null && count(bag,CRAFTING_TABLE)==0)need+=4;
        if(boards<need){
            if(log==null){plugin.progress(n,"Gathering wood for "+output);return w.gatherWood(p)||finish(n,"No safe wood source for "+output);}
            ItemStack[] grid=new ItemStack[9];grid[0]=new ItemStack(log);
            ItemStack result=Bukkit.craftItem(grid,p.getWorld());
            if(result==null || !Tag.PLANKS.isTagged(result.getType()))return finish(n,"No planks recipe for "+log);
            return craft(n,p,result.getType().name().toLowerCase(Locale.ROOT));
        }
        return craft(n,p,sticks?"stick":output.name().toLowerCase(Locale.ROOT));
    }
    private Chest pantry(Location loc){
        if(!loaded(loc) || !(loc.getBlock().getState() instanceof Chest c) || c.isLocked() || c.isBlocked() ||
            !(c.getBlockData() instanceof org.bukkit.block.data.type.Chest data) ||
            data.getType()!=org.bukkit.block.data.type.Chest.Type.SINGLE ||
            !c.getPersistentDataContainer().has(key,PersistentDataType.BYTE))return null;
        return c;
    }
    private static int transfer(Inventory source,Inventory dest,Material m,int amount){
        int moved=0;
        var contents=source.getStorageContents();
        for(int i=0;i<contents.length && amount>0;i++){
            ItemStack stack=contents[i];
            if(stack==null || stack.getType()!=m || stack.hasItemMeta())continue;
            int requested=Math.min(stack.getAmount(),amount);
            ItemStack leftover=dest.addItem(stack.asQuantity(requested)).get(0);
            int sent=requested-(leftover==null?0:leftover.getAmount());
            if(sent==0)break;
            source.setItem(i,sent==stack.getAmount()?null:stack.asQuantity(stack.getAmount()-sent));
            moved+=sent;amount-=sent;
        }
        return moved;
    }
    private static boolean visible(Player p,Location loc){
        Location eye=p.getEyeLocation();
        var hit=p.getWorld().rayTraceBlocks(eye,loc.toCenterLocation().subtract(eye).toVector(),4.5,FluidCollisionMode.ALWAYS,true);
        return hit!=null && loc.getBlock().equals(hit.getHitBlock());
    }
    private boolean store(String n,Player p,Work w,Location home){
        Location loc=plugin.getConfig().getLocation(STORE);
        if(loc==null){
            if(p.getLocation().distanceSquared(home)>16)return move(n,p,w,home.getBlock(),3,"Returning to build pantry");
            if(count(p.getInventory(),CHEST)==0)return prepare(n,p,w,CHEST);
            Block feet=p.getLocation().getBlock();
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                Block b=feet.getRelative(x,0,z);
                if(!Work.safe(b)||protectedSite(b)||b.getLocation().distanceSquared(home)<4 ||
                    b.getRelative(EAST).getType()==CHEST || b.getRelative(WEST).getType()==CHEST ||
                    b.getRelative(NORTH).getType()==CHEST || b.getRelative(SOUTH).getType()==CHEST ||
                    !plugin.placeOwned(p,b,CHEST))continue;
                Chest chest=(Chest)b.getState();
                chest.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);
                if(!chest.update(false,false))return finish(n,"Could not mark our supply chest.");
                plugin.getConfig().set(STORE,b.getLocation());plugin.saveConfig();
                plugin.say(n,"Shared chest at "+pos(b.getLocation()));
                return true;
            }
            return finish(n,"No clear site for a chest near home.");
        }
        if(!loc.isWorldLoaded() || loc.getWorld()!=p.getWorld())return finish(n,"Our chest is in another world.");
        if(p.getLocation().distanceSquared(loc.toCenterLocation())>12)return move(n,p,w,loc.getBlock(),2.5,"Visiting pantry");
        Chest c=pantry(loc);
        if(c==null || !visible(p,loc) || !c.getBlockInventory().getViewers().isEmpty()){
            if(loc.getBlock().getType().isAir()){plugin.getConfig().set(STORE,null);plugin.saveConfig();}
            return finish(n,"Shared chest unavailable. Leaving other containers alone.");
        }
        Inventory bag=p.getInventory(),box=c.getBlockInventory();
        int put=0,took=0;
        Set<Material> shared=EnumSet.of(WHEAT_SEEDS,COBBLESTONE,COBBLED_DEEPSLATE,COAL,STICK,TORCH,IRON_INGOT,RAW_IRON);
        for(Inventory inv:List.of(bag,box))for(ItemStack i:inv.getStorageContents()){
            if(i==null || i.isEmpty())continue;
            Material type=i.getType();
            if(Mineions.FOOD.contains(type.name()) || Tag.LOGS.isTagged(type) || Tag.PLANKS.isTagged(type))shared.add(type);
        }
        for(Material m:shared){
            int keep=switch(m){
                case COBBLESTONE,COBBLED_DEEPSLATE -> 24;
                case RAW_IRON,IRON_INGOT -> 24;
                case TORCH,COAL,STICK,WHEAT_SEEDS -> 8;
                default -> Tag.PLANKS.isTagged(m)?8:Tag.LOGS.isTagged(m)?4:2;
            };
            int extra=count(bag,m)-keep;
            if(extra>0)put+=transfer(bag,box,m,extra);
            else if(extra<0)took+=transfer(box,bag,m,-extra);
        }
        p.swingMainHand();
        return complete(n,"Shared chest at "+pos(loc)+", deposited "+put+", took "+took+".");
    }
    private static boolean vacant(Block b){
        return b.getType().isAir() && b.getWorld().getNearbyEntities(b.getLocation().toCenterLocation(),.5,.5,.5,e->e instanceof LivingEntity).isEmpty();
    }
    private static boolean soil(Block b){
        return b.getType()==DIRT || b.getType()==GRASS_BLOCK;
    }
    private boolean allowed(Block crop){
        return !protectedSite(crop) && !protectedSite(crop.getRelative(DOWN));
    }
    private static boolean hydrated(Block crop){
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)for(int y=-1;y<=0;y++)
            if(crop.getRelative(x,y,z).getType()==WATER)return true;
        return false;
    }
    private Block find(Block origin,boolean grass){
        for(int r=1;r<=14;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            for(int y=-4;y<=4;y++){
                Block b=origin.getRelative(x,y,z);
                if(!loaded(b.getLocation()))continue;
                if(grass){
                    if(b.getType()==SHORT_GRASS && soil(b.getRelative(DOWN)) && allowed(b))return b;
                }else if(b.getType()==WATER){
                    for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++)for(int dy=0;dy<=1;dy++){
                        Block crop=b.getRelative(dx,dy,dz);
                        if(crop.getType().isAir() && soil(crop.getRelative(DOWN)) && crop.getLightFromSky()>=12 &&
                            allowed(crop) && vacant(crop))return crop;
                    }
                }
            }
        }
        return null;
    }
    private static int hoe(Player p){
        for(int i=0;i<36;i++){
            ItemStack stack=p.getInventory().getItem(i);
            if(stack!=null && stack.getType().name().endsWith("_HOE"))return i;
        }
        return -1;
    }
    private boolean till(String n,Player p,Block crop){
        Block ground=crop.getRelative(DOWN);
        if(!soil(ground)||!vacant(crop)||!allowed(crop)||!hydrated(crop))return finish(n,"Need clear soil beside water.");
        Mineions.equip(p,hoe(p));
        var use=new PlayerInteractEvent(p,Action.RIGHT_CLICK_BLOCK,p.getInventory().getItemInMainHand(),ground,UP,EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(use);
        if(use.useInteractedBlock()==Event.Result.DENY || use.useItemInHand()==Event.Result.DENY ||
            !new EntityChangeBlockEvent(p,ground,FARMLAND.createBlockData()).callEvent())
            return finish(n,"That soil is protected.");
        ground.setType(FARMLAND);
        p.damageItemStack(EquipmentSlot.HAND,1);
        p.swingMainHand();
        plots.add(crop.getLocation());
        plugin.getConfig().set(PLOTS,new ArrayList<>(plots));plugin.saveConfig();
        return true;
    }
    private static Block collectFrom(Item item,Player p){
        // Farmland isn't a safe path node. Stand alongside the crop to pick up vanilla drops.
        Block at=item.getLocation().getBlock(),best=null;
        double nearest=Double.MAX_VALUE;
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<=1;y++){
            Block b=at.getRelative(x,y,z);
            Location feet=b.getLocation().add(.5,0,.5);
            if(Math.abs(feet.getX()-item.getLocation().getX())>1.35 ||
               Math.abs(feet.getZ()-item.getLocation().getZ())>1.35 ||
               Math.abs(feet.getY()-item.getLocation().getY())>.55 || !Work.safe(b))continue;
            double distance=feet.distanceSquared(p.getLocation());
            if(distance<nearest){nearest=distance;best=b;}
        }
        return best;
    }
    private boolean farm(String n,Player p,Work w,Location home){
        var bag=p.getInventory();
        var drop=p.getNearbyEntities(6,3,6).stream().filter(Item.class::isInstance).map(Item.class::cast)
            .filter(i->i.getOwner()==null && (i.getItemStack().getType()==WHEAT_SEEDS || i.getItemStack().getType()==WHEAT))
            .min(Comparator.comparingDouble(i->i.getLocation().distanceSquared(p.getLocation())));
        if(drop.isPresent() && bag.firstEmpty()>=0){
            Block stand=collectFrom(drop.get(),p);
            if(stand!=null && p.getLocation().distanceSquared(stand.getLocation().toCenterLocation())>.65)
                return move(n,p,w,stand,.8,"Collecting harvest");
        }
        if(System.currentTimeMillis()<collectUntil.getOrDefault(n,0L))return true;
        if(count(bag,WHEAT)>=3)return prepare(n,p,w,BREAD);
        if(home!=null && p.getLocation().distanceSquared(home)>24*24)return move(n,p,w,home.getBlock(),4,"Returning to farm");
        if(plots.removeIf(l->loaded(l) && l.getBlock().getRelative(DOWN).getType()!=FARMLAND)){
            plugin.getConfig().set(PLOTS,new ArrayList<>(plots));plugin.saveConfig();
        }
        Block b=null;
        for(Location l:plots){
            if(!loaded(l) || l.getWorld()!=p.getWorld() || !allowed(l.getBlock()))continue;
            if(ripe(l.getBlock())){b=l.getBlock();break;}
            if(vacant(l.getBlock()))b=l.getBlock();
        }
        if(b==null && plots.size()>=8)return complete(n,"Wheat is growing. I'll check again later.");
        boolean grass=(b==null || !ripe(b)) && count(bag,WHEAT_SEEDS)==0;
        if(b==null && hoe(p)<0)return prepare(n,p,w,WOODEN_HOE);
        if(b==null || grass){
            b=targets.get(n);
            if(b==null || b.getWorld()!=p.getWorld() || (grass?b.getType()!=SHORT_GRASS:!b.getType().isAir()))
                b=find(grass||home==null?p.getLocation().getBlock():home.getBlock(),grass);
            if(b==null)return finish(n,grass?"No wild grass nearby for seeds.":"Need sunny soil near water.");
            targets.put(n,b);
        }
        if(p.getLocation().distanceSquared(b.getLocation().toCenterLocation())>9)
            return move(n,p,w,b,2.5,grass?"Looking for seeds":"Tending wheat");
        targets.remove(n);
        if(!allowed(b)||!p.hasLineOfSight(b.getLocation().toCenterLocation()))return finish(n,"Can't reach that plot safely.");
        if(ripe(b) || (grass && b.getType()==SHORT_GRASS)){
            if(!p.breakBlock(b))return finish(n,"Cannot harvest here.");
            p.swingMainHand();
            collectUntil.put(n,System.currentTimeMillis()+650);
            return true;
        }
        if(!vacant(b))return true;
        if(!plots.contains(b.getLocation()))return till(n,p,b);
        if(!b.getType().isAir() || b.getRelative(DOWN).getType()!=FARMLAND || !plugin.placeOwned(p,b,WHEAT))
            return finish(n,"Cannot plant seeds here.");
        plugin.progress(n,"Planted wheat at "+pos(b.getLocation()));
        return true;
    }
    boolean tick(String name,Player p,Work w,String job){
        Location home=plugin.home();
        if(home!=null && (!home.isWorldLoaded() || home.getWorld()!=p.getWorld()))return finish(name,"Home is in another world.");
        if(job.equals("farm"))return farm(name,p,w,home);
        if(!job.equals("home") && !job.equals("store"))return false;
        if(home==null)return finish(name,"We need a home marker or a completed shelter first.");
        if(job.equals("store"))return store(name,p,w,home);
        if(p.getLocation().distanceSquared(home.toCenterLocation())<=6.25)return complete(name,"Home at "+pos(home));
        return move(name,p,w,home.getBlock(),2,"Heading home");
    }
}
