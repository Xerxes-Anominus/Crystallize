package crystallize.type.unit.segment;

import crystallize.type.unit.XenoUnitType;
import mindustry.Vars;
import mindustry.gen.Unit;
import mindustry.type.UnitType;

public class SegmentUnitType extends XenoUnitType {
    public UnitType bodyType;
    public int segments = 6;
    public float segmentSpacing = 12f;
    
    public float segmentDamageMultiplier = 0.5f;
    public boolean immortalBody = true;
    
    public boolean reconnectOnLoss = true;
    
    public boolean gradualSpawn = true;
    
    public float detachedDecay = 0.1f;

    public SegmentUnitType(String name) {
        super(name);

        SegmentChain.install();
    }
    
    public static boolean isSegmentPart(UnitType type) {
        return type instanceof SegmentUnitType || type instanceof SegmentBodyType || SegmentChain.isBodyType(type);
    }

    @Override
    public void init() {
        super.init();

        if(bodyType != null) SegmentChain.registerBodyType(bodyType);
    }

    @Override
    public void update(Unit unit) {
        super.update(unit);

        if(Vars.net.client() || bodyType == null || segments <= 0 || unit.dead) return;

        SegmentChain.ensure(unit, this);
    }
}