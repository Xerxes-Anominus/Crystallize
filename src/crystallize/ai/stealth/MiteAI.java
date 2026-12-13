package crystallize.ai;

import arc.struct.IntSeq;
import crystallize.world.xeno.env.XenoCoreZone;
import crystallize.world.xeno.grow.XenoCore;
import mindustry.Vars;
import mindustry.ai.Pathfinder;
import mindustry.entities.units.AIController;
import mindustry.world.Tile;

public class MiteAI extends AIController {
    @Override
    public void updateMovement() {
        pathfind(MitePathfinder.coreTile, true);
        faceMovement();
    }
    
    public static class MitePathfinder extends Pathfinder {
        public static int coreTile = -1;

        public static void addonFieldTypes() {
            if(coreTile != -1) return;

            coreTile = Pathfinder.fieldTypes.size;
            Pathfinder.fieldTypes.add(CoreZoneField::new);
        }
        
        public static class CoreZoneField extends Flowfield {
            public CoreZoneField() {
                refreshRate = 300;
            }

            @Override
            public void getPositions(IntSeq out) {
                for(Tile t : Vars.world.tiles) {
                    if(!(t.floor() instanceof XenoCoreZone)) continue;
                    if(t.block() instanceof XenoCore) continue;
                    out.add(t.array());
                }
            }
        }
    }
}