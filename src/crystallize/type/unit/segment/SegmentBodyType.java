package crystallize.type.unit.segment;

import crystallize.ai.SegmentBodyAI;
import crystallize.type.unit.XenoUnitType;

public class SegmentBodyType extends XenoUnitType {
    public static final float DEFAULT_BUFFER = 100000f;

    public boolean independentWeapons = false;
    public float damageBuffer = DEFAULT_BUFFER;

    public SegmentBodyType(String name) {
        super(name);
        playerControllable = false;
        deathSoundVolume = 0.4f;
        aiController = SegmentBodyAI::new;
        controller = u -> new SegmentBodyAI();
    }
}