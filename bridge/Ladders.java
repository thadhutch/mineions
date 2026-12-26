package world.mineions;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Ladder travel is separate from solid ground used for spawning and building. */
final class Ladders {
    static boolean rung(Block b){
        return b.getType()==Material.LADDER && !((Waterlogged)b.getBlockData()).isWaterlogged();
    }
    static boolean passable(Block b){return Work.clear(b)||rung(b);}
    static boolean stand(Block b){
        if(!passable(b)||!passable(b.getRelative(BlockFace.UP)))return false;
        Block floor=b.getRelative(BlockFace.DOWN);
        return (rung(b)||floor.getType().isOccluding()&&!floor.getType().hasGravity()) && Work.hazardFree(b);
    }
    static boolean vertical(Block a,Block b){
        return a.getX()==b.getX() && a.getZ()==b.getZ() && Math.abs(a.getY()-b.getY())==1
            && rung(a.getY()>b.getY()?a:b) && stand(a)&&stand(b);
    }
    // Five physics ticks per controller pulse. Keep contact with the rungs
    // and step onto the solid landing before ordinary walking takes over.
    static boolean move(Player p,Block next,Vector horizontal,double dy){
        Block here=p.getLocation().getBlock();
        if(!rung(here))return false;
        boolean same=here.getX()==next.getX() && here.getZ()==next.getZ();
        if(same && !rung(next) && dy>0)return false;
        double speed=Math.min(same?.08:.18,horizontal.length()*.32);
        Vector v=horizontal.lengthSquared()<.0001?new Vector():horizontal.clone().normalize().multiply(speed);
        if(dy>.45 && !passable(here.getRelative(0,2,0)))return false;
        p.setVelocity(v.setY(dy>.45?(same?.29:.42):dy<-.35?-.15:.14));
        return true;
    }

    // Only install a continuous, affordable run with a known walkable exit.
    // Recheck the wall, clearance and remaining stock before each placement.
    private static final List<BlockFace> SIDES=List.of(BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST);
    private static final Set<Material> WALL=EnumSet.of(Material.STONE,Material.DEEPSLATE,Material.GRANITE,
        Material.DIORITE,Material.ANDESITE,Material.CALCITE,Material.TUFF,Material.PACKED_ICE);
    record Run(Block base,BlockFace wall,int height,Block exit){
        Block missing(Mineions plugin,Player p){
            if(!Work.safe(exit) || !Work.clear(base.getRelative(0,height,0)) ||
                !Work.clear(base.getRelative(0,height+1,0)))return null;
            Block first=null;
            int count=0;
            for(int i=0;i<height;i++){
                Block b=base.getRelative(0,i,0),support=b.getRelative(wall);
                if(!WALL.contains(support.getType()) || plugin.placed(support) || plugin.camp(support) ||
                    plugin.reserved(support) || !Work.hazardFree(b))return null;
                if(rung(b))continue;
                if(!b.getType().isAir()||plugin.camp(b)||plugin.placed(b)||plugin.reserved(b))return null;
                if(first==null)first=b;
                count++;
            }
            return count>0 && p.getInventory().containsAtLeast(new ItemStack(Material.LADDER),count)?first:null;
        }
    }
    static Run find(Mineions plugin,Player p){
        if(!p.getInventory().contains(Material.LADDER))return null;
        Block feet=p.getLocation().getBlock();
        for(BlockFace side:SIDES){
            Block base=feet.getRelative(side);
            if(!stand(base) || !base.getRelative(BlockFace.DOWN).getType().isOccluding())continue;
            for(BlockFace wall:SIDES)for(int h=2;h<=16 && feet.getY()+h+1<feet.getWorld().getMaxHeight();h++){
                Block lip=base.getRelative(0,h,0);
                if(!passable(lip) || !WALL.contains(lip.getRelative(wall).getRelative(BlockFace.DOWN).getType()))break;
                Block exit=lip.getRelative(wall);
                if(!Work.safe(exit))continue;
                Run run=new Run(base,wall,h,exit);
                if(run.missing(plugin,p)!=null)return run;
            }
        }
        return null;
    }
}
