package world.mineions;

import java.util.*;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Route to a specific player, a mine waypoint or daylight. No excavation. */
final class Trail {
    private record Node(Block b,Node prev,int cost,int estimate,int steps) {}
    private static final int[][] DIR={{1,0},{-1,0},{0,1},{0,-1}};
    private static final int[] LEVELS={0,1,-1,-2};
    private static final Set<Material> BASE=EnumSet.of(Material.STONE,Material.ANDESITE,Material.DIORITE,
        Material.GRANITE,Material.TUFF,Material.DEEPSLATE,Material.COAL_ORE,Material.DEEPSLATE_COAL_ORE,
        Material.COBBLESTONE,Material.COBBLED_DEEPSLATE);
    private static int distance(Block b,Block dest){
        if(dest==null)return 0;
        return Math.max(Math.abs(dest.getY()-b.getY()),
            Math.abs(dest.getX()-b.getX())+Math.abs(dest.getZ()-b.getZ()));
    }
    // Reserve both body cells and the extra jump clearance above a stair.
    // In open terrain a workstation is fine, but never close a narrow passage.
    static boolean passage(Block spot){
        for(int offset=0;offset<=2;offset++){
            Block stand=spot.getRelative(0,-offset,0);
            if(!Work.safe(stand))continue;
            int exits=0;
            for(int[] d:DIR){
                Block side=stand.getRelative(d[0],0,d[1]);
                if(Work.safe(side.getRelative(0,1,0)) || Work.safe(side.getRelative(0,-1,0)))return true;
                if(Work.safe(side))exits++;
            }
            if(offset<2 && exits<=2)return true;
        }
        return false;
    }
    static int supplies(Player p){
        int n=0;
        for(ItemStack item:p.getInventory().getStorageContents())
            if(item!=null && (item.getType()==Material.COBBLESTONE || item.getType()==Material.COBBLED_DEEPSLATE)
                && !item.hasItemMeta())n+=item.getAmount();
        return Math.min(n,6);
    }
    static boolean repairable(Mineions plugin,Block stand){
        Block step=stand.getRelative(0,-1,0);
        if(!step.getType().isAir() || !BASE.contains(step.getRelative(0,-1,0).getType()) ||
            plugin.camp(step)||plugin.reserved(step)||plugin.placed(step)||
            !Work.clear(stand)||!Work.clear(stand.getRelative(0,1,0))||!Work.safe(step))return false;
        for(int[] d:DIR){
            Block side=step.getRelative(d[0],0,d[1]);
            if(side.getType()==Material.CRAFTING_TABLE || side.getState(false) instanceof org.bukkit.block.TileState ||
                side.getType().name().contains("DOOR"))return false;
        }
        return true;
    }
    static List<Block> find(Mineions plugin,Block start,Block dest,double radius,
                            Map<Block,Long> avoid,int allowance){
        return find(plugin,start,dest,radius,avoid,allowance,2400);
    }
    static List<Block> find(Mineions plugin,Block start,Block dest,double radius,
                            Map<Block,Long> avoid,int allowance,int budget){
        if(dest!=null && dest.getWorld()!=start.getWorld())return List.of();
        long now=System.currentTimeMillis();
        avoid.values().removeIf(t->t<now);
        var open=new PriorityQueue<Node>(Comparator.comparingInt(Node::estimate).thenComparingInt(Node::steps));
        var costs=new HashMap<Block,Integer>();
        var terrain=new HashMap<Block,Integer>();
        open.add(new Node(start,null,0,0,0));costs.put(start,0);
        for(int expanded=0;!open.isEmpty() && expanded<budget;expanded++){
            Node cur=open.remove();
            Block b=cur.b;
            if(cur.cost>costs.get(b))continue;
            if(cur.prev!=null && (dest==null?b.getLightFromSky()>=12 && b.getY()>start.getY()+2:
                    b.getLocation().distanceSquared(dest.getLocation())<=radius*radius)){
                var path=new LinkedList<Block>();
                for(Node v=cur;v.prev!=null;v=v.prev)path.addFirst(v.b);
                return path;
            }
            for(int[] d:DIR)for(int dy:LEVELS){
                Block n=b.getRelative(d[0],dy,d[1]);
                if(Math.abs(start.getX()-n.getX())>40 || Math.abs(start.getZ()-n.getZ())>40 ||
                    n.getY()<=n.getWorld().getMinHeight() || n.getY()+2>=n.getWorld().getMaxHeight() ||
                    costs.getOrDefault(n,Integer.MAX_VALUE)<=cur.cost+1 || avoid.containsKey(n) ||
                    !n.getWorld().isChunkLoaded(n.getX()>>4,n.getZ()>>4))continue;
                if(dy>0 && !Work.clear(b.getRelative(0,2,0)) ||
                    dy<0 && !Work.clear(n.getRelative(0,2,0)) ||
                    dy==-2 && !Work.clear(n.getRelative(0,3,0)))continue;
                int kind=terrain.computeIfAbsent(n,k->Work.safe(k)?1:
                    allowance>0 && repairable(plugin,k)?2:0);
                if(kind==0 || kind==2 && (dy<0 || cur.steps>=allowance))continue;
                int cost=cur.cost+(kind==2?22:dy==-2?7:1);
                if(cost>=costs.getOrDefault(n,Integer.MAX_VALUE))continue;
                costs.put(n,cost);
                open.add(new Node(n,cur,cost,cost+distance(n,dest),cur.steps+(kind==2?1:0)));
            }
        }
        return List.of();
    }
}
