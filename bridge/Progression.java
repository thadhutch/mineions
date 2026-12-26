package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import static org.bukkit.Material.*;

/** The fallback mining loop and Opus see the same inventory-based upgrade path. */
final class Progression {
    record Upgrade(Material item,int cost,int sticks) {
        boolean diamond(){return item.name().startsWith("DIAMOND_");}
        int boards(){return item==SHIELD?6:0;}
    }
    private static final List<Upgrade> PATH=List.of(
        new Upgrade(SHIELD,1,0),new Upgrade(IRON_SWORD,2,1),new Upgrade(IRON_PICKAXE,3,2),
        new Upgrade(IRON_CHESTPLATE,8,0),new Upgrade(IRON_LEGGINGS,7,0),
        new Upgrade(IRON_HELMET,5,0),new Upgrade(IRON_BOOTS,4,0),new Upgrade(BUCKET,3,0),
        new Upgrade(DIAMOND_PICKAXE,3,2),new Upgrade(DIAMOND_SWORD,2,1),
        new Upgrade(DIAMOND_CHESTPLATE,8,0),new Upgrade(DIAMOND_LEGGINGS,7,0),
        new Upgrade(DIAMOND_HELMET,5,0),new Upgrade(DIAMOND_BOOTS,4,0));
    private static final Set<String> TOOLS=Set.of("PICKAXE","SWORD","AXE","SHOVEL","BOW","SHIELD");
    private static final Set<String> ARMOR=Set.of("HELMET","CHESTPLATE","LEGGINGS","BOOTS");
    private final Map<String,List<ItemStack>> kit=new TreeMap<>();
    private final Map<Material,Integer> plain=new EnumMap<>(Material.class);
    final List<Upgrade> missing=new ArrayList<>();
    private static String partOf(Material mat){
        String id=mat.name();
        return id.substring(id.lastIndexOf('_')+1);
    }
    Progression(Player p){
        for(ItemStack s:p.getInventory().getStorageContents())
            if(s!=null && !s.isEmpty() && !s.hasItemMeta())plain.merge(s.getType(),s.getAmount(),Integer::sum);
        for(ItemStack s:p.getInventory().getContents()){
            if(s==null || s.isEmpty())continue;
            Material mat=s.getType();
            String part=partOf(mat);
            if(TOOLS.contains(part) || ARMOR.contains(part) || part.equals("BUCKET"))
                kit.computeIfAbsent(part,k->new ArrayList<>()).add(s);
        }
        for(Upgrade u:PATH){
            if(!has(u.item()))missing.add(u);
        }
    }
    // Spend diamonds already in hand before making an immediately redundant iron piece.
    Upgrade affordable(int boards){
        for(boolean diamond:new boolean[]{true,false}){
            int have=plain(diamond?DIAMOND:IRON_INGOT);
            for(var u:missing){
                if(u.diamond()!=diamond || have<u.cost())continue;
                if(u.boards()>boards && have<cost(false))continue;
                return u;
            }
        }
        return null;
    }
    Material stationPrep(Player p){
        if(!missing.isEmpty())return null;
        if(plain(DIAMOND)>=2 && plain(OBSIDIAN)>=4 && plain(BOOK)>0 &&
            !station(p,ENCHANTING_TABLE))return ENCHANTING_TABLE;
        if(plain(NETHERITE_UPGRADE_SMITHING_TEMPLATE)>0){
            if(plain(NETHERITE_INGOT)==0 && plain(NETHERITE_SCRAP)>=4 && plain(GOLD_INGOT)>=4)
                return NETHERITE_INGOT;
            if(plain(NETHERITE_INGOT)>0 && plain(IRON_INGOT)>=2 && !station(p,SMITHING_TABLE))
                return SMITHING_TABLE;
        }
        return null;
    }
    private static boolean station(Player p,Material m){
        if(p.getInventory().contains(m))return true;
        var origin=p.getLocation().getBlock();
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            if(!p.getWorld().isChunkLoaded((origin.getX()+x)>>4,(origin.getZ()+z)>>4))continue;
            for(int y=-2;y<=3;y++)if(origin.getRelative(x,y,z).getType()==m)return true;
        }
        return false;
    }
    static boolean armored(Player p){
        for(ItemStack s:p.getInventory().getArmorContents()){
            if(s==null || s.isEmpty() || !ARMOR.contains(partOf(s.getType())) ||
                Equipment.rank(s.getType(),partOf(s.getType()))<Equipment.rank(IRON_HELMET,"HELMET"))return false;
        }
        return true;
    }
    int plain(Material m){return plain.getOrDefault(m,0);}
    int cost(boolean diamond){
        return missing.stream().filter(u->u.diamond()==diamond).mapToInt(Upgrade::cost).sum();
    }
    boolean has(Material target){
        String part=partOf(target);
        for(var s:kit.getOrDefault(part,List.of())){
            if(part.equals("BUCKET"))return true;
            if(Equipment.wornOut(s))continue;
            if(s.getType()==target || Equipment.rank(target,part)>0 &&
                Equipment.rank(s.getType(),part)>=Equipment.rank(target,part))return true;
        }
        return false;
    }
    int workingPicks(){
        int n=0;
        for(var s:kit.getOrDefault("PICKAXE",List.of()))
            if(!Equipment.wornOut(s) && Equipment.rank(s.getType(),"PICKAXE")>=Equipment.rank(STONE_PICKAXE,"PICKAXE"))n++;
        return n;
    }
    boolean canSpare(Material m,int count){
        String part=partOf(m);
        if(!TOOLS.contains(part) && !ARMOR.contains(part))return true;
        var spare=surplus().get(m.name());
        return spare!=null && spare.getAsInt()>=count;
    }
    private JsonObject surplus(){
        var out=new JsonObject();
        for(var entry:kit.entrySet()){
            String part=entry.getKey();
            if(part.equals("BUCKET"))continue;
            // Reserve the best working item per slot, plus a spare mining tool.
            var items=entry.getValue().stream().filter(i->!Equipment.wornOut(i))
                .sorted(Comparator.comparingInt((ItemStack i)->Equipment.rank(i.getType(),part)).reversed())
                .skip(part.equals("PICKAXE")?2:1).toList();
            for(var s:items)if(!s.hasItemMeta()){
                String id=s.getType().name();
                out.addProperty(id,out.has(id)?out.get(id).getAsInt()+1:1);
            }
        }
        return out;
    }
    static void observe(Player p,JsonObject q){
        Progression bag=new Progression(p);
        var state=new JsonObject();
        state.addProperty("armored",armored(p));
        Material prep=bag.stationPrep(p);
        state.addProperty("next",prep!=null?prep.name():bag.missing.isEmpty()?"ENCHANT_OR_SMITH":bag.missing.getFirst().item().name());
        state.addProperty("ironNeeded",Math.max(0,bag.cost(false)-bag.plain(IRON_INGOT)));
        state.addProperty("diamondNeeded",Math.max(0,bag.cost(true)-bag.plain(DIAMOND)));
        state.addProperty("workingPicks",bag.workingPicks());
        state.add("surplus",bag.surplus());
        var durability=new JsonArray();
        int slot=0;
        for(ItemStack s:p.getInventory().getContents()){
            int index=slot++;
            if(s==null || s.isEmpty() || s.getType().getMaxDurability()==0)continue;
            var item=new JsonObject();
            item.addProperty("item",s.getType().name());
            item.addProperty("slot",index);
            item.addProperty("usesLeft",Equipment.remaining(s));
            item.addProperty("max",s.getType().getMaxDurability());
            if(Equipment.wornOut(s))item.addProperty("replace",true);
            durability.add(item);
        }
        state.add("durability",durability);
        var goals=new JsonArray();
        for(var u:bag.missing)goals.add(u.item().name());
        if(!bag.has(STONE_SHOVEL))goals.add("STONE_SHOVEL");
        if(!bag.has(STONE_AXE))goals.add("STONE_AXE");
        if(!bag.has(BOW))goals.add("BOW");
        state.add("milestones",goals);
        state.addProperty("xpLevels",p.getLevel());
        state.addProperty("enchanting","Table needs book, 2 diamonds, 4 obsidian. Save lapis and XP. Enchant at a station.");
        state.addProperty("smithing","Smithing table needs diamond gear, upgrade template and netherite ingot per piece. An ingot needs 4 scrap + 4 gold.");
        q.add("progression",state);
    }
}
