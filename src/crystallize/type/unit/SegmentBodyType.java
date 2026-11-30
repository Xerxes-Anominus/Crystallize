package crystallize.type.unit;

import crystallize.ai.SegmentBodyAI;

public class SegmentBodyType extends XenoUnitType {
    public boolean independentWeapons = false;
    
    public float damageBuffer = 100000f;

    public SegmentBodyType(String name) {
        super(name);
        playerControllable = false;
        aiController = SegmentBodyAI::new;
        controller = u -> new SegmentBodyAI();
    }
}