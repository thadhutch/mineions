package world.mineions;

import org.bukkit.Bukkit;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Disposable Paper worlds only. The CLI and filesystem still use wall time. */
final class TrialClock {
    private static long epoch, started;
    private static int first, fast, normalTicks, fastTicks, transitions;
    private static boolean active;

    static long millis(){
        return active ? epoch + (Bukkit.getCurrentTick()-first)*50L : System.currentTimeMillis();
    }
    static void start(Mineions plugin,BooleanSupplier pending){
        first=Bukkit.getCurrentTick();
        epoch=System.currentTimeMillis();
        started=System.nanoTime();
        fast=plugin.getConfig().getInt("trial-rate",20);
        active=true;
        Bukkit.getScheduler().runTaskTimer(plugin,task->{
            if(!active){task.cancel();return;}
            var manager=Bukkit.getServerTickManager();
            int rate=pending.getAsBoolean()?20:fast;
            if(manager.getTickRate()!=rate){
                manager.setTickRate(rate);
                transitions++;
            }
            if(rate==20)normalTicks++;else fastTicks++;
        },1,1);
    }
    static void finish(Map<String,Object> data){
        if(!active)return;
        active=false;
        Bukkit.getServerTickManager().setTickRate(20);
        data.put("timing",Map.of("targetTPS",fast,"normalTicks",normalTicks,
            "fastTicks",fastTicks,"rateChanges",transitions,
            "elapsedSeconds",(System.nanoTime()-started)/1e9));
    }
}
