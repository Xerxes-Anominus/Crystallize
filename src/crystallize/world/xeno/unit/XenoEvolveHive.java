package crystallize.world.xeno.unit;

import arc.util.Nullable;
import arc.math.Mathf;
import arc.struct.EnumSet;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import crystallize.world.xeno.XenoBlock;
import crystallize.world.xeno.evolve.XenoEvolution;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.graphics.Drawf;
import mindustry.type.Liquid;
import mindustry.type.UnitType;
import mindustry.world.meta.BlockFlag;
import mindustry.world.meta.BlockGroup;

public class XenoEvolveHive extends XenoBlock {
    /** Declared as {@link Liquid} because the hjson parser only resolves content fields by their base class. */
    @Nullable
    public Liquid fluid;
    public float productionTime = 15f * 60f;
    public int maxUnits = 12;

    public XenoEvolveHive(String name) {
        super(name);
        group = BlockGroup.units;
        flags = EnumSet.of(BlockFlag.factory);
        
        config(UnitType.class, (XenoEvolveHiveBuild b, UnitType t) -> b.setBuilding(t));
    }

    public class XenoEvolveHiveBuild extends XenoBuild {
        private float productionTimer;
        private float spawnRot = Mathf.random(360f);
        
        private UnitType current;

        private UnitType pick() {
            Seq<UnitType> learned = fluid == null ? null : XenoEvolution.learnedUnits(fluid);

            return learned == null || learned.isEmpty() ? null : learned.random();
        }

        private boolean full() {
            if(maxUnits <= 0 || fluid == null) return false;
            int n = 0;

            for(UnitType t : XenoEvolution.learnedUnits(fluid)) n += team.data().countType(t);

            return n >= maxUnits;
        }
        
        private void startBuilding(UnitType t) {
            current = t;
            if(t != null) configureAny(t);
        }
        
        private void setBuilding(UnitType t) {
            current = t;
            
            if(Vars.net.client()) productionTimer = 0f;
        }

        @Override
        public void updateTile() {
            super.updateTile();

            if(!XenoEvolution.authority()) {
                if(current != null) productionTimer = Math.min(productionTimer + Time.delta * Vars.state.rules.unitBuildSpeed(team), productionTime);
                return;
            }

            if(current == null) {
                UnitType first = pick();
                if(first != null) startBuilding(first);
            }

            if(current == null || full()) return;
            productionTimer += Time.delta * Vars.state.rules.unitBuildSpeed(team);

            if(productionTimer < productionTime) return;
            productionTimer -= productionTime;
            current.spawn(team, x, y, spawnRot);
            spawnRot = Mathf.random(360f);
            startBuilding(pick());
        }

        @Override
        public void draw() {
            super.draw();

            if(spawnHidden() || current == null) return;
            Drawf.construct(this, current, spawnRot,
                productionTimer / productionTime, 1f,
                Time.time * Vars.state.rules.unitBuildSpeed(team));
        }

        @Override
        public byte version() {
            return 1;
        }

        @Override
        public void write(Writes w) {
            super.write(w);
            w.f(productionTimer);
            w.f(spawnRot);
            
            w.str(current == null ? "" : current.name);
        }

        @Override
        public void read(Reads r, byte re) {
            super.read(r, re);
            productionTimer = r.f();
            spawnRot = r.f();

            if(re >= 1) {
                String n = r.str();
                current = n == null || n.isEmpty() ? null : Vars.content.getByName(ContentType.unit, n) instanceof UnitType t ? t : null;
            }
        }
    }
}