package crystallize.ai;

import crystallize.type.unit.segment.SegmentBodyType;
import mindustry.entities.units.AIController;

public class SegmentBodyAI extends AIController {
    @Override
    public void updateMovement() {}

    @Override
    public void updateTargeting() {
        if(unit.type instanceof SegmentBodyType t && t.independentWeapons) {
            super.updateTargeting();
            return;
        }

        target = null;
        unit.isShooting = false;

        for(var mount : unit.mounts) {
            mount.shoot = false;
            mount.rotate = false;
        }
    }
}