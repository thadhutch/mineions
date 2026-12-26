package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Live server-thread snapshots. Furnace contents and carried stacks stay separate. */
final class StationAwareness {
    private static final List<String> ROLES=List.of("smith","kitchen");

    static void observe(Mineions plugin,String name,Player player,JsonObject q){
        q.add("stations",stations(plugin,name,player));
        if(player==null)return;
        Location loc=plugin.getConfig().getLocation("homestead.chest");
        if(loc==null || !loc.isWorldLoaded() || loc.getWorld()!=player.getWorld() ||
            player.getEyeLocation().distanceSquared(loc.toCenterLocation())>4.5*4.5)return;
        var chest=plugin.homestead.pantry(loc);
        if(chest==null || !chest.getBlockInventory().getViewers().isEmpty() || !Homestead.visible(player,loc))return;
        var supply=new JsonObject();
        for(var stack:chest.getBlockInventory().getStorageContents()){
            if(stack==null || stack.isEmpty() || stack.hasItemMeta())continue;
            String item=stack.getType().name();
            supply.addProperty(item,stack.getAmount()+(supply.has(item)?supply.get(item).getAsInt():0));
        }
        q.add("sharedSupplies",supply);
    }

    static JsonObject stations(Mineions plugin,String name,Player player){
        var rows=new JsonObject();
        if(player==null)return rows;
        for(String role:ROLES){
            Location loc=plugin.getConfig().getLocation(role+"."+name);
            if(loc==null || !loc.isWorldLoaded() || loc.getWorld()!=player.getWorld())continue;
            var row=new JsonObject();
            var pos=new JsonArray();
            pos.add(loc.getBlockX());pos.add(loc.getBlockY());pos.add(loc.getBlockZ());
            row.add("position",pos);
            row.addProperty("accessible",false);
            rows.add(role,row);
            if(!loc.getWorld().isChunkLoaded(loc.getBlockX()>>4,loc.getBlockZ()>>4)){
                row.addProperty("state","unloaded");continue;
            }
            // Gear verifies the role-specific owner tag, not just the saved coordinate.
            var furnace=new Gear(plugin,name,role.equals("kitchen")).furnace(player);
            if(furnace==null){row.addProperty("state","unverified");continue;}
            if(furnace.isLocked()){row.addProperty("state","locked");continue;}
            var inv=furnace.getInventory();
            if(!inv.getViewers().isEmpty()){row.addProperty("state","occupied");continue;}
            if(role.equals("kitchen") && rows.has("smith")){
                var other=rows.getAsJsonObject("smith");
                if(other.has("burnTicks") && pos.equals(other.get("position"))){
                    rows.remove(role);continue;
                }
            }
            row.addProperty("accessible",Gear.accessible(player,furnace.getBlock()));
            slot(row,"input",inv.getSmelting());
            slot(row,"output",inv.getResult());
            slot(row,"fuel",inv.getFuel());
            describe(row,furnace.getBurnTime(),furnace.getCookTime(),furnace.getCookTimeTotal());
            if(row.has("input") && row.has("output") && inv.getResult().getAmount()>=inv.getResult().getMaxStackSize())
                row.addProperty("state","output_full");
        }
        return rows;
    }

    private static void slot(JsonObject row,String key,ItemStack stack){
        if(stack==null || stack.isEmpty())return;
        var item=new JsonObject();
        item.addProperty("item",stack.getType().name());
        item.addProperty("count",stack.getAmount());
        if(stack.hasItemMeta())item.addProperty("modified",true);
        row.add(key,item);
    }

    // An empty fuel slot is normal while a previously consumed fuel item burns.
    static void describe(JsonObject row,int burn,int cooked,int total){
        row.addProperty("burnTicks",Math.max(0,burn));
        row.addProperty("progressPercent",total>0 && row.has("input")?
            Math.clamp(100L*cooked/total,0,100):0);
        String state;
        if(!row.has("input"))state=row.has("output")?"ready":"idle";
        else if(burn>0)state="working";
        else if(!row.has("fuel"))state="needs_fuel";
        else state="paused";
        row.addProperty("state",state);
    }

    private static String label(String item){return item.toLowerCase(Locale.ROOT).replace('_',' ');}
    private static String contents(JsonObject row,String key){
        var item=row.getAsJsonObject(key);
        int count=item.get("count").getAsInt();
        String name=label(item.get("item").getAsString());
        if(count>1 && (name.endsWith("ingot") || name.endsWith("porkchop") || name.endsWith("potato")))
            name+=name.endsWith("potato")?"es":"s";
        return count+" "+name;
    }

    /** May be shown beside a different current job. Never imply that outputs are already held. */
    static String summary(JsonObject q){
        if(!q.has("stations"))return "";
        var parts=new ArrayList<String>();
        var rows=q.getAsJsonObject("stations");
        for(String role:ROLES){
            var row=rows.getAsJsonObject(role);
            if(row==null || !row.has("input") && !row.has("output"))continue;
            parts.add(detail(row,role.equals("smith")?"Furnace":"Kitchen"));
        }
        return String.join(" · ",parts);
    }

    private static String detail(JsonObject row,String title){
        String state=row.get("state").getAsString();
        List<String> parts=new ArrayList<>();
        if(row.has("input"))parts.add(contents(row,"input")+" in furnace");
        if(row.has("output"))parts.add(contents(row,"output")+" ready");
        if(state.equals("needs_fuel") || state.equals("output_full") || state.equals("paused"))parts.add(label(state));
        if(!row.has("burnTicks"))parts.add(label(state));
        else if(!row.get("accessible").getAsBoolean())parts.add("out of reach");
        return parts.isEmpty()?title:title+" · "+String.join(" · ",parts);
    }

    static String progress(JsonObject q,JsonObject step){
        if(step==null || !step.has("action"))return "";
        String action=step.get("action").getAsString();
        if(!action.equals("smelt") && !action.equals("cook"))return "";
        boolean cook=action.equals("cook");
        String role=cook?"kitchen":"smith";
        String task=action+" "+step.get("count").getAsInt()+" "+label(step.get("item").getAsString());
        var rows=q.getAsJsonObject("stations");
        var row=rows==null?null:rows.getAsJsonObject(role);
        if(row==null)return "Finding furnace site to "+task;
        // A previous batch may still be in the oven when a new plan is queued.
        // Display observed contents rather than attributing them to the new request.
        if(row.has("input") || row.has("output")){
            if("working".equals(row.get("state").getAsString()) && row.has("input") &&
                    step.get("item").equals(row.getAsJsonObject("input").get("item"))){
                String output=row.has("output")?" · "+contents(row,"output")+" ready":"";
                return (cook?"Cooking ":"Smelting ")+contents(row,"input")+output+
                    (row.get("accessible").getAsBoolean()?"":" · out of reach");
            }
            return detail(row,cook?"Kitchen":"Furnace");
        }
        return detail(row,"Preparing to "+task);
    }
}
