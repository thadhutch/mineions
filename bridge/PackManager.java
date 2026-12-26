package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import static org.bukkit.Material.*;

/** Main-thread housekeeping. Never handles armor slots, the offhand or a crafting grid. */
final class PackManager {
    private static final String LEFT="mineions_discard";
    private static final Set<Material> ROCK=EnumSet.of(COBBLESTONE,COBBLED_DEEPSLATE);
    private static final List<Material> BULK=List.of(GRAVEL,ANDESITE,DIORITE,GRANITE,TUFF,DIRT,COBBLESTONE,COBBLED_DEEPSLATE);
    private static final int KEEP=128, PICKUP_LIMIT=192, LOW=2, TARGET=4;
    private int next;
    private boolean clearing;
    private String last="";

    private static boolean plain(ItemStack s){return s!=null && !s.isEmpty() && !s.hasItemMeta();}
    private static int stone(ItemStack[] slots){
        int n=0;
        for(var s:slots)if(plain(s) && ROCK.contains(s.getType()))n+=s.getAmount();
        return n;
    }
    static boolean ignore(Player p,Item item){
        if(item.getScoreboardTags().contains(LEFT))return true;
        var s=item.getItemStack();
        return ROCK.contains(s.getType()) && plain(s) && stone(p.getInventory().getStorageContents())>=PICKUP_LIMIT;
    }
    static void mark(Item item){item.addScoreboardTag(LEFT);}
    static int free(PlayerInventory inv){
        int empty=0;
        for(var s:inv.getStorageContents())if(s==null || s.isEmpty())empty++;
        return empty;
    }
    void describe(Player p,JsonObject q){
        var pack=new JsonObject();
        pack.addProperty("freeSlots",free(p.getInventory()));
        pack.addProperty("buildingStone",stone(p.getInventory().getStorageContents()));
        pack.addProperty("reserve",KEEP);
        if(!last.isEmpty())pack.addProperty("lastCleanup",last);
        q.add("pack",pack);
    }
    // Consolidate into the held stack first, then the hotbar, then the backpack.
    private static void organize(Player p){
        var inv=p.getInventory();
        int held=inv.getHeldItemSlot();
        var slots=inv.getStorageContents();
        boolean changed=false;
        var partial=new EnumMap<Material,Integer>(Material.class);
        for(int j=-1;j<slots.length;j++){
            if(j==held)continue;
            int i=j<0?held:j;
            var s=slots[i];
            if(!plain(s) || s.getAmount()>=s.getMaxStackSize())continue;
            var dest=partial.get(s.getType());
            if(dest!=null && slots[dest].isSimilar(s)){
                int move=Math.min(s.getAmount(),s.getMaxStackSize()-slots[dest].getAmount());
                slots[dest]=slots[dest].asQuantity(slots[dest].getAmount()+move);
                slots[i]=move==s.getAmount()?null:s.asQuantity(s.getAmount()-move);
                changed=true;
                if(slots[dest].getAmount()==s.getMaxStackSize())partial.remove(s.getType());
            }
            if(slots[i]!=null)partial.put(s.getType(),i);
        }
        // Keep existing hotbar choices when possible. Fill missing roles without
        // changing the selected slot or swapping out custom items.
        Set<Integer> keep=new LinkedHashSet<>();
        keep.add(held);
        for(String kind:List.of("SWORD","PICKAXE","SHOVEL","AXE")){
            int i=Equipment.best(p,kind);
            if(i>=0)keep.add(i);
        }
        for(var group:List.<java.util.function.Predicate<Material>>of(
                m->m==TORCH,ROCK::contains,m->Mineions.FOOD.contains(m.name()))){
            for(int i=0;i<slots.length;i++){
                var s=slots[i];
                if(plain(s) && group.test(s.getType())){
                    keep.add(i);break;
                }
            }
        }
        boolean[] pinned=new boolean[9];
        for(int i:keep)if(i<9)pinned[i]=true;
        for(int i:keep)if(i>=9){
            int into=-1;
            for(int j=0;j<9;j++)if(!pinned[j]){
                if(slots[j]==null){into=j;break;}
                if(into<0 && plain(slots[j]))into=j;
            }
            if(into<0)break;
            var temp=slots[into];slots[into]=slots[i];slots[i]=temp;
            pinned[into]=true;changed=true;
        }
        if(changed)inv.setStorageContents(slots);
    }

    private static Inventory pantry(Mineions plugin,Player p){
        var loc=plugin.getConfig().getLocation("homestead.chest");
        if(loc==null || !loc.isWorldLoaded() || loc.getWorld()!=p.getWorld() ||
           p.getEyeLocation().distanceSquared(loc.toCenterLocation())>4.5*4.5)return null;
        var box=plugin.homestead.pantry(loc);
        if(box==null || !box.getBlockInventory().getViewers().isEmpty() || !Homestead.visible(p,loc))return null;
        return box.getBlockInventory();
    }
    void tick(Mineions plugin,String name,Player p,boolean allowSurplus){
        int now=Bukkit.getCurrentTick();
        if(now<next || p.getGameMode()!=GameMode.SURVIVAL || p.hasActiveItem())return;
        next=now+40;
        organize(p);
        var bag=p.getInventory();
        int empty=free(bag);
        if(empty<=LOW)clearing=true;
        if(empty>=TARGET)clearing=false;
        if(!allowSurplus || !p.isOnGround() || p.getFireTicks()>0 || p.getHealth()<14 ||
           !Work.safe(p.getLocation().getBlock()))return;
        Inventory box=pantry(plugin,p);
        if(box==null && !clearing)return;
        // Limit the pantry footprint of common excavation waste to six stacks.
        int room=6*64;
        if(box!=null)for(var s:box.getStorageContents())
            if(plain(s) && BULK.contains(s.getType()))room-=s.getAmount();
        int extra=stone(bag.getStorageContents())-KEEP;
        int stored=0,dropped=0;
        for(Material m:BULK){
            int surplus=extra;
            if(!ROCK.contains(m)){
                surplus=m==DIRT?-32:0;
                for(var s:bag.getStorageContents())if(plain(s) && s.getType()==m)surplus+=s.getAmount();
            }
            if(surplus<=0)continue;
            // Empty smaller stacks first. Never throw away part of a stack
            // when doing so would not actually free a slot.
            List<Integer> candidates=new ArrayList<>();
            for(int i=0;i<36;i++){
                var s=bag.getItem(i);
                if(i!=bag.getHeldItemSlot() && plain(s) && s.getType()==m)candidates.add(i);
            }
            candidates.sort(Comparator.comparingInt(i->bag.getItem(i).getAmount()));
            for(int i:candidates){
                var s=bag.getItem(i);
                if(surplus<=0)break;
                int count=s.getAmount();
                if(box!=null && room>0){
                    int n=Math.min(count,Math.min(room,surplus));
                    var remainder=box.addItem(s.asQuantity(n)).get(0);
                    int sent=n-(remainder==null?0:remainder.getAmount());
                    if(sent>0){
                        count-=sent;stored+=sent;room-=sent;surplus-=sent;
                        if(ROCK.contains(m))extra-=sent;
                        bag.setItem(i,count==0?null:s.asQuantity(count));
                        if(count==0)empty++;
                    }
                }
                if(count>0 && clearing && empty<TARGET && count<=surplus){
                    Item item=p.dropItem(i,count);
                    if(item==null || !item.isValid())continue;
                    mark(item);
                    dropped+=count;surplus-=count;
                    if(ROCK.contains(m))extra-=count;
                    if(bag.getItem(i)==null)empty++;
                }
            }
        }
        if(empty>=TARGET)clearing=false;
        if(stored+dropped>0){
            last="Stored "+stored+", dropped "+dropped+" surplus blocks";
            plugin.getLogger().info(name+" "+last+" ("+free(bag)+" free slots)");
        }
    }
}
