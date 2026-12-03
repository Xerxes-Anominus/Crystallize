package crystallize.world.block.defense;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Time;
import crystallize.world.meta.CrystStat;
import mindustry.content.StatusEffects;
import mindustry.gen.Building;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.StatusEffect;
import mindustry.world.Block;
import mindustry.world.meta.BlockGroup;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

public class TileRadar extends Block {
    public TileRadar(String name) {
        super(name);
        update = true;
        solid = true;
        group = BlockGroup.projectors;
    }
    
    public float radius = 80f;
    public float markTime = 60f;
    public float rotateSpeed = 2f;

    public StatusEffect markEffect = StatusEffects.none;
    public float markDuration = 120f;
    
    public Color radarColor = Color.valueOf("6dffa8");
    public Color blipColor = Pal.remove;
    public float idleAlpha = 0.14f;
    public float activeAlpha = 0.65f;
    public float sweepArc = 70f;
    public boolean drawRadarEffect = true;

    public TextureRegion baseRegion, rotateRegion;
    
    @Override
    public void load() {
        super.load();
        baseRegion = Core.atlas.find(name);
        rotateRegion = Core.atlas.find(name + "-rotate");
    }

    @Override
    public TextureRegion[] icons() {
        return new TextureRegion[]{baseRegion, rotateRegion};
    }

    @Override
    public void drawPlace(int x, int y, int rotation, boolean valid) {
        super.drawPlace(x, y, rotation, valid);
        Drawf.dashCircle(x * 8 + offset, y * 8 + offset, radius, Pal.accent);
    }

    @Override
    public void setStats() {
        super.setStats();
        stats.add(Stat.range, radius / 8f, StatUnit.blocks);
        stats.add(CrystStat.markTime, markTime / 60f, StatUnit.seconds);
        stats.add(CrystStat.markDuration, markDuration, StatUnit.seconds);
    }

    public class TileRadarBuild extends Building {
        public float timer = 0f;
        public float spin = 0f;
        public float smoothEfficiency = 0f;
        
        public float radarAlpha = 0f;
        public float ping = 0f;
        public float tap = 0f;
        public float selectLevel = 0f;
        public float lastSelect = -999f;
        public final Seq<Unit> blips = new Seq<>();

        @Override
        public void updateTile() {
            smoothEfficiency = Mathf.lerpDelta(smoothEfficiency, efficiency, 0.08f);
            spin += smoothEfficiency * rotateSpeed * Time.delta;

            ping = Mathf.approachDelta(ping, 0f, 1f / Math.max(markTime * 1.6f, 1f));
            tap = Mathf.approachDelta(tap, 0f, 1f / 45f);
            selectLevel = Mathf.lerpDelta(selectLevel, Time.time - lastSelect < 3f ? 1f : 0f, 0.15f);
            if (ping <= 0f && blips.size > 0) blips.clear();

            float level = Math.max(ping, Math.max(tap, selectLevel));
            float target = smoothEfficiency * Mathf.lerp(idleAlpha, activeAlpha, level);
            radarAlpha = Mathf.lerpDelta(radarAlpha, target, 0.12f);

            if (efficiency <= 0f) return;

            timer += edelta();
            if (timer >= markTime) {
                timer %= markTime;
                mark();
            }
        }

        public void mark() {
            blips.clear();

            Groups.unit.intersect(x - radius, y - radius, 2f * radius, 2f * radius).each(u -> {
                if (u.team != team && !u.dead() && Mathf.dst(u.x, u.y, x, y) < radius) {
                    blips.add(u);
                    if (markEffect != StatusEffects.none) u.apply(markEffect, markDuration);
                }
            });

            if (blips.size > 0) ping = 1f;
        }

        @Override
        public void tapped() {
            tap = 1f;
        }

        @Override
        public void draw() {
            Draw.rect(baseRegion, x, y);
            Draw.z(Layer.turret);
            Draw.rect(rotateRegion, x, y, spin);

            if (drawRadarEffect) drawRadar();
        }

        public void drawRadar() {
            float a = radarAlpha;
            if (a < 0.01f && tap <= 0f) return;

            float r = radius;
            float level = Math.max(ping, Math.max(tap, selectLevel));

            Draw.z(Layer.blockOver);
            Draw.color(radarColor);
            
            Draw.alpha(a * 0.16f);
            Fill.circle(x, y, r);
            
            int slices = 16;
            float step = sweepArc / slices;
            for (int i = 0; i < slices; i++) {
                float f = 1f - i / (float) slices;
                Draw.alpha(a * 0.5f * f * f);
                Fill.arc(x, y, r, step / 360f, spin - (i + 1) * step);
            }
            
            Lines.stroke(1.2f);
            Draw.alpha(Math.min(1f, a * 1.3f));
            Lines.lineAngle(x, y, spin, r);
            
            Lines.stroke(1f);
            Draw.alpha(a * 0.9f);
            Lines.circle(x, y, r);
            Draw.alpha(a * 0.35f);
            Lines.circle(x, y, r * 0.33f);
            Lines.circle(x, y, r * 0.66f);
            Draw.alpha(a * 0.2f);
            Lines.line(x - r, y, x + r, y);
            Lines.line(x, y - r, x, y + r);
            
            float f = markTime > 0f ? Mathf.clamp(timer / markTime) : 0f;
            Lines.stroke(0.5f + 1.5f * (1f - f));
            Draw.alpha(a * (1f - f) * (0.5f + 0.5f * level));
            Lines.circle(x, y, r * Interp.pow2Out.apply(f));
            
            if (tap > 0f) {
                float tf = 1f - tap;
                Lines.stroke(1f + 2.5f * tap);
                Draw.alpha(tap * 0.9f);
                Lines.circle(x, y, r * Interp.pow3Out.apply(tf));
                Draw.alpha(tap * 0.35f);
                Fill.circle(x, y, r * Interp.pow3Out.apply(tf));
            }
            
            if (ping > 0f) {
                for (int i = 0; i < blips.size; i++) {
                    Unit u = blips.get(i);
                    if (u == null || !u.isValid() || !within(u, r)) continue;

                    float ang = Angles.angle(x, y, u.x, u.y);
                    float glow = 1f - Mathf.mod(spin - ang, 360f) / 360f;
                    glow = glow * glow * glow;
                    float ba = Mathf.clamp(smoothEfficiency * ping * (0.45f + 0.55f * glow) * (0.7f + 0.3f * level));
                    float size = u.hitSize / 2f + 3f + (1f - glow) * 2f;

                    Draw.color(blipColor);
                    Draw.alpha(ba * 0.25f);
                    Lines.stroke(0.8f);
                    Lines.line(x, y, u.x, u.y);
                    Draw.alpha(ba);
                    Lines.stroke(1.2f);
                    Lines.square(u.x, u.y, size, 45f + Time.time * 1.5f);
                    Fill.circle(u.x, u.y, 1.8f);
                    Draw.alpha(ba * 0.35f);
                    Lines.circle(u.x, u.y, size + 2f + Mathf.absin(Time.time, 6f, 2f));
                }
            }

            Draw.reset();
        }

        @Override
        public void drawSelect() {
            lastSelect = Time.time;
            Drawf.dashCircle(x, y, radius, team.color);
        }

        @Override
        public boolean shouldConsume() {
            return true;
        }
    }
}