package world.mineions;

import com.google.gson.JsonObject;
import java.util.Random;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import static org.bukkit.Material.*;

/** Use a reachable real table. Preview on copies, commit inventory costs only after a valid result. */
final class UpgradeStation {
    private static int plain(PlayerInventory inv, Material item,int count){
        for(int i=0;i<36;i++){
            ItemStack stack=inv.getItem(i);
            if(stack!=null && stack.getType()==item && !stack.hasItemMeta() && stack.getAmount()>=count)return i;
        }
        return -1;
    }
    private static void spend(PlayerInventory inv,int slot,int count){
        ItemStack s=inv.getItem(slot);
        inv.setItem(slot,s.getAmount()==count?null:s.asQuantity(s.getAmount()-count));
    }
    static String use(Player p,JsonObject step){
        var xyz=step.getAsJsonArray("position");
        Location at=new Location(p.getWorld(),xyz.get(0).getAsInt(),xyz.get(1).getAsInt(),xyz.get(2).getAsInt());
        boolean smith=step.get("action").getAsString().equals("smith");
        if(p.getGameMode()!=GameMode.SURVIVAL || p.getEyeLocation().distanceSquared(at.toCenterLocation())>4.5*4.5 ||
                at.getBlock().getType()!=(smith?SMITHING_TABLE:ENCHANTING_TABLE) || !Homestead.visible(p,at))
            return "Need a visible "+(smith?"smithing":"enchanting")+" table within reach";
        var inv=p.getInventory();
        Material item=Material.getMaterial(step.get("item").getAsString());
        if(item==null || item.getMaxDurability()<=0 || item==SHIELD || !item.isItem())return "Expected gear";
        int slot=-1;
        for(int i=0;i<inv.getSize();i++){
            ItemStack s=inv.getItem(i);
            if(s==null || s.getType()!=item || s.getAmount()!=1)continue;
            var meta=s.getItemMeta();
            if(meta.hasDisplayName() || meta.hasItemName() || meta.hasLore() || !meta.getPersistentDataContainer().isEmpty())continue;
            if(!smith && !s.getEnchantments().isEmpty())continue;
            slot=i;break;
        }
        if(slot<0)return "No eligible "+item+" in equipment or pack";
        ItemStack source=inv.getItem(slot).clone(),result;
        if(smith){
            if(!item.name().startsWith("DIAMOND_"))return "Smith only diamond gear";
            int template=plain(inv,NETHERITE_UPGRADE_SMITHING_TEMPLATE,1), metal=plain(inv,NETHERITE_INGOT,1);
            if(template<0 || metal<0)return "Need an upgrade template and netherite ingot";
            var table=(SmithingInventory)MenuType.SMITHING.builder().location(at).build(p).getTopInventory();
            table.setInputTemplate(new ItemStack(NETHERITE_UPGRADE_SMITHING_TEMPLATE));
            table.setInputEquipment(source);
            table.setInputMineral(new ItemStack(NETHERITE_INGOT));
            result=table.getResult();
            if(result==null || !result.getType().name().equals(item.name().replace("DIAMOND_","NETHERITE_")))
                return "No matching upgrade recipe";
            spend(inv,template,1);
            spend(inv,metal,1);
        }else{
            var view=MenuType.ENCHANTMENT.builder().location(at).build(p);
            view.getTopInventory().setItem(source);
            var offers=view.getOffers();
            int i=offers.length-1;
            while(i>=0 && (offers[i]==null || offers[i].getCost()>p.getLevel() ||
                    p.getLevel()<i+1 || plain(inv,LAPIS_LAZULI,i+1)<0))i--;
            if(i<0)return "Need an available table offer, XP levels and lapis";
            result=source.enchantWithLevels(offers[i].getCost(),false,new Random((long)p.getEnchantmentSeed()+i));
            if(result.getEnchantments().isEmpty())return "No applicable enchantment";
            spend(inv,plain(inv,LAPIS_LAZULI,i+1),i+1);
            p.giveExpLevels(-i-1);
            p.setEnchantmentSeed(new Random().nextInt());
        }
        inv.setItem(slot,result.clone());
        p.swingMainHand();
        return "OK "+(smith?"Upgraded to ":"Enchanted ")+result.getType();
    }
}
