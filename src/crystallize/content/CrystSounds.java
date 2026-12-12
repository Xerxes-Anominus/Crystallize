package crystallize.content;

import arc.audio.Sound;
import mindustry.Vars;

public final class CrystSounds {
    private static Sound grow, destroy;

    private CrystSounds() {}

    public static Sound xenoGrow() {
        if(grow == null) grow = Vars.tree.loadSound("xenos/xeno-grow1");

        return grow;
    }

    public static Sound xenoBreak() {
        if(destroy == null) destroy = Vars.tree.loadSound("xenos/xeno-break1");

        return destroy;
    }
}