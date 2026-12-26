package world.mineions;

import com.google.gson.*;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The server validates every step, including restored queue entries. */
final class PhysicalActions {
    private final Mineions plugin;
    private final String name;
    private final MotionActions motion;
    private final TerrainActions terrain;
    private final ItemActions items;
    private final Perception senses;
    private int ticks;

    PhysicalActions(Mineions plugin,String name){
        this.plugin=plugin;
        this.name=name;
        motion=new MotionActions(plugin,name);
        terrain=new TerrainActions(plugin,name);
        items=new ItemActions(plugin,name);
        senses=new Perception(plugin);
    }

    static final Map<String,String> FIELDS=Map.ofEntries(
        Map.entry("enchant","item position"), Map.entry("smith","item position"),
        Map.entry("walk_to","position"), Map.entry("approach_block","position"),
        Map.entry("jump",""), Map.entry("sneak","enabled"), Map.entry("look_at","position"),
        Map.entry("climb","vertical height"), Map.entry("use_item","item position"),
        Map.entry("interact","position"), Map.entry("attack","entity"),
        Map.entry("mine_block","position"), Map.entry("place_block","material position"),
        Map.entry("place_torch","position"), Map.entry("bridge_to","position"),
        Map.entry("scaffold_up","height"), Map.entry("dig_staircase","direction length vertical"),
        Map.entry("dig_tunnel","direction length"), Map.entry("seal_entrance","position"),
        Map.entry("emergency_shelter",""), Map.entry("equip","item"), Map.entry("drop_item","item count"),
        Map.entry("withdraw","position item count"), Map.entry("deposit","position item count"),
        Map.entry("smelt","item count"), Map.entry("cook","item count"),
        Map.entry("inspect_container","position"), Map.entry("scan_area","radius"),
        Map.entry("inspect_direction","direction"), Map.entry("find_blocks","material"),
        Map.entry("find_entities","type"), Map.entry("inspect_route","position"),
        Map.entry("inspect_inventory",""), Map.entry("inspect_block","position")
    );
    static boolean known(String a){return FIELDS.containsKey(a);}
    static boolean emergency(String a){return a.equals("emergency_shelter")||a.equals("seal_entrance");}
    private static int number(JsonElement e,int min,int max){
        if(!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber() ||
                !e.toString().matches("-?(0|[1-9][0-9]{0,7})"))throw new IllegalArgumentException();
        int n=e.getAsInt();
        if(n<min || n>max)throw new IllegalArgumentException();
        return n;
    }
    static void validate(String a,JsonObject step){
        String fields=FIELDS.get(a);
        if(fields.isEmpty()){
            if(step.size()!=1)throw new IllegalArgumentException();
            return;
        }
        String[] keys=fields.split(" ");
        if(step.size()!=keys.length+1)throw new IllegalArgumentException();
        for(String key:keys){
            JsonElement v=Objects.requireNonNull(step.get(key));
            switch(key){
                case "position" -> {
                    JsonArray xyz=v.getAsJsonArray();
                    if(xyz.size()!=3)throw new IllegalArgumentException();
                    number(xyz.get(0),-30000000,30000000);
                    number(xyz.get(1),-2048,2047);
                    number(xyz.get(2),-30000000,30000000);
                }
                case "height" -> number(v,1,6);
                case "radius","length" -> number(v,1,8);
                case "count" -> number(v,1,16);
                case "enabled" -> {if(!v.getAsJsonPrimitive().isBoolean())throw new IllegalArgumentException();}
                default -> {
                    if(!v.getAsJsonPrimitive().isString())throw new IllegalArgumentException();
                    String value=v.getAsString();
                    boolean valid=switch(key){
                        case "direction" -> Set.of("north","east","south","west").contains(value) ||
                            a.equals("inspect_direction") && Set.of("up","down").contains(value);
                        case "vertical" -> Set.of("up","down").contains(value);
                        case "entity" -> UUID.fromString(value).toString().equals(value);
                        case "type" -> value.matches("[A-Z][A-Z0-9_]{0,63}");
                        case "material","item" -> {
                            if(!value.matches("[A-Z][A-Z0-9_]{0,63}"))yield false;
                            Material m=Material.getMaterial(value);
                            yield m!=null && !m.isAir() && (key.equals("item")?m.isItem():m.isBlock());
                        }
                        default -> false;
                    };
                    if(!valid)throw new IllegalArgumentException();
                }
            }
        }
    }
    void reset(){
        ticks=0;
        motion.reset();terrain.reset();items.reset();
    }
    void prompt(JsonObject request){senses.prompt(request);terrain.prompt(request);}
    String tick(Player p,Work w,JsonObject step){
        String a=step.get("action").getAsString();
        if(++ticks>(a.equals("smelt")||a.equals("cook")?1000:240))return "Timed out during "+a;
        if(step.has("position")){
            JsonArray pos=step.getAsJsonArray("position");
            int x=pos.get(0).getAsInt(),y=pos.get(1).getAsInt(),z=pos.get(2).getAsInt();
            var world=p.getWorld();
            var center=new org.bukkit.Location(world,x+.5,y+.5,z+.5);
            if(y<=world.getMinHeight() || y>=world.getMaxHeight()-1 ||
                p.getLocation().distanceSquared(center)>42*42 || !world.isChunkLoaded(x>>4,z>>4) ||
                !world.getWorldBorder().isInside(center))return "Target outside loaded local area";
            // A preceding errand (especially sharing) may move us away.
            // Walk back using the ordinary safety-checked route, never edit remotely.
            if((a.equals("mine_block") || a.equals("place_block") || a.equals("place_torch")) &&
                p.getEyeLocation().distanceSquared(center)>4.5*4.5){
                if(plugin.nightPaused(name)||!w.readyLocal(p))return "Relocation unsafe. Wait or select a closer target";
                var target=world.getBlockAt(x,y,z);
                if(plugin.reserved(target)||plugin.camp(target))return "Target protected";
                boolean expectAir=!a.equals("mine_block");
                if(target.getType().isAir()!=expectAir)return "Target changed before approach";
                if(p.getLocation().distanceSquared(center)<=2.5*2.5 || !w.approach(p,target,2.25))
                    return "No safe approach to target";
                return null;
            }
        }
        String result=switch(a){
            case "enchant","smith" -> UpgradeStation.use(p,step);
            case "walk_to","approach_block","jump","sneak","look_at","climb","use_item","interact","attack"
                -> motion.tick(p,w,step);
            case "mine_block","place_block","place_torch","bridge_to","scaffold_up","dig_staircase",
                 "dig_tunnel","seal_entrance","emergency_shelter" -> terrain.tick(p,w,step);
            case "equip","drop_item","withdraw","deposit","smelt","cook","inspect_container" -> items.tick(p,w,step);
            default -> senses.read(p,step);
        };
        if(a.equals("inspect_container") && result!=null && result.startsWith("OK "))senses.remember(p,a,result.substring(3));
        return result;
    }
}
