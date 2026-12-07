package crystallize.world.xeno;

import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Interp;
import arc.math.Mathf;
import arc.math.Rand;
import arc.struct.Seq;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import crystallize.CrystPlanets;
import crystallize.CrystSounds;
import crystallize.graphics.CrystGradient;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.world.Block;

public class XenoBlock extends Block {
    public XenoBlock(String name) {
        super(name);
        drawTeamOverlay = false;
        createRubble = false;
        update = true;
        solid = true;
        emitLight = true;
        lightRadius = 16f * size;
        lightColor = Color.valueOf("ae16d2");

        
        growSound = CrystSounds.xenoGrow();
        shatterSound = CrystSounds.xenoBreak();
        breakSound = CrystSounds.xenoBreak();    
        destroySound = CrystSounds.xenoBreak();  
    }

    public float lifetime = 15f * 60f;

    public Seq<CrystGradient> gradients = new Seq<>();
    public boolean gradientEnabled = true;

    
    
    public Sound growSound;
    public float growSoundVolume = 1f;
    
    public float growSoundCooldown = 4f;
    
    public Sound shatterSound;
    public float shatterSoundVolume = 0.6f;

    
    public boolean crystalSpawn = true;
    
    public float spawnSecondsPerSize = 0.25f;
    
    public float spawnRevealAt = 0.6f;
    public Color spikeColor = Color.valueOf("ae16d2");
    public Color spikeDark = Color.valueOf("59169c");
    public Color spikeLight = Color.valueOf("ecb3ff");

    private float lastGrowSound = -99999f;

    private static final int
    SP_X = 0, SP_Y = 1, SP_H = 2, SP_W = 3, SP_LEAN = 4, SP_DELAY = 5, SP_FRAG = 6,
    FRAGS = 3, FRAG_STRIDE = 4, SP_LEN = SP_FRAG + FRAGS * FRAG_STRIDE;

    public CrystGradient gradientFor(String key) {
        return gradientFor(key, null);
    }

    public CrystGradient gradientFor(String key1, String key2) {
        return gradientFor(key1, key2, null);
    }

    public CrystGradient gradientFor(String key1, String key2, String key3) {
        if(!gradientEnabled || Vars.headless) return null;
        CrystGradient g = CrystGradient.find(gradients, key1, key2, key3);
        return g.enabled ? g : null;
    }

    protected boolean crystalSpawnHere() {
        return crystalSpawn && !Vars.headless && Vars.state.getPlanet() == CrystPlanets.virelith;
    }

    public class XenoBuild extends Building {
        public XenoBuild owner;
        private float lifetimer;

        
        private Seq<float[]> spikes;
        private float spawnStart, spawnDuration;
        private boolean spawnShattered;

        public void dying() {
            if(owner != null && owner.isValid()) {
                lifetimer = 0f;
                return;
            }

            lifetimer += Time.delta;
            if(lifetimer >= lifetime) kill();
        }

        @Override
        public void created() {
            super.created();
            startSpawn();
        }

        @Override
        public void updateTile() {
            super.updateTile();
            dying();
        }

        
        
        

        private void startSpawn() {
            
            if(Vars.headless || Vars.world.isGenerating() || Vars.state.isEditor() || !Vars.state.isGame()) return;

            float now = Time.time;
            if(growSound != null && now - lastGrowSound >= growSoundCooldown) {
                lastGrowSound = now;
                growSound.at(x, y, Mathf.random(0.92f, 1.08f), growSoundVolume);
            }

            if(!crystalSpawnHere()) return;

            int s = block.size;
            spawnStart = now;
            spawnDuration = Math.max(1f, s * spawnSecondsPerSize * 60f);
            spawnShattered = false;

            Rand r = new Rand(tile.pos() * 7919L + 13L);
            int count = Math.round(3f + s * s * 1.6f);
            float spread = s * Vars.tilesize / 2f * 0.88f;
            float heightScale = 0.8f + s * 0.22f;

            spikes = new Seq<>(count);
            for(int i = 0; i < count; i++) {
                float[] sp = new float[SP_LEN];
                sp[SP_X] = (r.nextFloat() * 2f - 1f) * spread;
                sp[SP_Y] = (r.nextFloat() * 2f - 1f) * spread;
                sp[SP_H] = Vars.tilesize * (0.9f + r.nextFloat() * 1.1f) * heightScale;
                sp[SP_W] = Vars.tilesize * (0.28f + r.nextFloat() * 0.3f);
                sp[SP_LEAN] = (r.nextFloat() * 2f - 1f) * sp[SP_H] * 0.25f;
                sp[SP_DELAY] = r.nextFloat() * 0.4f;

                float away = Mathf.angle(sp[SP_X], sp[SP_Y]);
                for(int f = 0; f < FRAGS; f++) {
                    int o = SP_FRAG + f * FRAG_STRIDE;
                    sp[o] = away + (r.nextFloat() - 0.5f) * 100f;                 
                    sp[o + 1] = Vars.tilesize * (0.8f + r.nextFloat() * 1.4f);    
                    sp[o + 2] = (r.nextFloat() * 2f - 1f) * 360f;                 
                    sp[o + 3] = 0.3f + 0.3f * f + r.nextFloat() * 0.1f;           
                }
                spikes.add(sp);
            }
            
            spikes.sort((a, b) -> Float.compare(b[SP_Y], a[SP_Y]));
        }

        
        public boolean spawnHidden() {
            if(spikes == null) return false;
            float t = (Time.time - spawnStart) / spawnDuration;
            return t < Mathf.clamp(spawnRevealAt, 0.05f, 0.95f);
        }

        



        public boolean drawSpawn() {
            if(spikes == null) return false;

            float t = (Time.time - spawnStart) / spawnDuration;
            if(t >= 1f) {
                spikes = null;
                return false;
            }
            t = Math.max(t, 0f);

            float reveal = Mathf.clamp(spawnRevealAt, 0.05f, 0.95f);
            boolean hidden = t < reveal;
            float rise = Mathf.clamp(t / reveal);
            float shat = hidden ? 0f : (t - reveal) / (1f - reveal);

            if(!hidden && !spawnShattered) {
                spawnShattered = true;
                if(shatterSound != null) shatterSound.at(x, y, Mathf.random(0.9f, 1.1f), shatterSoundVolume);
            }

            float pz = Draw.z();
            float sizePx = block.size * Vars.tilesize;

            
            Draw.z(Layer.bullet - 1f);
            Drawf.shadow(x, y, sizePx * 1.15f, (hidden ? Mathf.clamp(rise * 2.5f) : 1f - shat) * 0.55f);

            for(int i = 0; i < spikes.size; i++) {
                float[] sp = spikes.get(i);

                if(hidden) {
                    float p = Mathf.clamp((rise - sp[SP_DELAY]) / 0.6f);
                    if(p <= 0f) continue;
                    float e = Interp.pow3Out.apply(p);
                    drawSpike(x + sp[SP_X], y + sp[SP_Y], sp[SP_H] * e, sp[SP_W] * (0.55f + 0.45f * e), sp[SP_LEAN] * e);
                } else {
                    
                    float stub = 1f - Mathf.clamp(shat * 4f);
                    if(stub > 0f) {
                        drawSpike(x + sp[SP_X], y + sp[SP_Y], sp[SP_H] * stub * 0.5f, sp[SP_W] * stub, sp[SP_LEAN] * stub * 0.5f);
                    }
                }
            }

            if(!hidden) {
                Draw.z(Layer.effect);
                float s = Interp.pow2Out.apply(shat);
                float alpha = 1f - Interp.pow2In.apply(shat);

                
                for(int i = 0; i < spikes.size; i++) {
                    float[] sp = spikes.get(i);
                    for(int f = 0; f < FRAGS; f++) {
                        int o = SP_FRAG + f * FRAG_STRIDE;
                        float along = sp[o + 3];
                        float ox = x + sp[SP_X] + sp[SP_LEAN] * along;
                        float oy = y + sp[SP_Y] + sp[SP_H] * along;
                        float dist = sp[o + 1] * s;

                        float fx = ox + Angles.trnsx(sp[o], dist);
                        float fy = oy + Angles.trnsy(sp[o], dist) + 6f * s - 10f * s * s;
                        float rot = sp[o + 2] * s;
                        float rad = sp[SP_W] * (1.1f - 0.7f * shat);

                        Draw.color(Tmp.c1.set(spikeColor).lerp(spikeLight, f / 2f), alpha);
                        Fill.tri(
                        fx + Angles.trnsx(rot, rad * 1.3f), fy + Angles.trnsy(rot, rad * 1.3f),
                        fx + Angles.trnsx(rot + 135f, rad), fy + Angles.trnsy(rot + 135f, rad),
                        fx + Angles.trnsx(rot + 235f, rad * 0.8f), fy + Angles.trnsy(rot + 235f, rad * 0.8f));
                    }
                }

                
                float flash = 1f - Mathf.clamp(shat * 3f);
                if(flash > 0f) {
                    Draw.color(Color.white, flash * 0.45f);
                    Fill.square(x, y, sizePx / 2f);
                }
                Draw.color(spikeLight, (1f - shat) * 0.6f);
                Lines.stroke(0.3f + 1.6f * (1f - shat));
                Lines.circle(x, y, sizePx * (0.45f + 0.9f * s));
            }

            Draw.z(pz);
            Draw.reset();
            return hidden;
        }

        
        protected void drawSpike(float bx, float by, float h, float w, float lean) {
            float tx = bx + lean, ty = by + h;
            float fy = by - w * 0.55f;

            Draw.color(spikeDark);
            Fill.tri(bx - w, by, bx, fy, tx, ty);
            Draw.color(spikeColor);
            Fill.tri(bx, fy, bx + w, by, tx, ty);

            Lines.stroke(Math.max(0.4f, w * 0.12f));
            Draw.color(spikeLight, 0.8f);
            Lines.line(bx, fy, tx, ty);
            Draw.color();
        }

        @Override
        public void draw() {
            if(drawSpawn()) return;

            CrystGradient g = gradientFor("body");
            if(g == null) {
                super.draw();
                return;
            }

            TextureRegion region = block.variants == 0 || block.variantRegions == null
                ? block.region
                : block.variantRegions[Mathf.randomSeed(tile.pos(), 0, Math.max(0, block.variantRegions.length - 1))];

            g.draw(region, x, y, drawrot(), x, y, block.size * Vars.tilesize);
            drawTeamTop();
        }

        @Override
        public void write(Writes w) {
            super.write(w);
            w.f(lifetimer);
        }

        @Override
        public void read(Reads r, byte re) {
            super.read(r, re);
            lifetimer = r.f();
        }
    }
}
