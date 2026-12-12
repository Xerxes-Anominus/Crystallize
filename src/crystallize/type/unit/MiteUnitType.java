package crystallize.type.unit;

import crystallize.world.xeno.env.XenoCoreZone;
import crystallize.world.xeno.grow.XenoCore.XenoCoreBuild;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.gen.Unit;
import mindustry.world.Block;
import mindustry.world.Tile;

public class MiteUnitType extends XenoUnitType {
    public Block core = Blocks.coreShard;

    public MiteUnitType(String name) {
        super(name);
    }

    @Override
    public void update(Unit unit) {
        if(core != null && !unit.hasEffect(StatusEffects.unmoving)) settle(unit);

        super.update(unit);
    }
    
    private void settle(Unit unit) {
        Tile t = Vars.world.tileWorld(unit.x, unit.y);

        if(t == null || t.build instanceof XenoCoreBuild) return;
        if(!(t.floor() instanceof XenoCoreZone)) return;
        
        if(Vars.net.client()) return;

        t.setNet(core, unit.team, 0);
        unit.kill();
    }
}