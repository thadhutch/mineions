package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

/** Track hostile shots and actual creeper drops. No generated items or simulated damage. */
final class CombatReflexes implements Listener {
    private final Mineions plugin;
    private final Set<AbstractArrow> shots=new HashSet<>();
    private final Map<UUID,Integer> blocking=new HashMap<>();
    private final Map<UUID,Recovery> loot=new HashMap<>();
    private record Recovery(Location at,int expires,Work route){}
    CombatReflexes(Mineions plugin){this.plugin=plugin;}

    @EventHandler(ignoreCancelled=true,priority=EventPriority.MONITOR)
    public void fired(ProjectileLaunchEvent e){
        if(e.getEntity() instanceof AbstractArrow arrow && arrow.getShooter() instanceof Enemy)
            shots.add(arrow);
    }
    // Check only tracked enemy shots. Project a short arc with drag and gravity
    // against the player's expanded body before interrupting another action.
    private static int impact(AbstractArrow arrow,Player p){
        if(arrow.getWorld()!=p.getWorld() || !arrow.isValid())return 0;
        Vector v=arrow.getVelocity(),pos=arrow.getLocation().toVector();
        if(v.lengthSquared()<.01 || pos.distanceSquared(p.getLocation().toVector())>32*32)return 0;
        var box=p.getBoundingBox().expand(.45);
        for(int tick=1;tick<=14;tick++){
            if(box.rayTrace(pos,v,v.length())!=null)return tick;
            pos.add(v);
            v.multiply(.99);
            if(arrow.hasGravity())v.setY(v.getY()-.05);
        }
        return 0;
    }
    void tick(){
        int now=Bukkit.getCurrentTick();
        blocking.values().removeIf(t->t<now);
        shots.removeIf(a->!a.isValid()||a.isInBlock()||a.getTicksLived()>60);
        if(shots.isEmpty())return;
        for(String name:List.of("Alder","Willow")){
            Player p=plugin.bot(name);
            if(p==null || plugin.blastDanger(name) || p.getInventory().getItemInOffHand().getType()!=Material.SHIELD ||
                    p.hasCooldown(Material.SHIELD))continue;
            int first=15;
            AbstractArrow closest=null;
            for(var arrow:shots){
                int ticks=impact(arrow,p);
                if(ticks>0 && ticks<first){first=ticks;closest=arrow;}
            }
            if(closest==null)continue;
            Vector incoming=closest.getVelocity().multiply(-1);
            Location facing=p.getEyeLocation().setDirection(incoming);
            p.setRotation(facing.getYaw(),facing.getPitch());
            if(p.hasActiveItem() && p.getActiveItem().getType()!=Material.SHIELD)p.clearActiveItem();
            if(!p.hasActiveItem())p.startUsingItem(EquipmentSlot.OFF_HAND);
            blocking.put(p.getUniqueId(),now+2);
        }
    }
    boolean guarding(Player p){return blocking.containsKey(p.getUniqueId());}

    @EventHandler(priority=EventPriority.MONITOR)
    public void killed(EntityDeathEvent event){
        if(!(event.getEntity() instanceof Creeper c) || event.isCancelled())return;
        if(c.getKiller()==null)return;
        Player killer=c.getKiller();
        for(String n:List.of("Alder","Willow"))if(killer.equals(plugin.bot(n))){
            int count=event.getDrops().stream().filter(s->s.getType()==Material.GUNPOWDER).mapToInt(s->s.getAmount()).sum();
            plugin.getLogger().info(n+" defeated creeper at "+plugin.coords(c.getLocation())+" dropped "+count+" gunpowder");
            if(count==0)return;
            clear(killer);
            loot.put(killer.getUniqueId(),new Recovery(c.getLocation(),Bukkit.getCurrentTick()+220,new Work(plugin,n)));
        }
    }
    void clear(Player p){
        var r=loot.remove(p.getUniqueId());
        if(r!=null)r.route.release();
    }
    boolean looting(Player p){return loot.containsKey(p.getUniqueId());}
    boolean recoveringDrop(Player p,Item item){
        var r=loot.get(p.getUniqueId());
        return r!=null && Bukkit.getCurrentTick()<r.expires && r.at.getWorld()==item.getWorld() &&
            r.at.distanceSquared(item.getLocation())<=16;
    }
    boolean collect(Player p){
        var r=loot.get(p.getUniqueId());
        if(r==null)return false;
        if(Bukkit.getCurrentTick()<r.expires && p.getWorld()==r.at.getWorld() &&
           p.getLocation().distanceSquared(r.at)<100 && p.getHealth()>=14 && p.getFoodLevel()>12 &&
           p.getFireTicks()<=0 && !p.isInWater() && (p.getInventory().firstEmpty()>=0 ||
           p.getInventory().contains(Material.GUNPOWDER))){
            for(var entity:p.getNearbyEntities(9,4,9)){
                if(!(entity instanceof Item i) || i.getItemStack().getType()!=Material.GUNPOWDER ||
                   i.getLocation().distanceSquared(r.at)>16 || i.getOwner()!=null && !i.getOwner().equals(p.getUniqueId()) ||
                   !Work.safe(i.getLocation().getBlock()))continue;
                if(r.route.approach(p,i.getLocation().getBlock(),.7))return true;
            }
        }
        clear(p);
        return false;
    }
}
