package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;

/** The server determines recipe matches, outputs, and container remainders. */
final class Crafting {
    private record Entry(String id, String product, int count, RecipeChoice[] grid, boolean table, boolean shapeless) {}
    private final Map<String,Entry> inspected=new HashMap<>();
    private final List<Entry> recipes=new ArrayList<>();
    private final List<String> special=new ArrayList<>();
    private final Mineions plugin;
    private final Map<String,String> feedback=new HashMap<>();

    Crafting(Mineions plugin){
        this.plugin=plugin;
        Bukkit.recipeIterator().forEachRemaining(recipe->{
            if(!(recipe instanceof Keyed k))return;
            String id=k.getKey().toString().replaceFirst("^minecraft:","");
            RecipeChoice[] grid=new RecipeChoice[9];
            boolean table;
            if(recipe instanceof ShapedRecipe shape){
                String[] rows=shape.getShape();
                var choices=shape.getChoiceMap();
                table=rows.length>2 || rows[0].length()>2;
                for(int y=0;y<rows.length;y++)for(int x=0;x<rows[y].length();x++)
                    grid[3*y+x]=choices.get(rows[y].charAt(x));
            }else if(recipe instanceof ShapelessRecipe loose){
                var choices=loose.getChoiceList();
                table=choices.size()>4;
                for(int i=0;i<choices.size();i++)grid[table?i:i/2*3+i%2]=choices.get(i);
            }else{
                if(recipe instanceof ComplexRecipe)special.add(id);
                return;
            }
            recipes.add(new Entry(id,recipe.getResult().getType().name().toLowerCase(Locale.ROOT),recipe.getResult().getAmount(),grid,table,recipe instanceof ShapelessRecipe));
        });
        plugin.getLogger().info("Indexed "+recipes.size()+" crafting recipes and "+special.size()+" special recipes");
    }
    private static boolean empty(ItemStack i){return i==null||i.isEmpty();}
    // Augment an existing assignment when a narrower ingredient needs its slot.
    private static boolean assign(int cell,Entry e,ItemStack[] bag,int[] slots,boolean[] seen){
        for(int s=0;s<bag.length;s++){
            if(seen[s]||empty(bag[s])||!e.grid[cell].test(bag[s])||bag[s].hasItemMeta())continue;
            seen[s]=true;
            int used=0;
            for(int v:slots)if(v==s)used++;
            if(used<bag[s].getAmount()){slots[cell]=s;return true;}
            for(int i=0;i<9;i++)if(slots[i]==s && assign(i,e,bag,slots,seen)){
                slots[cell]=s;return true;
            }
        }
        return false;
    }
    private static int[] match(Entry e,ItemStack[] bag){
        int[] slots=new int[9];
        Arrays.fill(slots,-1);
        for(int i=0;i<9;i++)if(e.grid[i]!=null&&!assign(i,e,bag,slots,new boolean[bag.length]))return null;
        return slots;
    }
    void observe(Player p,String name,JsonObject q){
        ItemStack[] bag=p.getInventory().getStorageContents();
        JsonObject slots=new JsonObject();
        for(int i=0;i<bag.length;i++)if(!empty(bag[i]))
            slots.addProperty(""+i,bag[i].getType().name()+" x"+bag[i].getAmount()+(bag[i].hasItemMeta()?" *":""));
        q.add("slots",slots);
        q.addProperty("tableInReach",Gear.bench(p)!=null);
        JsonArray small=new JsonArray(),large=new JsonArray();
        String message=q.get("message").getAsString().toLowerCase(Locale.ROOT).replace(' ','_');
        JsonObject book=new JsonObject();
        Entry requested=inspected.get(name);
        if(requested!=null)book.add(requested.id,layout(requested));
        Set<String> basics=Set.of("stone_sword","shield","torch","stone_pickaxe","iron_chestplate",
            "iron_leggings","iron_helmet","iron_boots","furnace","stick");
        for(Entry e:recipes){
            if(match(e,bag)!=null)(e.table?large:small).add(e.id);
            if(basics.contains(e.id) || book.size()<16 && (message.contains(e.id)||message.contains(e.product)))
                book.add(e.id,layout(e));
        }
        q.add("recipeBook",book);
        q.add("handRecipes",small);
        q.add("tableRecipes",large);
        if(feedback.containsKey(name))q.addProperty("lastCraft",feedback.get(name));
        q.add("specialGridRecipes",new Gson().toJsonTree(special));
    }
    private static JsonObject layout(Entry e){
        JsonObject info=new JsonObject(),legend=new JsonObject();
        info.addProperty("makes",e.count+" "+e.product);
        info.addProperty("station",e.table?"table":"hand");
        Map<List<String>,String> codes=new LinkedHashMap<>();
        StringBuilder cells=new StringBuilder();
        for(RecipeChoice c:e.grid){
            if(c==null){cells.append('.');continue;}
            List<String> types=c instanceof RecipeChoice.MaterialChoice mc ?
                mc.getChoices().stream().map(Material::name).toList():List.of(c.getItemStack().getType().name());
            String code=codes.computeIfAbsent(types,k->String.valueOf((char)('A'+codes.size())));
            cells.append(code);
            legend.addProperty(code,String.join("|",types));
        }
        info.addProperty(e.shapeless?"anyOrder":"grid",cells.toString());
        info.add("key",legend);
        return info;
    }
    private static String describe(Entry e){
        var amounts=new LinkedHashMap<String,Integer>();
        for(RecipeChoice c:e.grid)if(c!=null){
            String label=c.getItemStack().getType().name();
            if(c instanceof RecipeChoice.MaterialChoice m && m.getChoices().size()>1)label+=" or equivalent";
            amounts.merge(label,1,Integer::sum);
        }
        return e.id+" needs "+amounts+(e.table?" and a crafting table":"");
    }
    String request(Player p,String name,JsonObject q,boolean auto){
        String id=q.has("recipe")?q.get("recipe").getAsString():"";
        boolean lookup=q.get("action").getAsString().equals("recipe");
        String status=execute(p,name,id,q,lookup,auto);
        feedback.put(name,status);
        plugin.getLogger().info(name+" crafting: "+status);
        return status;
    }
    private String execute(Player p,String name,String id,JsonObject q,boolean lookup,boolean auto){
        ItemStack[] bag=p.getInventory().getStorageContents();
        int[] slots=null;
        Entry wanted=null;
        if(q.has("grid")&&!lookup){
            JsonArray grid=q.getAsJsonArray("grid");
            if(grid.size()!=9)return "Expected nine crafting slots";
            slots=new int[9];
            for(int i=0;i<9;i++){
                int s=grid.get(i).getAsInt();
                if(s< -1||s>=bag.length||s>=0&&(empty(bag[s])||auto&&bag[s].hasItemMeta()))
                    return "Grid inventory changed or protected";
                slots[i]=s;
            }
        }else{
            for(Entry e:recipes)if(e.id.equals(id)||e.product.equals(id)){
                if(wanted==null||e.id.equals(id))wanted=e;
                int[] found=match(e,bag);
                if(found!=null){wanted=e;slots=found;break;}
            }
            if(wanted==null)return special.contains(id)?"Use a nine-slot grid for "+id:"No crafting recipe for "+id;
            inspected.put(name,wanted);
            if(lookup||slots==null)return describe(wanted);
        }
        boolean table=false;
        for(int i=0;i<9;i++)if(slots[i]>=0 && (i%3==2 || i>=6))table=true;
        ItemStack[] grid=new ItemStack[9];
        ItemStack[] remaining=new ItemStack[bag.length];
        for(int i=0;i<bag.length;i++)if(!empty(bag[i]))remaining[i]=bag[i].clone();
        for(int i=0;i<9;i++)if(slots[i]>=0){
            ItemStack stack=remaining[slots[i]];
            if(empty(stack))return "Not enough ingredients";
            grid[i]=stack.asQuantity(1);
            stack.setAmount(stack.getAmount()-1);
        }
        Recipe actual=Bukkit.getCraftingRecipe(grid,p.getWorld());
        if(!(actual instanceof Keyed key))return "No matching grid recipe";
        if(wanted!=null && !key.getKey().toString().replaceFirst("^minecraft:","").equals(wanted.id))
            return "Grid matched another recipe";
        if(table && Gear.bench(p)==null){
            // Build only from surplus boards. Re-resolve every slot after placement.
            if(q.has("grid") || !new Gear(plugin,name).prepareBench(p,remaining))return "Need a reachable crafting table";
            if(Gear.bench(p)==null)return "Move closer to a crafting table";
            return execute(p,name,id,q,lookup,auto);
        }
        ItemCraftResult result=Bukkit.craftItemResult(grid,p.getWorld(),p);
        ItemStack output=result.getResult();
        if(empty(output))return "Craft rejected by server";
        if(!Arrays.equals(bag,p.getInventory().getStorageContents()))return "Inventory changed";
        if(!insert(remaining,output))return "No room for output";
        for(ItemStack item:result.getResultingMatrix())if(!insert(remaining,item))return "No room for containers";
        for(ItemStack item:result.getOverflowItems())if(!insert(remaining,item))return "No room for leftovers";
        p.getInventory().setStorageContents(remaining);
        p.swingMainHand();
        return "Crafted "+output.getAmount()+" "+output.getType();
    }
    private static boolean insert(ItemStack[] bag,ItemStack item){
        if(empty(item))return true;
        int left=item.getAmount();
        for(ItemStack stack:bag)if(!empty(stack)&&stack.isSimilar(item)){
            int add=Math.min(left,Math.max(0,stack.getMaxStackSize()-stack.getAmount()));
            stack.setAmount(stack.getAmount()+add);left-=add;
            if(left==0)return true;
        }
        for(int i=0;i<bag.length;i++)if(empty(bag[i])){
            int add=Math.min(item.getMaxStackSize(),left);
            bag[i]=item.asQuantity(add);left-=add;
            if(left==0)return true;
        }
        return false;
    }
}
