package crystallize.world.xeno.fluid;

import crystallize.graphics.CrystShaders;
import mindustry.Vars;
import mindustry.type.Liquid;
import mindustry.world.Tile;
import mindustry.world.blocks.environment.Floor;

public class XenoFluidFloor extends Floor {
    public XenoFluidFloor(String name) {
        super(name, 3);
        isLiquid = true;
    }
    
    public XenoFluid fluid() {
        Liquid l = liquidDrop;

        return l instanceof XenoFluid f ? f : null;
    }
    
    public static boolean is(Tile t) {
        return t != null && t.floor() instanceof XenoFluidFloor;
    }
    
    public static boolean edge(Tile t) {
        if(!is(t)) return false;

        return !is(Vars.world.tile(t.x + 1, t.y)) || !is(Vars.world.tile(t.x - 1, t.y))
            || !is(Vars.world.tile(t.x, t.y + 1)) || !is(Vars.world.tile(t.x, t.y - 1));
    }
    
    public static boolean near(Tile t) {
        if(t == null) return false;

        for(int dx = -1; dx <= 1; dx++) {
            for(int dy = -1; dy <= 1; dy++) {
                if(is(Vars.world.tile(t.x + dx, t.y + dy))) return true;
            }
        }

        return false;
    }
}