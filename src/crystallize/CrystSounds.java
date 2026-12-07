package crystallize;

import arc.audio.Sound;
import mindustry.Vars;





public class CrystSounds {
    private static Sound grow, breaks;

    
    public static Sound xenoGrow() {
        if(grow == null) grow = Vars.tree.loadSound("xenos/xeno-grow1");
        return grow;
    }

    
    public static Sound xenoBreak() {
        if(breaks == null) breaks = Vars.tree.loadSound("xenos/xeno-break1");
        return breaks;
    }
}
