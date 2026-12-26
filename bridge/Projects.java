package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shared shelter plan and individual scouting trips, driven on the main server tick. */
final class Projects {
    private final Mineions plugin;
    private final Map<String,Trip> trips=new HashMap<>();
    private final Map<String,String> notes=new HashMap<>();
    private Block origin;
    private final List<Block> plan=new ArrayList<>();

    private static final class Trip {
        Block home,goal;
        int tries,visits,age,stall,attempts;
        double best=Double.MAX_VALUE;
        boolean returning;
        final Set<String> findings=new LinkedHashSet<>();
        void aim(Block b){goal=b;best=Double.MAX_VALUE;stall=0;}
        boolean stalled(Player p){
            double d=p.getLocation().distanceSquared(center(goal));
            if(d+.25<best){best=d;stall=0;}
            return ++stall>48;
        }
    }
    Projects(Mineions plugin){this.plugin=plugin;}
    void reset(String name){trips.remove(name);notes.remove(name);}
    void observe(String name,Player p,JsonObject q){
        if(notes.containsKey(name))q.addProperty("project",notes.get(name));
        Trip t=trips.get(name);
        if(t!=null && t.goal!=null)q.addProperty("waypoint",xyz(t.goal));
        if(t!=null && !t.findings.isEmpty())q.addProperty("findings",String.join(", ",t.findings));
    }
    private void progress(String name,String message){
        notes.put(name,message);plugin.progress(name,message);
    }
    private boolean complete(String name,String message){
        reset(name);plugin.complete(name,message);return true;
    }
    private boolean finish(String name,String message){
        reset(name);plugin.finish(name,message);return true;
    }
    private static Location center(Block b){return b.getLocation().add(.5,0,.5);}
    private static String xyz(Block b){return b.getX()+" "+b.getY()+" "+b.getZ();}
    private static boolean loaded(Block b){return b.getWorld().isChunkLoaded(b.getX()>>4,b.getZ()>>4);}
    boolean tick(String name,Player p,Work w,String job){
        if(!"build".equals(job)&&!"explore".equals(job))return false;
        Trip t=trips.computeIfAbsent(name,k->new Trip());
        t.age++;
        if("build".equals(job))return build(name,p,w,t);
        return explore(name,p,w,t);
    }

    // One persistent 4x4 footprint. The south-facing entrance stays two blocks tall.
    private void blueprint(Block b){
        origin=b;plan.clear();
        // Corners precede straight walls so each remains visible from the inside.
        for(int y=0;y<=2;y++)for(int edges=2;edges>=0;edges--){
            for(int z=0;z<4;z++)for(int x=0;x<4;x++){
                if((x==0||x==3?1:0)+(z==0||z==3?1:0)!=edges)continue;
                if(y<2 && (x==1 && z==3 || edges==0))continue;
                plan.add(b.getRelative(x,y,z));
            }
        }
    }
    private void restore(){
        if(origin!=null||!plugin.getConfig().contains("shelter.world"))return;
        String world=plugin.getConfig().getString("shelter.world");
        List<Integer> at=plugin.getConfig().getIntegerList("shelter.origin");
        if(world!=null && at.size()==3 && Bukkit.getWorld(world)!=null)
            blueprint(Bukkit.getWorld(world).getBlockAt(at.get(0),at.get(1),at.get(2)));
    }
    boolean reserved(Block b){
        restore();
        if(origin==null || b.getWorld()!=origin.getWorld())return false;
        int x=b.getX()-origin.getX(),z=b.getZ()-origin.getZ(),y=b.getY()-origin.getY();
        return y>=-1 && y<=3 && x>=0 && x<4 && z>=0 && (z<4 || x==1 && z<=5);
    }
    private boolean vacant(Block b){
        if(!loaded(b)||plugin.reserved(b)||plugin.camp(b)||!b.getType().isAir()||b.getLightFromSky()<12)return false;
        Block floor=b.getRelative(0,-1,0);
        switch(floor.getType()){
            case GRASS_BLOCK,DIRT,STONE,ANDESITE,GRANITE,DIORITE,COARSE_DIRT,PODZOL -> {}
            default -> {return false;}
        }
        if(plugin.placed(floor)||plugin.camp(floor)||!Work.safe(b))return false;
        for(int y=0;y<=2;y++){
            Block a=b.getRelative(0,y,0);
            if(!a.getType().isAir()||plugin.placed(a)||plugin.camp(a))return false;
        }
        return true;
    }
    private boolean findSite(Block start,Player p,Work w,Trip t){
        // Scan a bounded slice each tick, nearest first. Check access before reserving.
        for(int i=0;i<24 && t.tries<625;i++){
            int n=t.tries++,r=(int)Math.ceil((Math.sqrt(n+1)-1)/2);
            int side=2*r,k=n-(side-1)*(side-1);
            int dx=r==0?0:k<side?k-r:k<2*side?r:k<3*side?2*side+r-k:-r;
            int dz=r==0?0:k<side?-r:k<2*side?k-side-r:k<3*side?r:4*side-k-r;
            for(int dy:new int[]{0,1,-1,2,-2,3,-3}){
                Block at=start.getRelative(dx-1,dy,dz-1);
                if(!vacant(at)||!vacant(at.getRelative(1,0,4))||!vacant(at.getRelative(1,0,5)))continue;
                boolean ok=true;
                for(int x=0;x<4 && ok;x++)for(int z=0;z<4 && ok;z++)ok=vacant(at.getRelative(x,0,z));
                if(!ok || !w.approach(p,at.getRelative(1,0,1),.7))continue;
                blueprint(at);
                plugin.getConfig().set("shelter.world",at.getWorld().getName());
                plugin.getConfig().set("shelter.origin",List.of(at.getX(),at.getY(),at.getZ()));
                plugin.saveConfig();return true;
            }
        }
        return false;
    }
    private static boolean masonry(Material m){return m==Material.COBBLESTONE||m==Material.COBBLED_DEEPSLATE;}
    private boolean build(String name,Player p,Work w,Trip t){
        restore();
        if(t.age>2400)return finish(name,"I'll pause construction and keep the plan for later.");
        if(origin!=null && p.getWorld()!=origin.getWorld())return finish(name,"The shelter is in another world.");
        Location home=plugin.home();
        if(t.home==null)t.home=home!=null && home.getWorld()==p.getWorld()?home.getBlock():p.getLocation().getBlock();
        if(origin==null){
            if(t.home.getWorld()!=p.getWorld())return finish(name,"I lost the route to the building site.");
            if(p.getLocation().distanceSquared(center(t.home))>100){
                if(t.goal==null)t.aim(t.home);
                if(t.stalled(p)||!w.approach(p,t.home,4))return finish(name,"I can't safely reach the building area.");
                progress(name,"returning to look for a building site");return true;
            }
            progress(name,"looking for flat, unoccupied ground");
            if(!findSite(t.home,p,w,t)){
                if(t.tries>=625)return finish(name,"I couldn't find a clear 4 by 4 plot with a safe entrance here.");
                return true;
            }
        }
        Block door=origin.getRelative(1,0,4);
        if(!loaded(origin)||!loaded(origin.getRelative(3,0,5)))return finish(name,"The shelter is out of range at "+xyz(door)+".");
        Block next=null;
        int missing=0;
        for(Block b:plan){
            if(masonry(b.getType()))continue;
            if(!b.getType().isAir()||plugin.camp(b)||plugin.placed(b))
                return finish(name,"Something is in the way at "+xyz(b)+". I'll leave it alone.");
            missing++;if(next==null)next=b;
        }
        if(next==null){
            if(!Work.safe(door)||!Work.safe(origin.getRelative(1,0,3)))return finish(name,"The shelter entrance is blocked at "+xyz(door)+".");
            plugin.setHome(center(door));
            return complete(name,"The shelter is ready. The open entrance is at "+xyz(door)+".");
        }
        int stock=0;
        for(ItemStack s:p.getInventory().getStorageContents())if(s!=null && masonry(s.getType()))stock+=s.getAmount();
        if(stock<missing){
            progress(name,"gathering "+(missing-stock)+" more cobblestone for shelter at "+xyz(door));
            t.aim(null);
            if(!w.gatherStone(p))return finish(name,"I need "+(missing-stock)+" more cobblestone to build at "+xyz(door)+".");
            return true;
        }
        progress(name,"building shelter at "+xyz(door)+" ("+(plan.size()-missing)+"/"+plan.size()+")");
        // Stand across from the roof edge so the sight line clears the wall below.
        // Try all four interior positions if an actor or another block obstructs it.
        int x=next.getX()-origin.getX(),z=next.getZ()-origin.getZ();
        if(next.getY()==origin.getY()+2){
            if(x==0||x==3)x=3-x;
            if(z==0||z==3)z=3-z;
        }
        x=Math.clamp(x,1,2);z=Math.clamp(z,1,2);
        Block stand=origin.getRelative((t.attempts&1)==0?x:3-x,0,(t.attempts&2)==0?z:3-z);
        if(!stand.equals(t.goal))t.aim(stand);
        if(t.attempts>=8 || t.stalled(p) || !Work.safe(stand) || !w.approach(p,stand,.7))
            return finish(name,"I can't safely reach the next block at "+xyz(next)+". I'll keep the plan.");
        if(!p.getLocation().getBlock().equals(stand))return true;
        Material m=p.getInventory().contains(Material.COBBLESTONE)?Material.COBBLESTONE:Material.COBBLED_DEEPSLATE;
        if(plugin.placeOwned(p,next,m)){t.aim(null);t.attempts=0;}
        else t.attempts++;
        return true;
    }

    private boolean explore(String name,Player p,Work w,Trip t){
        if(t.home==null){
            Location h=plugin.home();
            t.home=h!=null && h.getWorld()==p.getWorld()?h.getBlock():p.getLocation().getBlock();
        }
        if(t.home.getWorld()!=p.getWorld())return finish(name,"I lost my scouting route after changing worlds.");
        long time=p.getWorld().getTime();
        if(!t.returning && (t.visits>=3 || t.tries>=12 || t.age>400 || p.getHealth()<14 ||
            p.getFoodLevel()<=12 || time>=11500 && time<23500)){
            t.returning=true;t.aim(t.home);
        }
        if(t.returning){
            progress(name,"returning from patrol to "+xyz(t.home));
            if(p.getLocation().distanceSquared(center(t.home))<=9)
                return complete(name,"Back from patrol. "+(t.findings.isEmpty()?"No resources spotted.":"I saw "+String.join(", ",t.findings)+"."));
            if(t.stalled(p)||!w.approach(p,t.home,2.5))
                return finish(name,"No safe route home from "+xyz(p.getLocation().getBlock())+".");
            return true;
        }
        if(t.goal==null){
            double angle=Math.toRadians(name.hashCode()%360+71*t.tries++);
            int r=12+t.tries%4*3;
            Block aim=t.home.getRelative((int)Math.round(r*Math.sin(angle)),0,(int)Math.round(r*Math.cos(angle)));
            if(!loaded(aim))return true;
            for(int dy=0;dy<=7 && t.goal==null;dy++)for(int sign:new int[]{1,-1}){
                Block b=aim.getRelative(0,dy*sign,0);
                if(!plugin.camp(b)&&Work.safe(b)&&b.getLightFromSky()>7){t.aim(b);break;}
            }
            if(t.goal==null)return true;
        }
        progress(name,"scouting "+xyz(t.goal)+" on patrol "+(t.visits+1)+"/3");
        if(p.getLocation().distanceSquared(center(t.goal))<=6.25){
            inspect(p,t);t.visits++;t.aim(null);
        }else if(t.stalled(p)||!w.approach(p,t.goal,2))t.aim(null);
        return true;
    }
    private void inspect(Player p,Trip t){
        // Only report exposed blocks hit by an unobstructed ray from the scout.
        Location eye=p.getEyeLocation();
        for(int pitch:new int[]{0,25,-20,45})for(int yaw=0;yaw<360;yaw+=15){
            Location sight=eye.clone();sight.setYaw(yaw);sight.setPitch(pitch);
            var hit=p.getWorld().rayTraceBlocks(eye,sight.getDirection(),9,FluidCollisionMode.ALWAYS,false);
            if(hit==null||hit.getHitBlock()==null)continue;
            Block b=hit.getHitBlock();
            Material m=b.getType();
            String resource=switch(m){
                case IRON_ORE,DEEPSLATE_IRON_ORE -> "iron";
                case COAL_ORE,DEEPSLATE_COAL_ORE -> "coal";
                case WATER -> "water";
                case LAVA -> "lava";
                case SWEET_BERRY_BUSH -> "berries";
                default -> Tag.LOGS.isTagged(m)?"trees":null;
            };
            if(resource!=null && t.findings.stream().noneMatch(s->s.startsWith(resource+" ")))
                t.findings.add(resource+" at "+xyz(b));
        }
    }
}
