package world.mineions;

import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.*;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.function.Predicate;

final class Work {
    private static final int[][] DIR={{1,0},{-1,0},{0,1},{0,-1}};
    private static final Set<Material> ORE=EnumSet.of(Material.STONE,Material.COAL_ORE,Material.DEEPSLATE_COAL_ORE);
    private static final Set<Material> DANGER=EnumSet.of(Material.LAVA,Material.WATER,Material.MAGMA_BLOCK,
        Material.FIRE,Material.SOUL_FIRE,Material.CACTUS,Material.CAMPFIRE,Material.SOUL_CAMPFIRE,
        Material.SWEET_BERRY_BUSH,Material.POWDER_SNOW,Material.POINTED_DRIPSTONE);
    private static final Set<Block> claimed=new HashSet<>();
    private final Mineions plugin;
    private final String name;
    private final Deque<Block> route=new ArrayDeque<>();
    private Block base,target,home,station;
    private Material expected;
    private double progress;
    private int mined,delay,stuck,logs;
    private boolean coalFirst;
    private long pause;
    String snapshot(){return mined/4+":"+logs/3+":"+phase.split(" ")[0];}
    void decision(String action){
        switch(action){
            case "coal" -> coalFirst=true;
            case "stone" -> coalFirst=false;
            case "rest" -> pause=System.currentTimeMillis()+15000;
            case "reroute" -> {if(phase.startsWith("No safe")||stuck>=3){abandon();skipped.clear();}}
        }
    }
    private Location previous;
    private String phase="starting";
    private final Set<Block> skipped=new HashSet<>();
    private long retry,notice;
    private void waitAt(String why){
        phase=why;
        if(System.currentTimeMillis()>=notice){
            plugin.say(name,why+". I'll keep watch here.");
            notice=System.currentTimeMillis()+90000;
        }
    }
    Work(Mineions plugin,String name){this.plugin=plugin;this.name=name;}
    String status(){return phase+" logs="+logs+" mined="+mined;}
    void release(){
        if(base!=null) claimed.remove(base);
        if(target!=null)claimed.remove(target);
        target=base=null; progress=0; route.clear();
    }
    private static boolean clear(Block b){
        Material m=b.getType();
        return m.isAir() || m==Material.SHORT_GRASS || m==Material.FERN ||
            m==Material.SNOW && b.getBlockData() instanceof org.bukkit.block.data.type.Snow s && s.getLayers()==1;
    }
    static boolean safe(Block b){
        if(!clear(b)||!clear(b.getRelative(0,1,0))) return false;
        Block floor=b.getRelative(0,-1,0);
        if(!floor.getType().isOccluding() || floor.getType().hasGravity()) return false;
        for(int y=-1;y<=1;y++)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            Block a=b.getRelative(x,y,z);
            if(DANGER.contains(a.getType())||a.isLiquid()) return false;
        }
        return true;
    }
    private static boolean artificial(Block b){
        Material m=b.getType();
        if(m.isAir()) return false;
        String t=m.name();
        return b.getState(false) instanceof TileState || t.contains("TORCH") || t.contains("PLANKS") ||
            t.contains("DOOR") || t.contains("GLASS") || t.contains("FENCE") || t.contains("BED") ||
            t.contains("RAIL") || t.contains("LADDER") || t.contains("BRICK") || t.contains("STAIRS") ||
            t.contains("SLAB") || t.contains("REDSTONE") || m==Material.COBBLESTONE || m==Material.CRAFTING_TABLE;
    }
    private boolean protectedSite(Block b){
        if(plugin.placed(b)||plugin.camp(b)) return true;
        for(int y=-1;y<=2;y++)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            Block a=b.getRelative(x,y,z);
            if(artificial(a)||a.isLiquid()||DANGER.contains(a.getType())||
                (y>0 && a.getType().hasGravity())) return true;
        }
        return !b.getWorld().getNearbyEntities(b.getLocation().add(.5,1.6,.5),.49,.65,.49,
            e->e instanceof LivingEntity).isEmpty();
    }
    private boolean tree(Block b){
        if(!Tag.LOGS.isTagged(b.getType()) || !b.getType().name().endsWith("_LOG") ||
           !Tag.DIRT.isTagged(b.getRelative(0,-1,0).getType())) return false;
        int h=1;
        while(h<10 && b.getRelative(0,h,0).getType()==b.getType()) h++;
        if(h<3 || h>6 || !Tag.LEAVES.isTagged(b.getRelative(0,h,0).getType())) return false;
        for(int i=0;i<h;i++) if(protectedSite(b.getRelative(0,i,0))) return false;
        return true;
    }
    private boolean rock(Block b){
        return ORE.contains(b.getType()) && !protectedSite(b);
    }
    private final Map<String,Block> offered=new LinkedHashMap<>();
    private Block selected;
    private Vector sight(Player p,Block b) {
        Location eye=p.getEyeLocation();
        for(double height:new double[]{.5,.1,.9}){
            Vector ray=center(b).add(0,height,0).subtract(eye).toVector();
            if(ray.lengthSquared()>4.45*4.45 || ray.lengthSquared()<.01)continue;
            var hit=p.getWorld().rayTraceBlocks(eye,ray,4.5,FluidCollisionMode.ALWAYS,true);
            if(hit!=null && b.equals(hit.getHitBlock()))return ray;
        }
        return null;
    }
    private List<Block> faces(Player p){
        List<Block> result=new ArrayList<>();
        Block feet=p.getLocation().getBlock();
        if(pick(p)<0 || mined>=12)return result;
        for(int y=1;y>=0;y--)for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            if(x==0 && z==0)continue;
            Block b=feet.getRelative(x,y,z);
            if(!ORE.contains(b.getType()) || claimed.contains(b) || skipped.contains(b))continue;
            if(y==0 && !b.getRelative(0,-1,0).getType().isOccluding())continue;
            if(sight(p,b)!=null && rock(b))result.add(b);
        }
        Vector facing=p.getEyeLocation().getDirection();
        result.sort(java.util.Comparator.comparingDouble(b->{
            Vector ray=center(b).subtract(p.getLocation()).toVector();
            return ray.lengthSquared()-ray.dot(facing)*1.3-(coalFirst&&b.getType()!=Material.STONE?50:0);
        }));
        return result;
    }
    Map<String,String> offer(Player p){
        offered.clear();
        Map<String,String> choices=new LinkedHashMap<>();
        for(Block b:faces(p)){
            String key="b"+offered.size();
            offered.put(key,b);
            choices.put(key,b.getType().name()+" "+b.getX()+" "+b.getY()+" "+b.getZ());
            if(offered.size()==8)break;
        }
        return choices;
    }
    void choose(String key){
        selected=offered.get(key);
        if(selected!=null)delay=0;
    }
    private static Location center(Block b){return b.getLocation().add(.5,0,.5);}
    private boolean path(Block start,Predicate<Block> goal){
        var from=new HashMap<Block,Block>();
        var queue=new ArrayDeque<Block>();
        queue.add(start); from.put(start,null);
        while(!queue.isEmpty() && from.size()<850){
            Block b=queue.remove();
            if(goal.test(b)){
                route.clear();
                for(Block r=b;!r.equals(start);r=from.get(r)) route.addFirst(r);
                return true;
            }
            for(int[] d:DIR)for(int dy:new int[]{0,1,-1}){
                Block next=b.getRelative(d[0],dy,d[1]);
                if(from.containsKey(next)||next.getLocation().distanceSquared(home.getLocation())>18*18 ||
                   !next.getWorld().isChunkLoaded(next.getX()>>4,next.getZ()>>4)) continue;
                if(dy>0&&!clear(b.getRelative(0,2,0)) || dy<0&&!clear(next.getRelative(0,2,0))) continue;
                if(!safe(next))continue;
                from.put(next,b);queue.add(next);break;
            }
        }
        return false;
    }
    private boolean seek(Player p,boolean wood,boolean coal){
        return path(p.getLocation().getBlock(),stand->{
            for(int dy=wood?0:1;dy>=0;dy--)for(int[] d:DIR){
                Block b=stand.getRelative(d[0],dy,d[1]);
                if(claimed.contains(b)||skipped.contains(b))continue;
                if(wood?tree(b):(!coal || b.getType()!=Material.STONE) && rock(b) &&
                    (dy==1 || b.getRelative(0,-1,0).getType().isOccluding()) &&
                    (dy==1 || clear(b.getRelative(0,1,0)))){
                    phase=wood?"approaching tree":"approaching rock";
                    base=b;claimed.add(b);aim(wood?b.getRelative(0,1,0):b);return true;
                }
            }
            return false;
        });
    }
    private void aim(Block b){target=b;expected=b.getType();progress=0;claimed.add(b);}
    private void abandon(){
        if(base!=null)skipped.add(base);
        release();stuck=0;delay=4;
    }
    private void move(Player p) {
        Location l=p.getLocation();
        Block next=route.peek();
        if(!safe(next)){abandon();return;}
        Vector v=center(next).subtract(l).toVector();
        double dy=v.getY(); v.setY(0);
        if(v.length()<.34 && Math.abs(dy)<.55){route.remove();stuck=0;return;}
        if(previous!=null && l.distanceSquared(previous)<.015) stuck++; else stuck=0;
        previous=l;
        if(stuck>10 || v.length()>2.3 || Math.abs(dy)>1.6){abandon();return;}
        if(v.length()<.02)return;
        if(!p.isOnGround()){
            if(dy<=0 && dy>-.6 && v.length()<1.5){
                double airSpeed=Math.min(.16,v.length()*.21);
                p.setVelocity(v.normalize().multiply(airSpeed).setY(p.getVelocity().getY()));
            }
            return;
        }
        double speed=Math.min(.25,v.length()*.45);
        v.normalize();
        p.setRotation(l.setDirection(v).getYaw(),0);
        if(dy>.55){
            if(!clear(l.getBlock().getRelative(0,2,0))){abandon();return;}
            p.setVelocity(v.multiply(.14).setY(.42));
        } else p.setVelocity(v.multiply(speed));
    }
    private static int count(Player p,Material type){
        int n=0;
        for(ItemStack item:p.getInventory().getStorageContents()) if(item!=null&&item.getType()==type)n+=item.getAmount();
        return n;
    }
    private static boolean craft(Player p,Material result, Material... recipe){
        PlayerInventory inv=p.getInventory();
        if(inv.firstEmpty()<0)return false;
        var costs=new EnumMap<Material,Integer>(Material.class);
        ItemStack[] grid=new ItemStack[9];
        for(int i=0;i<recipe.length;i++) if(recipe[i]!=null){
            costs.merge(recipe[i],1,Integer::sum);
            grid[i]=new ItemStack(recipe[i]);
        }
        for(var e:costs.entrySet()) if(!inv.containsAtLeast(new ItemStack(e.getKey()),e.getValue()))return false;
        ItemStack output=Bukkit.craftItem(grid,p.getWorld());
        if(output==null||output.getType()!=result)return false;
        costs.forEach((m,n)->inv.removeItem(new ItemStack(m,n)));
        inv.addItem(output);
        p.swingMainHand();
        return true;
    }
    private boolean place(Player p){
        PlayerInventory inv=p.getInventory();
        if(count(p,Material.CRAFTING_TABLE)==0)return false;
        for(int r=1;r<=2;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)for(int y:new int[]{0,-1,1}){
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            Block spot=p.getLocation().getBlock().getRelative(x,y,z);
            if(!p.hasLineOfSight(center(spot).add(0,.6,0)))continue;
            if(!safe(spot)||(!spot.getType().isAir() && spot.getType()!=Material.SNOW)||protectedSite(spot)||
                !spot.getWorld().getNearbyEntities(center(spot),.75,1,.75,e->e instanceof LivingEntity).isEmpty())continue;
            BlockState old=spot.getState();
            ItemStack table=new ItemStack(Material.CRAFTING_TABLE);
            spot.setType(Material.CRAFTING_TABLE,false);
            var event=new BlockPlaceEvent(spot,old,spot.getRelative(0,-1,0),table,p,true,EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(event);
            if(event.isCancelled()||!event.canBuild()){old.update(true,false);continue;}
            inv.removeItem(table);p.swingMainHand();station=spot;
            return true;
        }
        return false;
    }
    private int pick(Player p){
        for(int i=0;i<36;i++){
            ItemStack it=p.getInventory().getItem(i);
            if(it!=null && it.getType().name().endsWith("_PICKAXE"))return i;
        }
        return -1;
    }
    private boolean visible(Player p,Block b){
        Location eye=p.getEyeLocation();
        var hit=p.getWorld().rayTraceBlocks(eye,center(b).add(0,.5,0).subtract(eye).toVector(),4.5,FluidCollisionMode.ALWAYS,true);
        return hit!=null && b.equals(hit.getHitBlock());
    }
    private boolean prepare(Player p){
        Material boards=null;
        for(ItemStack it:p.getInventory().getStorageContents()) if(it!=null){
            Material t=it.getType();
            if(t.name().endsWith("_LOG")){
                Material planks=Material.matchMaterial(t.name().replace("_LOG","_PLANKS"));
                if(planks!=null && craft(p,planks,t)){phase="making planks";return true;}
            }
            if(Tag.PLANKS.isTagged(t) && count(p,t)>=3)boards=t;
        }
        if(boards==null)return false;
        if(count(p,Material.STICK)<2){
            phase="making sticks";return craft(p,Material.STICK,boards,null,null,boards);
        }
        Block feet=p.getLocation().getBlock();
        station=null;
        for(int x=-2;x<=2;x++) for(int y=-1;y<=1;y++)for(int z=-2;z<=2;z++){
            Block b=feet.getRelative(x,y,z);
            if(b.getType()==Material.CRAFTING_TABLE && visible(p,b))station=b;
        }
        if(station==null){
            if(count(p,Material.CRAFTING_TABLE)==0){
                phase="making workbench";
                return craft(p,Material.CRAFTING_TABLE,boards,boards,null,boards,boards);
            }
            phase="placing workbench";
            if(!place(p)){
                path(p.getLocation().getBlock(),b->b.getLocation().distanceSquared(feet.getLocation())>=4);
                delay=4;return true;
            }
            return true;
        }
        phase="crafting pickaxe";
        if(craft(p,Material.WOODEN_PICKAXE,boards,boards,boards,null,Material.STICK,null,null,Material.STICK)){
            plugin.say(name,"Wooden pick ready. Looking for exposed stone.");return true;
        }
        return false;
    }
    private void dig(Player p){
        boolean wood=Tag.LOGS.isTagged(expected);
        Location eye=p.getEyeLocation();
        Vector ray=sight(p,target);
        if(target.getType()!=expected || ray==null ||
            protectedSite(target) || (!wood && (!rock(target)||target.getY()<p.getLocation().getBlockY()))){

            abandon();return;
        }
        PlayerInventory inv=p.getInventory();
        if(!wood){
            int i=pick(p);
            if(i<0){abandon();return;}
            Mineions.equip(p,i);
            if(!target.isPreferredTool(inv.getItemInMainHand())){abandon();return;}
        }else{
            for(int i=0;i<9;i++) if(inv.getItem(i)==null){inv.setHeldItemSlot(i);break;}
        }
        p.setRotation(eye.setDirection(ray).getYaw(),eye.getPitch());
        p.swingMainHand();
        progress+=5*target.getBreakSpeed(p);
        if(progress<1)return;
        if(!p.breakBlock(target)){plugin.getLogger().info("Could not break "+target);abandon();return;}
        plugin.getLogger().info(name+" harvested "+expected);
        if(!target.equals(base))claimed.remove(target);
        if(!wood){
            mined++;
            Block low=target.getRelative(0,-1,0);
            if(mined<12 && low.getY()==p.getLocation().getBlockY() && !claimed.contains(low) && rock(low) && low.getRelative(0,-1,0).getType().isOccluding()){
                aim(low);return;
            }
        }else logs++;
        if(wood && target.getY()==base.getY()+1){aim(base);return;}
        Block above=target.getRelative(0,wood && target.equals(base)?2:1,0);
        if(wood && above.getType()==expected && above.getY()-base.getY()<6){
            aim(above);
            if(above.getY()-base.getY()==2 && safe(base))route.add(base);
        } else {release();delay=4;}
    }
    void work(Player p){
        if(home!=null && home.getWorld()!=p.getWorld()){release();home=null;previous=null;}
        if(home==null)home=p.getLocation().getBlock();
        if(System.currentTimeMillis()<pause)return;
        if(delay>0){delay--;return;}
        if(p.getHealth()<14||p.getFoodLevel()<=12||p.getInventory().firstEmpty()<0||
           p.getWorld().getEnvironment()!=World.Environment.NORMAL || p.getWorld().getTime()>=12000 ||
           p.getLocation().distanceSquared(home.getLocation())>20*20 || !p.isOnGround() && route.isEmpty()){
            if(p.getFoodLevel()<=12)waitAt("Hungry, please toss me food");
            else if(p.getHealth()<14)waitAt("Hurt, resting");
            else if(p.getWorld().getTime()>=12000)waitAt("Waiting for daylight");
            else if(p.getInventory().firstEmpty()<0)waitAt("Inventory full");
            else phase="resting";
            return;
        }

        if(!route.isEmpty()){phase="walking to "+route.peek().getLocation().toVector();move(p);return;}
        if(target!=null){phase="breaking "+expected;dig(p);return;}
        if(!p.isOnGround())return;
        for(Entity e:p.getNearbyEntities(3,2,3)) if(e instanceof Item item && item.getOwner()==null){
            Material t=item.getItemStack().getType();
            if((Tag.LOGS.isTagged(t)||t==Material.COBBLESTONE||t==Material.COAL) &&
               safe(item.getLocation().getBlock()) && item.getLocation().distanceSquared(p.getLocation())>1 &&
               path(p.getLocation().getBlock(),b->b.equals(item.getLocation().getBlock())) && !route.isEmpty())return;
        }
        if(mined>=12){
            if(!phase.equals("shift complete"))plugin.say(name,"Finished 12 blocks. Use /mineions mine for another shift.");
            phase="shift complete";return;
        }
        boolean wood=pick(p)<0;
        if(wood && prepare(p))return;
        if(wood && logs>=8){phase="need more supplies";return;}
        if(!wood){
            List<Block> visible=faces(p);
            if(!visible.isEmpty()){
                base=visible.contains(selected)?selected:visible.get(0);
                selected=null;aim(base);phase="approaching rock";return;
            }
            if(coalFirst && seek(p,false,true))return;
        }
        if(!seek(p,wood,false)){
            waitAt(wood?"No safe tree nearby":"No safe rock nearby");
            if(System.currentTimeMillis()>retry){skipped.clear();retry=System.currentTimeMillis()+30000;}
            delay=24;
        }
    }
}
