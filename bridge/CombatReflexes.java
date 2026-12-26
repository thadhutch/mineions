package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

/** Track hostile shots and actual mob drops. No generated items or simulated damage. */
final class CombatReflexes implements Listener {
    private final Mineions plugin;
    private final Set<AbstractArrow> shots=new HashSet<>();
    private final Map<UUID,Integer> blocking=new HashMap<>();
    private final Map<UUID,Recovery> loot=new HashMap<>();
    private record Drop(Item item,Location at,int expires){}
    private record Recovery(List<Drop> drops,Work route){}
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
        if(event.isCancelled() || !(event.getEntity() instanceof Mob mob))return;
        Player killer=mob.getKiller();
        if(killer==null)return;
        for(String n:List.of("Alder","Willow"))if(killer.equals(plugin.bot(n))){
            Location at=mob.getLocation();
            if(mob instanceof Creeper){
                int count=event.getDrops().stream().filter(s->s.getType()==Material.GUNPOWDER).mapToInt(s->s.getAmount()).sum();
                plugin.getLogger().info(n+" defeated creeper at "+plugin.coords(at)+" dropped "+count+" gunpowder");
            }
            var expected=event.getDrops().stream().filter(s->!s.isEmpty()).map(s->s.clone()).toList();
            if(expected.isEmpty())return;
            // Paper spawns the drops after the death event. Track the new entities
            // once, so later items thrown at the same spot cannot become targets.
            Bukkit.getScheduler().runTask(plugin,()->{
                if(!killer.isValid() || killer.isDead() || !killer.equals(plugin.bot(n)) ||
                   killer.getWorld()!=at.getWorld() || killer.getLocation().distanceSquared(at)>=100)return;
                var remaining=new ArrayList<>(expected);
                for(Item item:at.getNearbyEntitiesByType(Item.class,1.5)){
                    if(item.getTicksLived()>2 || item.getThrower()!=null || !eligible(killer,item))continue;
                    var match=remaining.stream().filter(s->s.isSimilar(item.getItemStack())).findFirst();
                    if(match.isEmpty())continue;
                    remaining.remove(match.get());
                    var r=loot.computeIfAbsent(killer.getUniqueId(),id->new Recovery(new ArrayList<>(),new Work(plugin,n)));
                    r.drops.add(new Drop(item,at,Bukkit.getCurrentTick()+220));
                }
            });
        }
    }
    private static boolean eligible(Player p,Item item){
        if(!item.isValid() || PackManager.ignore(p,item) ||
            item.getOwner()!=null && !item.getOwner().equals(p.getUniqueId()))return false;
        var stack=item.getItemStack();
        var bag=p.getInventory();
        for(var held:bag.getStorageContents()){
            if(held!=null && held.isSimilar(stack) && held.getAmount()<held.getMaxStackSize())return true;
        }
        // Leave space for tools and supplies. Avoid filling the pack with
        // duplicate damaged bows or extra stacks of low-value drops.
        return switch(stack.getType()){
            case ROTTEN_FLESH,SPIDER_EYE,BOW,CROSSBOW -> PackManager.free(bag)>2 && !bag.contains(stack.getType());
            default -> bag.firstEmpty()>=0;
        };
    }
    void clear(Player p){
        var r=loot.remove(p.getUniqueId());
        if(r!=null)r.route.release();
    }
    boolean looting(Player p){return loot.containsKey(p.getUniqueId());}
    private static boolean nearby(Player p,Drop d){
        return Bukkit.getCurrentTick()<d.expires && p.getWorld()==d.at.getWorld() &&
            d.item.getWorld()==d.at.getWorld() && d.item.getLocation().distanceSquared(d.at)<=16 &&
            p.getLocation().distanceSquared(d.at)<100 && eligible(p,d.item);
    }
    boolean recoveringDrop(Player p,Item item){
        var r=loot.get(p.getUniqueId());
        return r!=null && r.drops.stream().anyMatch(d->d.item.equals(item) && nearby(p,d));
    }
    boolean collect(Player p){
        var r=loot.get(p.getUniqueId());
        if(r==null)return false;
        if(p.getHealth()>=14 && p.getFoodLevel()>12 && p.getFireTicks()<=0 && !p.isInWater()){
            r.drops.removeIf(d->!nearby(p,d));
            r.drops.sort(Comparator.comparingDouble(d->p.getLocation().distanceSquared(d.item.getLocation())));
            for(var d:r.drops){
                var block=d.item.getLocation().getBlock();
                if(Work.safe(block) && r.route.approach(p,block,.7))return true;
            }
        }
        clear(p);
        return false;
    }
}
