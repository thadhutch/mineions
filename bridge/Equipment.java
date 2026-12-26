package world.mineions;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import java.util.*;

final class Equipment {
    static int rank(Material type,String suffix){
        String n=type.name();
        if(n.equals(suffix) && (type==Material.SHIELD || type==Material.BOW))return 1;
        if(!n.endsWith("_"+suffix))return 0;
        return switch(n.substring(0,n.length()-suffix.length()-1)){
            case "NETHERITE" -> 8;
            case "DIAMOND" -> 7;
            case "IRON" -> 6;
            case "COPPER" -> 5;
            case "STONE","CHAINMAIL" -> 4;
            case "GOLDEN" -> 3;
            case "WOODEN","LEATHER" -> 2;
            default -> 0;
        };
    }
    static int remaining(ItemStack stack){
        int limit=stack.getType().getMaxDurability();
        return stack.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable m && !m.isUnbreakable()?
            Math.max(0,limit-m.getDamage()):limit;
    }
    static boolean wornOut(ItemStack stack){
        int max=stack.getType().getMaxDurability();
        return max>0 && remaining(stack)<=Math.max(4,max/10);
    }
    private static boolean protectedItem(ItemStack stack){
        if(!stack.hasItemMeta())return false;
        var pristine=stack.clone();
        pristine.resetData(io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE);
        return pristine.hasItemMeta();
    }
    static int best(Player p,String type){
        int slot=-1,score=0;
        for(int i=0;i<36;i++){
            ItemStack item=p.getInventory().getItem(i);
            if(item==null)continue;
            int value=rank(item.getType(),type);
            if(value==0)continue;
            value=value*10000+remaining(item);
            if(value>score){slot=i;score=value;}
        }
        return slot;
    }
    static void wear(Player p){
        var inv=p.getInventory();
        ItemStack shield=inv.getItemInOffHand();
        if(shield.isEmpty() || shield.getType()==Material.SHIELD && wornOut(shield) && !protectedItem(shield)){
            int i=best(p,"SHIELD");
            if(i>=0 && (shield.isEmpty() || !wornOut(inv.getItem(i)))){
                inv.setItemInOffHand(inv.getItem(i));inv.setItem(i,shield);
            }
        }
        for(String part:List.of("HELMET","CHESTPLATE","LEGGINGS","BOOTS")){
            EquipmentSlot slot=switch(part){
                case "HELMET" -> EquipmentSlot.HEAD;
                case "CHESTPLATE" -> EquipmentSlot.CHEST;
                case "LEGGINGS" -> EquipmentSlot.LEGS;
                default -> EquipmentSlot.FEET;
            };
            int i=best(p,part);
            if(i<0)continue;
            ItemStack old=inv.getItem(slot),next=inv.getItem(i);
            if(!old.isEmpty() && (protectedItem(old) || rank(old.getType(),part)==0 ||
                rank(old.getType(),part)>rank(next.getType(),part) ||
                rank(old.getType(),part)==rank(next.getType(),part) && (!wornOut(old) || wornOut(next))))continue;
            inv.setItem(i,old);inv.setItem(slot,next);
        }
    }
    static void fight(Player p,Enemy e,boolean strike){
        var inv=p.getInventory();
        int weapon=best(p,"SWORD");
        if(weapon<0)weapon=best(p,"AXE");
        if(weapon<0)weapon=best(p,"PICKAXE");
        if(p.hasActiveItem() && p.getActiveItem().getType()!=Material.SHIELD)p.clearActiveItem();
        if(weapon>=0 && inv.getHeldItemSlot()!=weapon)Mineions.equip(p,weapon);
        var dir=e.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector());
        if(dir.lengthSquared()>.01){
            Location look=p.getEyeLocation().setDirection(dir);
            p.setRotation(look.getYaw(),look.getPitch());
        }
        if(strike){lower(p);return;}
        if(!p.hasActiveItem() && inv.getItemInOffHand().getType()==Material.SHIELD &&
            !p.hasCooldown(Material.SHIELD) && p.hasLineOfSight(e))p.startUsingItem(EquipmentSlot.OFF_HAND);
    }
    static void lower(Player p){
        if(p.hasActiveItem()&&p.getActiveItem().getType()==Material.SHIELD)p.clearActiveItem();
    }
}
