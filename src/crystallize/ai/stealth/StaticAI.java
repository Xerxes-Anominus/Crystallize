package crystallize.ai;

import mindustry.entities.units.AIController;

public class StaticAI extends AIController {
    @Override
    public void updateMovement() {
        unit.vel.setZero();

        if(target != null && unit.type.hasWeapons()) unit.lookAt(target);
    }
}