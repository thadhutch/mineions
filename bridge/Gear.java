package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Furnace;
import org.bukkit.block.TileState;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import static org.bukkit.Material.*;

/** One inventory transaction per tick. The world owns all furnace progress. */
final class Gear {
    private final Mineions plugin;
    private final String name;
    private final NamespacedKey owner;
    private String task="wait", phase="checking gear";
    private Block goal;
    private boolean move;
    private boolean announced;

    private final boolean kitchen;
    Gear(Mineions plugin,String name){this(plugin,name,false);}
    Gear(Mineions plugin,String name,boolean kitchen) {
        this.kitchen=kitchen;
        this.plugin=plugin;
        this.name=name;
        owner=new NamespacedKey(plugin,kitchen?"kitchen":"smith");
    }
    String need(Player p) { return task; }
    String status() { return phase; }
    Block destination(Player p) { return goal; }
    boolean relocate() { return move; }
    private boolean request(String what, String why) {
        task=what;
        phase=why;
        return false;
    }
    private static int amount(ItemStack it) { return it==null || it.isEmpty()?0:it.getAmount(); }
    private static int count(Player p, Material type) {
        int n=0;
        for(ItemStack i:p.getInventory().getStorageContents())
            if(i!=null && i.getType()==type)n+=i.getAmount();
        return n;
    }
    private static List<Material> boards(Player p) {
        List<Material> planks=new ArrayList<>();
        for(ItemStack i:p.getInventory().getStorageContents())
            if(i!=null && Tag.PLANKS.isTagged(i.getType()) && !i.hasItemMeta())
                planks.addAll(Collections.nCopies(i.getAmount(), i.getType()));
        return planks;
    }
    private boolean craft(Player p,Material result,Material... recipe) {
        PlayerInventory inv=p.getInventory();
        if(inv.firstEmpty()<0)return request("wait","inventory full");
        var costs=new EnumMap<Material,Integer>(Material.class);
        ItemStack[] matrix=new ItemStack[9];
        for(int i=0;i<recipe.length;i++) if(recipe[i]!=null){
            costs.merge(recipe[i],1,Integer::sum);
            matrix[i]=new ItemStack(recipe[i]);
        }
        for(var e:costs.entrySet()) if(!inv.containsAtLeast(new ItemStack(e.getKey()),e.getValue()))
            return request("wait","missing "+e.getKey());
        ItemStack output=Bukkit.craftItem(matrix,p.getWorld());
        if(output==null || output.getType()!=result)return request("wait","recipe rejected: "+result);
        costs.forEach((m,n)->inv.removeItem(new ItemStack(m,n)));
        inv.addItem(output);
        p.swingMainHand();
        phase="crafted "+result;
        plugin.getLogger().info(name+" "+phase);
        return true;
    }
    private static Location center(Block b){return b.getLocation().add(.5,.5,.5);}
    private static boolean visible(Player p,Block b) {
        Location eye=p.getEyeLocation();
        if(eye.distanceSquared(center(b))>4.5*4.5)return false;
        var hit=p.getWorld().rayTraceBlocks(eye,center(b).subtract(eye).toVector(),4.5,FluidCollisionMode.ALWAYS,true);
        return hit!=null && b.equals(hit.getHitBlock());
    }
    static boolean accessible(Player p,Block b) {
        return b!=null && b.getWorld()==p.getWorld() && visible(p,b);
    }
    static Block bench(Player p) {
        Block at=p.getLocation().getBlock();
        for(int y=-1;y<=2;y++)for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++) {
            Block b=at.getRelative(x,y,z);
            if(b.getType()==CRAFTING_TABLE && visible(p,b))return b;
        }
        return null;
    }
    private String key() { return (kitchen?"kitchen.":"smith.")+name; }
    Block furnaceApproach(Player p,Block destination){
        Location stance=plugin.getConfig().getLocation(key()+"Approach");
        if(stance==null || stance.getWorld()!=p.getWorld() ||
            !p.getWorld().isChunkLoaded(stance.getBlockX()>>4,stance.getBlockZ()>>4) ||
            stance.distanceSquared(destination.getLocation())>36)return null;
        Furnace station=furnace(p);
        return station!=null && station.getBlock().equals(destination) && Work.safe(stance.getBlock())
            ? stance.getBlock() : null;
    }
    Furnace furnace(Player p) {
        Location loc=plugin.getConfig().getLocation(key());
        if(loc==null || loc.getWorld()!=p.getWorld())return null;
        if(!loc.getWorld().isChunkLoaded(loc.getBlockX()>>4,loc.getBlockZ()>>4))return null;
        if(loc.getBlock().getState() instanceof Furnace f &&
            name.equals(f.getPersistentDataContainer().get(owner,PersistentDataType.STRING)))return f;
        return null;
    }
    private static boolean nearContainer(Block b){
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=-1;y<=1;y++){
            Block n=b.getRelative(x,y,z);
            if(n.getState(false) instanceof TileState || n.getType().name().contains("TORCH"))return true;
        }
        return false;
    }
    // A station touching exposed ore can make the entire seam protected.
    // Check only faces directly bordering the proposed empty cell.
    static boolean blocksOre(Block spot,Material type){
        if(spot.getRelative(BlockFace.DOWN).getType().name().endsWith("_ORE"))return true;
        if(type==TORCH)return false;
        for(BlockFace f:List.of(BlockFace.UP,BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST))
            if(spot.getRelative(f).getType().name().endsWith("_ORE"))return true;
        return false;
    }
    boolean place(Player p,Material type) {
        PlayerInventory inv=p.getInventory();
        ItemStack item=new ItemStack(type);
        if(!inv.containsAtLeast(item,1))return request("wait","missing "+type);
        Block feet=p.getLocation().getBlock();
        for(int r=1;r<=3;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)for(int y:new int[]{0,-1,1}){
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            Block spot=feet.getRelative(x,y,z);
            if(type==TORCH && (!spot.getRelative(0,-1,0).getType().isOccluding() ||
                spot.getLightLevel()>8 || !spot.getType().isAir()))continue;
            // A one-block wall niche has a solid base and roof and cannot
            // be a walking cell. Keep the ordinary placement and ownership checks.
            Block support=spot.getRelative(0,-1,0);
            boolean niche=type==FURNACE && y==1 && r==1 && spot.getType().isAir() &&
                support.getType().isOccluding() && !support.getType().hasGravity() &&
                !plugin.placed(support) && !plugin.camp(support) && !plugin.reserved(support) &&
                spot.getRelative(0,1,0).getType().isOccluding() && Work.hazardFree(spot);
            if(plugin.camp(spot)||plugin.reserved(spot)||plugin.placed(spot)||(!niche && !Work.safe(spot))||
                (!spot.getType().isAir() && spot.getType()!=SNOW)||!p.hasLineOfSight(center(spot))||
                !spot.getWorld().getNearbyEntities(center(spot),.75,.75,.75,e->e instanceof LivingEntity).isEmpty()||
                nearContainer(spot))continue;
            if(blocksOre(spot,type) || type!=TORCH && Trail.passage(spot))continue;
            BlockState old=spot.getState();
            spot.setType(type,false);
            var event=new BlockPlaceEvent(spot,old,spot.getRelative(0,-1,0),item.clone(),p,true,EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(event);
            if(event.isCancelled() || !event.canBuild()){old.update(true,false);continue;}
            inv.removeItem(item);
            if(type==TORCH){
                plugin.light(spot);
                plugin.getLogger().info(name+" placed torch "+plugin.coords(spot.getLocation()));
            }
            else plugin.trackStation(name,spot);
            if(type==FURNACE){
                Furnace f=(Furnace)spot.getState();
                f.getPersistentDataContainer().set(owner,PersistentDataType.STRING,name);
                f.update(false,false);
                plugin.getConfig().set(key(),spot.getLocation());
                plugin.getConfig().set(key()+"Approach",feet.getLocation());
                plugin.saveConfig();
            }
            phase="placed "+type;
            p.swingMainHand();
            return true;
        }
        // A full-height walking cell is unnecessary for a bench. Prefer a high
        // recess so we don't obstruct the only exit from a two-high drift.
        if(type==CRAFTING_TABLE){
            for(int y:new int[]{2,1,0})for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                Block spot=feet.getRelative(x,y,z);
                if(!spot.getType().isAir() || blocksOre(spot,type) || Trail.passage(spot) || plugin.reserved(spot) || nearContainer(spot) ||
                    !p.hasLineOfSight(center(spot)) || y<2 && Work.safe(spot.getRelative(0,-y,0)))continue;
                for(var face:List.of(org.bukkit.block.BlockFace.DOWN,org.bukkit.block.BlockFace.UP,
                    org.bukkit.block.BlockFace.NORTH,org.bukkit.block.BlockFace.SOUTH,
                    org.bukkit.block.BlockFace.EAST,org.bukkit.block.BlockFace.WEST)){
                    Block support=spot.getRelative(face);
                    if(!support.getType().isOccluding() || support.getType().hasGravity() ||
                        plugin.placed(support)||plugin.camp(support)||plugin.reserved(support))continue;
                    if(plugin.placeOwned(p,spot,type,support)){
                        plugin.trackStation(name,spot);
                        phase="placed wall bench";
                        return true;
                    }
                    break;
                }
            }
        }
        move=true;
        return request("wait","finding room for "+type);
    }
    private long checkLight;
    boolean illuminate(Player p){
        Block feet=p.getLocation().getBlock();
        if(feet.getLightLevel()>7 || feet.getLightFromSky()>7 || p.getTicksLived()<checkLight)return false;
        checkLight=p.getTicksLived()+20;
        if(count(p,TORCH)>0)return place(p,TORCH);
        Material fuel=count(p,COAL)>0?COAL:CHARCOAL;
        if(count(p,fuel)==0)return false;
        if(count(p,STICK)==0){
            var planks=boards(p);
            if(planks.size()<2)return false;
            return craft(p,STICK,planks.get(0),null,null,planks.get(1));
        }
        return craft(p,TORCH,fuel,null,null,STICK);
    }
    boolean prepareBench(Player p,ItemStack[] spare){
        int boards=0;
        boolean table=false;
        for(ItemStack it:spare)if(it!=null&&!it.isEmpty()&&!it.hasItemMeta()){
            if(Tag.PLANKS.isTagged(it.getType()))boards+=it.getAmount();
            if(it.getType()==CRAFTING_TABLE)table=true;
        }
        if(!table && (boards<4 || !makeBench(p,boards(p))))return false;
        return place(p,CRAFTING_TABLE);
    }
    private boolean makeBench(Player p,List<Material> wood){
        if(count(p,CRAFTING_TABLE)>0)return place(p,CRAFTING_TABLE);
        if(wood.size()<4)return request("logs","wood for bench");
        return craft(p,CRAFTING_TABLE,wood.get(0),wood.get(1),null,wood.get(2),wood.get(3));
    }
    private boolean tools(Player p,List<Material> wood,boolean stone){
        if(count(p,STICK)<2){
            if(wood.size()<2)return request("logs","wood for sticks");
            return craft(p,STICK,wood.get(0),null,null,wood.get(1));
        }
        if(!stone && wood.size()<3)return request("logs","wood for pick");
        if(bench(p)==null)return makeBench(p,wood);
        if(!stone)return craft(p,WOODEN_PICKAXE,wood.get(0),wood.get(1),wood.get(2),null,STICK,null,null,STICK);
        Material[] parts=rocks(p,3);
        return craft(p,STONE_PICKAXE,parts[0],parts[1],parts[2],null,STICK,null,null,STICK);
    }
    private static Material[] rocks(Player p,int amount){
        Material[] result=new Material[amount];
        int first=Math.min(amount,count(p,COBBLESTONE));
        Arrays.fill(result,0,first,COBBLESTONE);
        Arrays.fill(result,first,amount,COBBLED_DEEPSLATE);
        return result;
    }
    private static int burn(Material m){return (m==COAL || m==CHARCOAL)?1600:300;}
    private boolean smelt(Player p,Furnace f,int missing,List<Material> wood){
        if(!accessible(p,f.getBlock())){
            goal=f.getBlock();
            return request("wait","returning to my furnace");
        }
        FurnaceInventory inv=f.getInventory();
        ItemStack in=inv.getSmelting(),out=inv.getResult(),fuel=inv.getFuel();
        if(!inv.getViewers().isEmpty() || amount(in)>0 && in.getType()!=RAW_IRON ||
            amount(out)>0 && out.getType()!=IRON_INGOT)return request("wait","furnace in use");
        if(amount(out)>0){
            int n=Math.min(amount(out),missing);
            if(n>0 && p.getInventory().firstEmpty()>=0){
                ItemStack collected=out.clone();
                collected.setAmount(n);
                out.setAmount(amount(out)-n);
                inv.setResult(out.isEmpty()?null:out);
                p.getInventory().addItem(collected);
                phase="collected "+n+" iron";
                return true;
            }
        }
        int load=Math.min(missing-amount(in),count(p,RAW_IRON));
        if(load>0 && p.getInventory().containsAtLeast(new ItemStack(RAW_IRON),load)){
            p.getInventory().removeItem(new ItemStack(RAW_IRON,load));
            inv.setSmelting(new ItemStack(RAW_IRON,amount(in)+load));
            phase="loaded raw iron";
            return true;
        }
        int ticks=amount(in)*200-f.getCookTime()-Math.max(0,f.getBurnTime());
        if(ticks>0 && amount(fuel)==0){
            Material material=count(p,COAL)>0?COAL:count(p,CHARCOAL)>0?CHARCOAL:wood.isEmpty()?null:wood.get(0);
            if(material==null)return request("coal","fuel for furnace");
            int n=Math.min(count(p,material),(ticks+burn(material)-1)/burn(material));
            ItemStack stack=new ItemStack(material,n);
            if(!inv.isFuel(stack) || !p.getInventory().containsAtLeast(stack,n))return request("wait","invalid fuel");
            p.getInventory().removeItem(stack.clone());
            inv.setFuel(stack);
            phase="fuelled furnace";
            return true;
        }
        return request("wait","smelting "+amount(in)+" raw iron");
    }
    // Keep the saved ownership roles intact. A nearby personal smith furnace
    // can cook between ore batches, including collecting an interrupted meal.
    Furnace cookingStation(Player p){
        Furnace dedicated=furnace(p);
        if(dedicated!=null || !kitchen)return dedicated;
        Furnace shared=new Gear(plugin,name).furnace(p);
        if(shared==null || shared.isLocked())return null;
        var inv=shared.getInventory();
        ItemStack in=inv.getSmelting(),out=inv.getResult();
        if(!inv.getViewers().isEmpty() ||
           amount(in)>0 && (in.hasItemMeta() || !Meals.RAW.contains(in.getType())) ||
           amount(out)>0 && (out.hasItemMeta() || !Meals.COOKED.contains(out.getType())))return null;
        if(amount(in)==0 && amount(out)==0 && !accessible(p,shared.getBlock()))return null;
        return shared;
    }
    // The first furnace is often placed by Meals. Keep its owner and role,
    // but let the smith use it while idle or finishing this exact batch.
    Furnace smeltingStation(Player p,Material input,Material output){
        Furnace dedicated=furnace(p);
        if(dedicated!=null || kitchen)return dedicated;
        Furnace shared=new Gear(plugin,name,true).furnace(p);
        if(shared==null || shared.isLocked() || !accessible(p,shared.getBlock()))return null;
        var inv=shared.getInventory();
        ItemStack in=inv.getSmelting(),out=inv.getResult(),fuel=inv.getFuel();
        if(!inv.getViewers().isEmpty() ||
           amount(in)>0 && (in.hasItemMeta() || in.getType()!=input) ||
           amount(out)>0 && (out.hasItemMeta() || out.getType()!=output) ||
           amount(fuel)>0 && fuel.hasItemMeta())return null;
        return shared;
    }
    boolean hasMeal(Player p){
        Furnace f=cookingStation(p);
        if(f==null)return false;
        var inv=f.getInventory();
        return amount(inv.getSmelting())>0 && Meals.RAW.contains(inv.getSmelting().getType()) ||
            amount(inv.getResult())>0 && Meals.COOKED.contains(inv.getResult().getType());
    }
    boolean cook(Player p){
        goal=null;move=false;
        Furnace f=cookingStation(p);
        if(f==null){
            if(plugin.getConfig().getLocation(key())!=null){
                Location old=plugin.getConfig().getLocation(key());
                if(old.getWorld()!=p.getWorld()||!p.getWorld().isChunkLoaded(old.getBlockX()>>4,old.getBlockZ()>>4))
                    return request("wait","kitchen out of range");
            }
            if(count(p,FURNACE)>0)return place(p,FURNACE);
            if(count(p,COBBLESTONE)+count(p,COBBLED_DEEPSLATE)<8)return request("stone","need 8 cobble to cook");
            if(bench(p)==null){
                if(boards(p).size()<4 && count(p,CRAFTING_TABLE)==0){
                    for(ItemStack i:p.getInventory().getStorageContents())if(i!=null && !i.hasItemMeta() &&
                        Tag.LOGS.isTagged(i.getType()) && i.getType().name().endsWith("_LOG")){
                        Material plank=Material.matchMaterial(i.getType().name().replace("_LOG","_PLANKS"));
                        if(plank!=null)return craft(p,plank,i.getType());
                    }
                }
                return makeBench(p,boards(p));
            }
            Material[] m=rocks(p,8);
            return craft(p,FURNACE,m[0],m[1],m[2],m[3],null,m[4],m[5],m[6],m[7]);
        }
        if(!accessible(p,f.getBlock())){goal=f.getBlock();return request("wait","returning to kitchen");}
        FurnaceInventory inv=f.getInventory();
        ItemStack in=inv.getSmelting(),out=inv.getResult();
        if(!inv.getViewers().isEmpty() || amount(in)>0 && !Meals.RAW.contains(in.getType()) ||
            amount(out)>0 && !Meals.COOKED.contains(out.getType()))return request("wait","kitchen in use");
        if(amount(out)>0){
            if(p.getInventory().firstEmpty()<0)return request("wait","inventory full");
            p.getInventory().addItem(out.clone());inv.setResult(null);
            phase="collected cooked food";return true;
        }
        if(amount(in)==0){
            for(Material type:Meals.RAW){
                ItemStack meat=new ItemStack(type);
                if(!p.getInventory().containsAtLeast(meat,1))continue;
                p.getInventory().removeItem(meat.clone());
                inv.setSmelting(meat);phase="loaded "+type;return true;
            }
            return request("wait","need raw meat");
        }
        if(f.getBurnTime()<=0 && amount(inv.getFuel())==0){
            // Save the log for charcoal and the first coal for torches.
            for(boolean plankFirst:new boolean[]{true,false})for(ItemStack item:p.getInventory().getStorageContents()){
                if(item==null || item.hasItemMeta() || !inv.isFuel(item))continue;
                if(plankFirst ? !Tag.PLANKS.isTagged(item.getType()) :
                   !(item.getType()==COAL || item.getType()==CHARCOAL || Tag.LOGS.isTagged(item.getType())))continue;
                ItemStack fuel=new ItemStack(item.getType());
                p.getInventory().removeItem(fuel.clone());
                inv.setFuel(fuel);phase="fuelled kitchen";return true;
            }
            return request("coal","need fuel to cook");
        }
        phase="cooking "+in.getType();return true;
    }
    // Reuse the checked vanilla furnace operation for a small charcoal batch.
    private ItemActions kiln;
    private Material timber;
    private int nextKiln;
    static boolean needsFuel(Player p){
        return IronSurvey.needsFuel(count(p,TORCH),count(p,COAL),count(p,CHARCOAL));
    }
    boolean makingLight(){return kiln!=null;}
    boolean charcoal(Player p,Work work){
        if(kiln==null){
            if(p.getTicksLived()<nextKiln || !needsFuel(p) ||
                count(p,RAW_IRON)>0 || boards(p).size()<10 || new Progression(p).workingPicks()<1 ||
                !Meals.outdoors(p.getLocation().getBlock()))return false;
            timber=null;
            for(ItemStack stack:p.getInventory().getStorageContents())
                if(stack!=null && !stack.hasItemMeta() && stack.getType().name().endsWith("_LOG")){
                    timber=stack.getType();break;
                }
            if(timber==null)return false;
            Furnace existing=smeltingStation(p,timber,CHARCOAL);
            if(existing!=null && !accessible(p,existing.getBlock()))return false;
            if(existing==null && count(p,FURNACE)==0){
                if(count(p,COBBLESTONE)+count(p,COBBLED_DEEPSLATE)<8)return false;
                if(bench(p)==null)return makeBench(p,boards(p));
                Material[] m=rocks(p,8);
                return craft(p,FURNACE,m[0],m[1],m[2],m[3],null,m[4],m[5],m[6],m[7]);
            }
            kiln=new ItemActions(plugin,name);
        }
        var step=new com.google.gson.JsonObject();
        step.addProperty("action","smelt");step.addProperty("item",timber.name());step.addProperty("count",1);
        String result=kiln.tick(p,work,step);
        phase="smelting charcoal";
        if(result==null)return true;
        kiln=null;nextKiln=p.getTicksLived()+600;
        plugin.getLogger().info(name+" charcoal: "+result);
        return result.startsWith("OK ");
    }
    // Prepare at the entrance. Missing trees or fuel must not prevent prospecting.
    boolean provision(Player p){
        if(!Meals.outdoors(p.getLocation().getBlock()))return false;
        List<Material> wood=boards(p);
        if(wood.size()<12)for(ItemStack i:p.getInventory().getStorageContents()){
            if(i==null || !Tag.LOGS.isTagged(i.getType()) || i.hasItemMeta())continue;
            Material plank=Material.matchMaterial(i.getType().name().replace("_LOG","_PLANKS"));
            if(plank!=null && Tag.PLANKS.isTagged(plank))return craft(p,plank,i.getType());
        }
        int picks=new Progression(p).workingPicks();
        boolean spare=picks<2 && count(p,COBBLESTONE)+count(p,COBBLED_DEEPSLATE)>=3;
        boolean light=count(p,TORCH)<16 && count(p,COAL)+count(p,CHARCOAL)>0;
        if((light || spare) && count(p,STICK)<2 && wood.size()>=2)
            return craft(p,STICK,wood.get(0),null,null,wood.get(1));
        if(light && count(p,STICK)>0)return craft(p,TORCH,count(p,COAL)>0?COAL:CHARCOAL,null,null,STICK);
        if(spare && count(p,STICK)>=2 && (bench(p)!=null || count(p,CRAFTING_TABLE)>0 || wood.size()>=4))
            return tools(p,wood,true);
        return false;
    }
    private boolean upgrade(Player p,Material item,int handles,int boards,List<Material> wood,Progression bag){
        if(bag.plain(STICK)<handles){
            if(wood.size()<2)return request("logs","wood for handles");
            return craft(p,STICK,wood.get(0),null,null,wood.get(1));
        }
        if(wood.size()<boards)return request("logs","wood for "+item);
        if(bench(p)==null){
            if(bag.plain(CRAFTING_TABLE)==0 && wood.size()<boards+4)return request("logs","wood for portable bench");
            return makeBench(p,wood);
        }
        if(plugin.crafting==null)return request("wait","waiting for recipes");
        var q=new com.google.gson.JsonObject();
        q.addProperty("action","craft");
        q.addProperty("recipe",item.name().toLowerCase(Locale.ROOT));
        phase=plugin.crafting.request(p,name,q,true);
        return phase.startsWith("Crafted ");
    }
    boolean tick(Player p){
        task="wait";goal=null;move=false;
        PlayerInventory inv=p.getInventory();
        Progression bag=new Progression(p);
        if(Progression.armored(p)){
            if(!announced)plugin.routine(name,"Full armor equipped.");
            announced=true;
        }else announced=false;
        Material prep=bag.stationPrep(p);
        if(bag.missing.isEmpty() && prep==null)return request("done","diamond kit ready for enchanting and smithing");
        for(ItemStack i:inv.getStorageContents())if(i!=null && i.getType().name().endsWith("_LOG") && !i.hasItemMeta()){
            if(boards(p).size()>=12 && i.getAmount()==1 && needsFuel(p))continue;
            Material plank=Material.matchMaterial(i.getType().name().replace("_LOG","_PLANKS"));
            if(plank!=null)return craft(p,plank,i.getType());
        }
        List<Material> wood=boards(p);
        int bars=bag.plain(IRON_INGOT),missing=bag.cost(false)-bars;
        int rocks=bag.plain(COBBLESTONE)+bag.plain(COBBLED_DEEPSLATE);
        // An explicit Opus step takes precedence. Only the default mining job spends here.
        if(prep!=null)return upgrade(p,prep,0,prep==SMITHING_TABLE?4:0,wood,bag);
        var u=bag.affordable(wood.size());
        if(u!=null)return upgrade(p,u.item(),u.sticks(),u.boards(),wood,bag);
        Furnace f=smeltingStation(p,RAW_IRON,IRON_INGOT);
        boolean needsFurnace=f==null && count(p,FURNACE)==0;
        if(bag.workingPicks()>0 && (bag.plain(STICK)>=2 || wood.size()>=2)){
            if(rocks>=2 && !bag.has(STONE_SWORD))return upgrade(p,STONE_SWORD,1,0,wood,bag);
            // Preserve the furnace budget until a usable station exists.
            int spare=rocks-(needsFurnace?8:0);
            if(spare>=1 && !bag.has(STONE_SHOVEL))return upgrade(p,STONE_SHOVEL,2,0,wood,bag);
            if(spare>=3 && !bag.has(STONE_AXE))return upgrade(p,STONE_AXE,2,0,wood,bag);
        }
        if(!bag.has(BOW) && bag.plain(STRING)>=3 && bag.plain(ARROW)>0)
            return upgrade(p,BOW,3,0,wood,bag);
        if(bag.cost(false)==0)return request("diamond","diamond kit "+bag.plain(DIAMOND)+"/"+bag.cost(true));
        if(missing<=0)return request("logs","wood for shield");
        if(f!=null && accessible(p,f.getBlock())){
            FurnaceInventory fi=f.getInventory();
            if(amount(fi.getResult())>0 || amount(fi.getSmelting())>0)return smelt(p,f,missing,wood);
        }
        if(f!=null && !accessible(p,f.getBlock()) && (amount(f.getInventory().getSmelting())>0 ||
            amount(f.getInventory().getResult())>0) && (!wood.isEmpty() || count(p,COAL)>0 ||
            f.getBurnTime()>0 || amount(f.getInventory().getResult())>0))return smelt(p,f,missing,wood);
        // Don't require an entire suit's worth of ore before making the first tool.
        int batch=Math.min(missing,Math.max(1,bag.missing.getFirst().cost()-bars));
        if(f==null && count(p,FURNACE)==0 && rocks>=8 && bag.plain(RAW_IRON)>=batch){
            if(bench(p)==null)return makeBench(p,wood);
            Material[] m=rocks(p,8);
            return craft(p,FURNACE,m[0],m[1],m[2],m[3],null,m[4],m[5],m[6],m[7]);
        }
        if(bag.plain(RAW_IRON)>=batch && (f!=null || count(p,FURNACE)>0)){
            if(f==null)return place(p,FURNACE);
            return smelt(p,f,missing,wood);
        }
        boolean stone=bag.workingPicks()>0;
        if(!stone && (rocks>=3 || count(p,WOODEN_PICKAXE)==0))return tools(p,wood,rocks>=3);
        if(!stone || (needsFurnace && rocks<8 && (bag.plain(RAW_IRON)>0 || needsFuel(p))))return request("stone","stone for pick and furnace");
        // Keep enough boards to set up a workbench at the ore seam. A new
        // table can cost four planks that would otherwise be counted as fuel.
        int reserve=count(p,CRAFTING_TABLE)>0 ? 0 : 4;
        if(wood.size()<reserve && bench(p)==null)return request("logs","wood for a portable bench");
        int plankFuel=Math.max(0,wood.size()-reserve);
        if((count(p,COAL)+count(p,CHARCOAL))*1600 + plankFuel*300 < batch*200)
            return request("coal","fuel for iron");
        return request("iron","raw iron "+count(p,RAW_IRON)+"/"+missing);
    }
}
