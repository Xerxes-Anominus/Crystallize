package crystallize.world.xeno;

import arc.Core;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Nullable;
import arc.util.Time;
import arc.util.Tmp;
import arc.util.io.Reads;
import arc.util.io.Writes;
import crystallize.content.CrystPlanets;
import crystallize.content.CrystSounds;
import crystallize.graphics.CrystGradient;
import crystallize.graphics.CrystSpawnFx;
import mindustry.Vars;
import mindustry.entities.Effect;
import mindustry.gen.Building;
import mindustry.world.Block;
import mindustry.world.blocks.storage.CoreBlock;
import mindustry.world.meta.BlockFlag;

public class XenoBlock extends Block {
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
    public Color spikeLight = Color.valueOf("ecb3ff");
    @Nullable
    public Effect spawnEffect;
    
    private float lastGrowSound = -99999f;

    public XenoBlock(String name) {
        super(name);
        drawTeamOverlay = false;
        createRubble = false;
        update = true;
        solid = true;
        emitLight = true;
        lightRadius = -1f;
        lightColor = Color.valueOf("ae16d2");
        growSound = CrystSounds.xenoGrow();
        shatterSound = CrystSounds.xenoBreak();
        breakSound = CrystSounds.xenoBreak();
        destroySound = CrystSounds.xenoBreak();
    }

    @Override
    public void init() {
        if(lightRadius < 0f) lightRadius = 16f * size;
        super.init();

        if(spawnEffect == null && crystalSpawn && !Vars.headless) {
            spawnEffect = CrystSpawnFx.create(size, spawnDuration(), spawnRevealAt, spikeLight, spikeColor);
        }
    }

    public float spawnDuration() {
        return Math.max(1f, size * spawnSecondsPerSize * 60f);
    }
    
    public static boolean isCore(Block b) {
        return b instanceof CoreBlock || b != null && b.flags != null && b.flags.contains(BlockFlag.core);
    }

    public CrystGradient gradientFor(String key) {
        return gradientFor(key, null, null);
    }

    public CrystGradient gradientFor(String key1, String key2) {
        return gradientFor(key1, key2, null);
    }

    public CrystGradient gradientFor(String key1, String key2, String key3) {
        return CrystGradient.resolve(gradientEnabled, gradients, key1, key2, key3);
    }

    protected boolean crystalSpawnHere() {
        return crystalSpawn && !Vars.headless && Vars.state.getPlanet() == CrystPlanets.virelith;
    }

    public class XenoBuild extends Building {
        public XenoBuild owner;

        private float lifetimer;
        private float hideUntil;
        
        public void dying() {
            if(owner != null && owner.isValid()) {
                lifetimer = 0f;
                return;
            }

            lifetimer += Time.delta;

            if(lifetimer >= lifetime) kill();
        }
        
        public void colonyAttacked(Building hit) {}

        @Override
        public void damage(float amount) {
            super.damage(amount);

            if(owner != null && owner.isValid()) owner.colonyAttacked(this);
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
            if(Vars.headless || Vars.world.isGenerating()) return;
            float now = Time.time;

            if(growSound != null && now - lastGrowSound >= growSoundCooldown) {
                lastGrowSound = now;
                growSound.at(x, y, Mathf.random(0.92f, 1.08f), growSoundVolume);
            }

            if(!crystalSpawnHere() || spawnEffect == null) return;
            if(!Core.settings.getBool("effects", true) || Core.camera == null) return;
            
            if(!Core.camera.bounds(Tmp.r1).overlaps(Tmp.r2.setCentered(x, y, spawnEffect.clip))) return;

            float dur = spawnDuration();
            float reveal = Mathf.clamp(spawnRevealAt, 0.05f, 0.95f);
            hideUntil = now + dur * reveal;
            spawnEffect.at(x, y);

            if(shatterSound != null) {
                Time.run(dur * reveal, () -> shatterSound.at(x, y, Mathf.random(0.9f, 1.1f), shatterSoundVolume));
            }
        }
        
        public boolean spawnHidden() {
            return hideUntil > Time.time;
        }

        public boolean drawSpawn() {
            return spawnHidden();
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