package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.*;
import org.bukkit.util.Vector;

/** Interrupt work during ranged fire. Prefer nearby terrain, then at most one
 * inventory-backed two-block screen. A screen is an ordinary, reopenable seal. */
final class Defense {
    private static final List<BlockFace> SIDES=List.of(BlockFace.NORTH,BlockFace.EAST,BlockFace.SOUTH,BlockFace.WEST);
    private final Mineions plugin;
    private final String name;
    private final TerrainActions terrain;
    private Enemy shooter;
    private Block refuge,wall;
    private Work moving;
    private long searchAfter,buildAfter,holdUntil,moveUntil;
    private String status="";

    Defense(Mineions plugin,String name){
        this.plugin=plugin;this.name=name;
        terrain=new TerrainActions(plugin,name);
    }
    static boolean ranged(Enemy enemy){
        if(enemy instanceof Witch || enemy instanceof Pillager)return true;
        var equipment=enemy.getEquipment();
        if(equipment==null)return false;
        return switch(equipment.getItemInMainHand().getType()){
            case BOW,CROSSBOW,TRIDENT -> true;
            default -> false;
        };
    }
    String status(){return status;}
    private void stop(){
        if(moving!=null)moving.release();
        moving=null;refuge=null;wall=null;terrain.reset();
    }
    void reset(){
        endEscape();
        stop();
        shooter=null;status="";holdUntil=searchAfter=0;
    }

    private static boolean screened(Location eye,Location feet){
        for(double y:new double[]{1.62,.85}){
            Vector ray=feet.clone().add(0,y,0).subtract(eye).toVector();
            if(ray.lengthSquared()<1 || eye.getWorld().rayTraceBlocks(eye,ray,ray.length(),
                    FluidCollisionMode.NEVER,true)==null)return false;
        }
        return true;
    }
    private static boolean loaded(Block b){
        World w=b.getWorld();
        if(b.getY()<=w.getMinHeight()+1 || b.getY()>=w.getMaxHeight()-3 ||
           !w.getWorldBorder().isInside(b.getLocation()))return false;
        for(int x:new int[]{-1,1})for(int z:new int[]{-1,1})
            if(!w.isChunkLoaded((b.getX()+x)>>4,(b.getZ()+z)>>4))return false;
        return true;
    }
    private static Location center(Block b){return b.getLocation().add(.5,0,.5);}

    // A short lateral step behind a corner beats running four blocks in clear view.
    // Search only connected, safe footing, without permission to dig or bridge.
    private static Block refuge(Block feet,Location enemy){
        var frontier=new ArrayDeque<Block>();
        var seen=new HashSet<Block>();
        frontier.add(feet);seen.add(feet);
        double minimum=Math.max(3,center(feet).distance(enemy)-1);
        for(int depth=0;depth<4;depth++){
            for(int i=frontier.size();i>0;i--){
                Block at=frontier.removeFirst();
                for(BlockFace face:SIDES){
                    Block b=at.getRelative(face);
                    if(!seen.add(b) || !loaded(b) || !Work.safe(b) || center(b).distance(enemy)<minimum)continue;
                    if(screened(enemy,center(b)))return b;
                    frontier.addLast(b);
                }
            }
        }
        return null;
    }

    // Find a supported column actually intersecting the shot, avoiding the camp,
    // narrow walkways, other builds and workstations. TerrainActions rechecks every edit.
    private Block screen(Player p,Location eye){
        Location here=p.getLocation();
        Vector ray=eye.toVector().subtract(here.toVector());
        double range=Math.hypot(ray.getX(),ray.getZ());
        if(range<3)return null;
        Block last=null;
        for(double d=1;d<Math.min(3.3,range-1);d+=.25){
            double f=d/range;
            Location along=here.clone().add(ray.getX()*f,0,ray.getZ()*f);
            Block b=along.getBlock();
            if(b.equals(last) || b.equals(here.getBlock()) || !loaded(b))continue;
            if(Math.abs(along.getX()-b.getX()-.5)>.38 || Math.abs(along.getZ()-b.getZ()-.5)>.38 ||
                here.getY()+1.62*(1-f)+ray.getY()*f>=b.getY()+1.98)continue;
            last=b;
            Block top=b.getRelative(BlockFace.UP);
            if(!b.getType().isAir() || !top.getType().isAir() || !Work.safe(b) ||
                plugin.placed(b) || plugin.placed(top) || plugin.camp(b) || plugin.camp(top) ||
                plugin.reserved(b) || plugin.reserved(top) || Trail.passage(b))continue;
            return b;
        }
        return null;
    }
    private boolean build(Player p,Work w,long now){
        Block b=wall;
        var seal=new JsonObject();
        seal.addProperty("action","seal_entrance");
        JsonArray xyz=new JsonArray();
        xyz.add(b.getX());xyz.add(b.getY());xyz.add(b.getZ());
        seal.add("position",xyz);
        String result=terrain.tick(p,w,seal);
        if(result!=null && !result.startsWith("OK ")){
            buildAfter=now+3000;
            stop();return false;
        }
        status="Building cover from "+shooter.getType();
        if(b.getRelative(BlockFace.UP).getType().isOccluding() || result!=null){
            plugin.getLogger().info(name+" built cover at "+plugin.coords(b.getLocation()));
            buildAfter=now+20000;
            stop();
        }
        return true;
    }

    // A creeper can detonate before the next model turn. Do not chase the ally
    // or follow a cached route toward yesterday's target during a blast escape.
    private Player runner;
    void endEscape(){
        if(runner==null)return;
        runner.setSprinting(false);
        runner=null;
        status="";
    }
    // A strike is allowed only with a clear retreat lane. Never let an Opus
    // reply override fuse state, another player's safety or the attack cooldown.
    private static Vector lane(Player p,Location threat){
        Location at=p.getLocation();
        Vector away=at.toVector().subtract(threat.toVector()).setY(0);
        if(away.lengthSquared()<.01)return null;
        away.normalize();
        for(double turn:new double[]{0,.45,-.45,.85,-.85}){
            Vector dir=away.clone().rotateAroundY(turn);
            boolean clear=true;
            for(int i=1;i<=7;i++){
                Block cell=at.clone().add(dir.clone().multiply(.5*i)).getBlock();
                if(!loaded(cell)||!Work.safe(cell)){clear=false;break;}
            }
            if(clear)return dir;
        }
        return null;
    }
    boolean canHunt(Player p,Creeper c){
        if(c.isPowered() || c.isIgnited() || c.getMaxFuseTicks()<30 ||
           c.getFuseTicks()>6 || p.getHealth()<16 || p.getFoodLevel()<14 ||
           !p.isOnGround() || p.isInWater() || p.getFireTicks()>0 || p.getFreezeTicks()>0 ||
           p.isSneaking() || !p.hasLineOfSight(c) || c.getTarget()!=null && !c.getTarget().getUniqueId().equals(p.getUniqueId()) ||
           !Work.safe(p.getLocation().getBlock()))return false;
        int slot=Equipment.best(p,"SWORD");
        if(slot<0 || Equipment.rank(p.getInventory().getItem(slot).getType(),"SWORD")<4 ||
           Equipment.remaining(p.getInventory().getItem(slot))<6)return false;
        for(Entity e:c.getNearbyEntities(6,5,6))
            if(e instanceof Player && !e.equals(p) || e instanceof Enemy && e!=c)return false;
        return lane(p,c.getLocation())!=null;
    }
    private int retreatUntil;
    private boolean duel(Player p,Creeper c){
        int now=Bukkit.getCurrentTick();
        if(now<retreatUntil)return false;
        Location here=p.getLocation(),there=c.getLocation();
        double distance=here.distance(there);
        if(distance<1.35 || distance>12)return false;
        Equipment.fight(p,c,true);
        if(distance>2.95){
            if(c.getFuseTicks()>0 && distance<6)return false;
            // Let the pursuer cross the last few blocks. Never run into the fuse.
            p.setSprinting(false);
            status="Waiting for creeper to enter sword reach";
            return true;
        }
        if(p.getAttackCooldown()<.95)return false;
        Vector away=lane(p,there);
        if(away==null)return false;
        p.setSprinting(true);
        p.swingMainHand();
        p.attack(c);
        p.setSprinting(false);
        p.setVelocity(away.multiply(.54));
        retreatUntil=now+10;
        status="Struck creeper, backing away";
        return true;
    }

    boolean escape(Player p,Creeper creeper,Work w,boolean fight){
        if(runner!=p){
            reset();
            w.release();
            runner=p;
        }
        if(fight && duel(p,creeper))return true;
        Location here=p.getLocation(), threat=creeper.getLocation();
        double distance=here.distance(threat);
        boolean fuse=creeper.getFuseTicks()>0 || creeper.isIgnited();
        if(screened(creeper.getEyeLocation(),here) || distance>=(creeper.isPowered()?13:9)){
            p.setSprinting(false);
            status="Holding clear of creeper";
            return true;
        }
        // Face the blast with the shield even while backing away. Preserve
        // vertical motion off the ground, including actual explosion knockback.
        if(p.hasActiveItem() && p.getActiveItem().getType()!=Material.SHIELD)p.clearActiveItem();
        boolean shield=p.getInventory().getItemInOffHand().getType()==Material.SHIELD &&
            !p.hasCooldown(Material.SHIELD);
        if(shield && (fuse || distance<6))Equipment.fight(p,creeper,false);
        else Equipment.lower(p);
        if(!p.isOnGround())return true;
        Vector away=here.toVector().subtract(threat.toVector()).setY(0);
        if(away.lengthSquared()<.01)away.setX(1);
        away.normalize();
        Vector best=null;
        double bestScore=0;
        for(double angle:new double[]{0,.45,-.45,.9,-.9,1.35,-1.35,1.57,-1.57}){
            Vector dir=away.clone().rotateAroundY(angle);
            double score=0;
            for(int i=1;i<=6;i++){
                Location at=here.clone().add(dir.clone().multiply(i*.5));
                Block b=at.getBlock();
                if(!loaded(b)||!Work.safe(b))break;
                if(i<3)continue;
                score=at.distance(threat)-distance;
                if(screened(creeper.getEyeLocation(),at)){score+=5;break;}
            }
            if(score>bestScore){bestScore=score;best=dir;}
        }
        if(best==null){
            p.setSprinting(false);
            if(shield)Equipment.fight(p,creeper,false);
            status="Seeking a safe exit from creeper";
            w.evade(p,threat);
        }else{
            boolean sprint=p.getFoodLevel()>6 && !p.hasActiveItem() && !p.isSneaking();
            p.setSprinting(sprint);
            if(!p.hasActiveItem())p.setRotation(here.setDirection(best).getYaw(),0);
            p.setVelocity(best.multiply(sprint?.55:.39));
            status=p.hasActiveItem()?"Shielding from creeper":"Evading creeper";
        }
        return true;
    }

    boolean defend(Player p,Enemy enemy,Work w,String tactic){
        long now=System.currentTimeMillis();
        if(!ranged(enemy) || p.isInWater() || p.getFireTicks()>0 || p.getFreezeTicks()>0 ||
           p.getWorld()!=enemy.getWorld() || !enemy.isValid() || p.getLocation().distanceSquared(enemy.getLocation())<9){
            reset();return false;
        }
        if(shooter!=enemy){
            reset();
            shooter=enemy;
        }
        holdUntil=now+(p.getHealth()<14?10000:3500);
        Location eye=enemy.getEyeLocation();
        if(screened(eye,p.getLocation())){
            stop();
            status="Sheltering from "+enemy.getType();
            return true;
        }
        if(wall!=null){
            Equipment.lower(p);
            if(!p.hasActiveItem() && build(p,w,now))return true;
        }
        Block feet=p.getLocation().getBlock();
        if(refuge!=null && (now>=moveUntil || refuge.equals(feet) || !loaded(refuge) ||
            !Work.safe(refuge) || !screened(eye,center(refuge))))stop();
        if(refuge==null && now>=searchAfter && p.isOnGround()){
            searchAfter=now+1250;
            refuge=refuge(feet,eye);
            moveUntil=now+3500;
        }
        if(refuge!=null){
            Equipment.fight(p,enemy,false);
            moving=w;
            if(w.walkToSite(p,refuge)){
                status="Moving behind cover from "+enemy.getType();
                return true;
            }
            stop();
        }
        boolean targeted=enemy instanceof Mob mob && p.equals(mob.getTarget());
        if(now>=buildAfter && p.isOnGround() &&
           (targeted || p.getHealth()<14 || tactic.equals("cover") || tactic.equals("retreat"))){
            wall=screen(p,eye);
            if(wall!=null){
                // A raised shield must not permanently lock the bot out of placing cover.
                Equipment.lower(p);
                if(!p.hasActiveItem() && build(p,w,now))return true;
            }else buildAfter=now+1000;
        }
        status="";
        return false; // keep the existing combat reflexes available
    }

    // Do not walk straight back to the furnace on the first tick out of sight.
    // Called after eating so a wounded companion can replenish while under cover.
    boolean recovering(Player p){
        if(shooter==null)return false;
        long now=System.currentTimeMillis();
        if(!shooter.isValid() || p.getWorld()!=shooter.getWorld() || p.getFireTicks()>0 || p.isInWater() ||
           p.getFreezeTicks()>0 || p.getLocation().distanceSquared(shooter.getLocation())>20*20 ||
           now>=holdUntil+10000 || now>=holdUntil && (p.getHealth()>=14 ||
                !screened(shooter.getEyeLocation(),p.getLocation()))){
            reset();return false;
        }
        stop();
        status="Taking cover from "+shooter.getType();
        return true;
    }
}
