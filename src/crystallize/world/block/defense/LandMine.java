package crystallize.world.block.defense;

import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.util.Time;
import crystallize.type.unit.burrow.BurrowUnitType;
import crystallize.world.meta.CrystStat;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.world.Block;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

public class LandMine extends Block {
    public float triggerRadius = 10f;
    public float blastRadius = 40f;
    public float burrowDamage = 600f;
    
    public float groundDamageFraction = 0.25f;
    public float chainRadius = 56f;
    public float chainDelay = 6f;
    public float shake = 4f;
    public Effect blastEffect = Fx.none;
    public Effect dirtEffect = LandMineFx.dirtBurst;
    public Effect craterEffect = LandMineFx.crater;

    public LandMine(String name) {
        super(name);
        update = true;
        solid = false;
        underBullets = true;
        hasShadow = false;
        group = BlockGroup.none;
        destroyEffect = Fx.none;
        targetable = false;
    }

    @Override
    public void setStats() {
        super.setStats();
        stats.add(Stat.damage, burrowDamage, StatUnit.none);
        stats.add(Stat.range, blastRadius / Vars.tilesize, StatUnit.blocks);
        stats.add(CrystStat.groundDamageMultiplier, groundDamageFraction * 100f, StatUnit.percent);
    }

    @Override
    public void drawPlace(int x, int y, int rotation, boolean valid) {
        super.drawPlace(x, y, rotation, valid);
        Lines.stroke(1f);
        Drawf.dashCircle(x * Vars.tilesize + offset, y * Vars.tilesize + offset, blastRadius, Pal.remove);
    }

    public class LandMineBuild extends Building {
        public boolean triggered = false;

        @Override
        public void updateTile() {
            if(triggered) return;
            
            if(((int)Time.time + id) % 3 != 0) return;

            if(burrowedEnemyNearby()) detonate();
        }

        private boolean burrowedEnemyNearby() {
            float r = triggerRadius;
            boolean[] hit = {false};

            Units.nearbyEnemies(team, x - r, y - r, r * 2f, r * 2f, u -> {
                if(hit[0] || !u.isValid()) return;

                if(u.type instanceof BurrowUnitType b && b.isBurrowed(u) && u.within(this, r)) {
                    hit[0] = true;
                }
            });

            return hit[0];
        }

        public void detonate() {
            if(triggered || !isValid()) return;
            triggered = true;

            damageEnemies();

            Color floorColor = tile != null && tile.floor() != null ? tile.floor().mapColor : Color.gray;
            dirtEffect.at(x, y, blastRadius, floorColor);
            craterEffect.at(x, y, blastRadius, floorColor);
            blastEffect.at(x, y, blastRadius / Vars.tilesize);
            Effect.shake(shake, shake * 2f, x, y);

            triggerNeighbours();
            kill();
        }

        private void damageEnemies() {
            float r = blastRadius;

            Units.nearbyEnemies(team, x - r, y - r, r * 2f, r * 2f, u -> {
                if(!u.isValid() || !u.within(this, r)) return;

                if(u.type instanceof BurrowUnitType b && b.isBurrowed(u)) {
                    u.health -= burrowDamage;
                    if(u.health <= 0f) u.kill();

                } else if(u.isGrounded()) {
                    u.damage(burrowDamage * groundDamageFraction);
                }
            });
        }
        
        private void triggerNeighbours() {
            Vars.indexer.eachBlock(team, x, y, chainRadius,
                b -> b instanceof LandMineBuild m && m != this && !m.triggered,
                b -> Time.run(chainDelay, () -> {
                    if(b.isValid()) ((LandMineBuild)b).detonate();
                }));
        }

        @Override
        public void draw() {
            Draw.z(Layer.blockUnder);
            Draw.rect(block.region, x, y);
            Draw.reset();
        }
    }
}