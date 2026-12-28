package world.mineions;

import com.google.gson.JsonObject;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.recipe.CookingBookCategory;
import static org.bukkit.Material.*;

/** Inventory operations run on the server thread. Only vanilla furnaces make outputs. */
final class ItemActions {
    private final Mineions plugin;
    private final String name;
    private final Gear kitchen;
    private int ticks;
    private FurnaceRecipe recipe;
    private boolean loaded;

    ItemActions(Mineions plugin,String name){
        this.plugin=plugin;
        this.name=name;
        kitchen=new Gear(plugin,name,true);
    }
    void reset(){ticks=0;recipe=null;loaded=false;}

    String tick(Player p,Work w,JsonObject step){
        String action=step.get("action").getAsString();
        if(action.equals("inspect_container"))return pantry(p,step,action,null,0);
        Material type=Material.getMaterial(step.get("item").getAsString());
        if(type==null || !type.isItem() || type.isAir())return "Unknown inventory material";
        if(action.equals("equip"))return equip(p,type);
        int n=step.get("count").getAsInt();
        if(n<1 || n>16)return "Item count out of range";
        return switch(action){
            case "drop_item" -> drop(p,type,n);
            case "withdraw","deposit" -> pantry(p,step,action,type,n);
            case "smelt","cook" -> process(p,w,type,n,action.equals("cook"));
            default -> "Unsupported inventory action";
        };
    }
    private static int amount(ItemStack s){return s==null || s.isEmpty()?0:s.getAmount();}
    private static int room(Inventory inv,Material type){
        int free=0,limit=Math.min(type.getMaxStackSize(),inv.getMaxStackSize());
        for(ItemStack s:inv.getStorageContents()){
            if(amount(s)==0)free+=limit;
            else if(s.getType()==type && !s.hasItemMeta())free+=Math.max(0,limit-s.getAmount());
        }
        return free;
    }
    private static String equip(Player p,Material type){
        PlayerInventory bag=p.getInventory();
        EquipmentSlot slot=type==SHIELD?EquipmentSlot.OFF_HAND:type.getEquipmentSlot();
        if(!slot.isArmor() && slot!=EquipmentSlot.OFF_HAND)slot=EquipmentSlot.HAND;
        if(!p.canUseEquipmentSlot(slot))return "Cannot wear "+type;
        ItemStack old=bag.getItem(slot);
        if(amount(old)>0 && old.getType()==type)return "OK Already equipped "+type;
        int i=bag.first(type);
        if(i<0 || i>=bag.getStorageContents().length)return "No "+type+" in pack";
        if(slot==EquipmentSlot.HAND)Mineions.equip(p,i);
        else{
            ItemStack replacement=bag.getItem(i);
            if(replacement.getAmount()!=1 || replacement.hasItemMeta() ||
                amount(old)>0 && old.hasItemMeta())return "Cannot swap protected or stacked equipment";
            bag.setItem(i,old);
            bag.setItem(slot,replacement);
        }
        return bag.getItem(slot).getType()==type?"OK Equipped "+type:"Equipment change failed";
    }
    private static String drop(Player p,Material type,int n){
        // Ground items can despawn. Use deposit/share for gear and valuables.
        if(!Set.of(DIRT,COBBLESTONE,COBBLED_DEEPSLATE,GRAVEL,ANDESITE,DIORITE,GRANITE,TUFF,
                SAND,STICK,TORCH,COAL,CHARCOAL,WHEAT_SEEDS).contains(type)
            && !Tag.PLANKS.isTagged(type) && !Tag.LOGS.isTagged(type)
            && !Mineions.FOOD.contains(type.name()))return "Use the pantry or share for protected supplies";
        PlayerInventory bag=p.getInventory();
        if(!Work.safe(p.getLocation().getBlock()))return "Need safe footing to drop supplies";
        if(!bag.containsAtLeast(new ItemStack(type),n))return "Need "+n+" plain "+type;
        int sent=0;
        for(int i=0;i<36 && sent<n;i++){
            ItemStack s=bag.getItem(i);
            if(amount(s)==0 || s.getType()!=type || s.hasItemMeta())continue;
            int quantity=Math.min(n-sent,s.getAmount());
            // Paper removes from the specified slot and handles drop-event cancellation.
            var item=p.dropItem(i,quantity);
            if(item==null || !item.isValid())break;
            sent+=quantity;
        }
        return sent==n?"OK Dropped "+n+" "+type:"Drop interrupted after "+sent+" "+type;
    }
    private String pantry(Player p,JsonObject step,String action,Material type,int n){
        Location loc=plugin.getConfig().getLocation("homestead.chest");
        var xyz=step.getAsJsonArray("position");
        if(loc==null || !loc.isWorldLoaded() || loc.getWorld()!=p.getWorld()
            || loc.getBlockX()!=xyz.get(0).getAsInt() || loc.getBlockY()!=xyz.get(1).getAsInt()
            || loc.getBlockZ()!=xyz.get(2).getAsInt())return "Only the marked companion pantry is authorized";
        if(p.getEyeLocation().distanceSquared(loc.toCenterLocation())>20.25)return "Approach the pantry first";
        var chest=plugin.homestead.pantry(loc);
        if(chest==null || !Homestead.visible(p,loc) || !chest.getBlockInventory().getViewers().isEmpty())
            return "Pantry unavailable, occupied or out of sight";
        Inventory box=chest.getBlockInventory(),bag=p.getInventory();
        if(action.equals("inspect_container")){
            var totals=new TreeMap<String,Integer>();
            for(ItemStack s:box.getStorageContents())if(amount(s)>0 && !s.hasItemMeta())
                totals.merge(s.getType().name(),s.getAmount(),Integer::sum);
            return "OK Pantry plain stacks "+totals;
        }
        boolean take=action.equals("withdraw");
        Inventory source=take?box:bag,dest=take?bag:box;
        if(!source.containsAtLeast(new ItemStack(type),n))return "Need "+n+" plain "+type+" in "+(take?"pantry":"pack");
        if(room(dest,type)<n)return "Not enough room in "+(take?"pack":"pantry");
        int moved=Homestead.transfer(source,dest,type,n);
        if(moved!=n)return "Transfer interrupted after "+moved+" "+type;
        p.swingMainHand();
        return "OK "+(take?"Withdrew ":"Deposited ")+moved+" "+type;
    }

    private static FurnaceRecipe findRecipe(Material type,boolean cooking){
        ItemStack unit=new ItemStack(type);
        var recipes=Bukkit.recipeIterator();
        while(recipes.hasNext()){
            if(!(recipes.next() instanceof FurnaceRecipe f) || !f.getInputChoice().test(unit))continue;
            if((f.getCategory()==CookingBookCategory.FOOD)!=cooking || f.getResult().hasItemMeta()
                    || f.getResult().getAmount()!=1)continue;
            return f;
        }
        return null;
    }
    private static Material fuel(PlayerInventory bag,FurnaceInventory oven,Material input,int reserved){
        for(Material m:List.of(COAL,CHARCOAL))if(bag.containsAtLeast(new ItemStack(m),1))return m;
        for(ItemStack s:bag.getStorageContents()){
            if(amount(s)==0 || s.hasItemMeta() || !oven.isFuel(s))continue;
            Material m=s.getType();
            if((Tag.PLANKS.isTagged(m) || Tag.LOGS.isTagged(m)) &&
                (m!=input || bag.containsAtLeast(new ItemStack(m),reserved+1)))return m;
        }
        return null;
    }
    private String process(Player p,Work w,Material type,int n,boolean cooking){
        if(++ticks>960)return "Furnace timed out; check the existing batch";
        // Never consume equipment, including ordinary unenchanted tools, as scrap.
        if(type.getMaxDurability()>0 || type.getMaxStackSize()<n)return "Not a bulk furnace ingredient";
        if(recipe==null)recipe=findRecipe(type,cooking);
        if(recipe==null)return "No matching "+(cooking?"food":"smelting")+" recipe for "+type;
        PlayerInventory bag=p.getInventory();
        Gear gear=cooking?kitchen:w.gear;
        Furnace f=cooking?gear.cookingStation(p):gear.smeltingStation(p,type,recipe.getResult().getType());
        if(f==null){
            Location old=plugin.getConfig().getLocation((cooking?"kitchen.":"smith.")+name);
            if(loaded || old!=null && (!old.isWorldLoaded() || old.getWorld()!=p.getWorld()
                || !p.getWorld().isChunkLoaded(old.getBlockX()>>4,old.getBlockZ()>>4)))return "Return to your existing furnace";
            if(!bag.containsAtLeast(new ItemStack(type),n))return "Need "+n+" plain "+type;
            if(!bag.containsAtLeast(new ItemStack(FURNACE),1))return "Craft a furnace first";
            return gear.place(p,FURNACE)?null:"No safe furnace site";
        }
        if(!Gear.accessible(p,f.getBlock())){
            if(NightShift.outside(p) || plugin.nightPaused(name))return "Furnace beyond safe nighttime reach. Return in daylight";
            if(p.getLocation().distanceSquared(f.getLocation())>1600 ||
                p.getLocation().distanceSquared(f.getLocation().toCenterLocation())<=4 ||
                !w.approach(p,f.getBlock(),1.5))return "No safe approach to furnace at "+plugin.coords(f.getLocation());
            return null;
        }
        FurnaceInventory oven=f.getInventory();
        if(f.isLocked() || !oven.getViewers().isEmpty())return "Furnace occupied or locked";
        ItemStack in=oven.getSmelting(),out=oven.getResult(),burn=oven.getFuel();
        Material result=recipe.getResult().getType();
        if(amount(in)>0 && (in.getType()!=type || in.hasItemMeta()) ||
           amount(out)>0 && (out.getType()!=result || out.hasItemMeta()) ||
           amount(burn)>0 && burn.hasItemMeta())return "Different or protected furnace batch in progress";
        // Count in-flight inputs and completed outputs together so a restart resumes the batch.
        if(amount(out)>=n){
            if(room(bag,result)<n)return "Make space for "+n+" "+result+" in pack";
            int left=amount(out)-n;
            var extra=bag.addItem(out.asQuantity(n)).get(0);
            oven.setResult(left+amount(extra)==0?null:out.asQuantity(left+amount(extra)));
            if(amount(extra)>0)return "Could not collect full batch";
            return "OK Collected "+n+" "+result;
        }
        int need=Math.max(0,n-amount(in)-amount(out));
        if(loaded && need>0)return "Batch changed; check furnace before retrying";
        if(need>0 && !bag.containsAtLeast(new ItemStack(type),need))return "Need "+need+" more plain "+type;
        Material fuel=null;
        if(f.getBurnTime()<=0 && amount(burn)==0){
            fuel=fuel(bag,oven,type,need);
            if(fuel==null)return "Need coal, charcoal or spare wood for furnace";
        }
        if(need>0){
            bag.removeItem(new ItemStack(type,need));
            oven.setSmelting(new ItemStack(type,amount(in)+need));
        }
        loaded=true;
        if(fuel!=null){
            bag.removeItem(new ItemStack(fuel));
            oven.setFuel(new ItemStack(fuel));
        }
        return null;
    }
}
