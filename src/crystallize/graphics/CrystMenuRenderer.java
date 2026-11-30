package crystallize.graphics;

import arc.Core;
import arc.graphics.Blending;
import arc.graphics.Camera;
import arc.graphics.Color;
import arc.graphics.Texture.TextureFilter;
import arc.graphics.g2d.Batch;
import arc.graphics.g2d.CacheBatch;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.SpriteCache;
import arc.graphics.gl.FrameBuffer;
import arc.math.Mat;
import arc.math.Mathf;
import arc.scene.ui.layout.Scl;
import arc.struct.Seq;
import arc.util.Disposable;
import arc.util.Time;
import arc.util.noise.Simplex;
import mindustry.content.Blocks;
import mindustry.graphics.CacheLayer;
import mindustry.world.Block;
import mindustry.world.CachedTile;
import mindustry.world.Tile;
import mindustry.world.Tiles;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.StaticTree;
import mindustry.world.blocks.environment.StaticWall;

import static mindustry.Vars.*;

public class CrystMenuRenderer implements Disposable {

    private final int width = !mobile ? 100 : 60, height = !mobile ? 50 : 40;

    private final MenuConfig cfg;
    private final Camera camera = new Camera();
    private final Mat mat = new Mat();
    private FrameBuffer shadows, darkBuf;
    private CacheBatch batch;
    private int cacheWall, cacheProps;
    private final Seq<FloorPass> floorPasses = new Seq<>();
    private final CrystMenuWeather weather;

    /** Floor của một cacheLayer (water, tar, slag, normal...), vẽ theo thứ tự CacheLayer.all. */
    private static class FloorPass {
        final CacheLayer layer;
        final int cache;

        FloorPass(CacheLayer layer, int cache) {
            this.layer = layer;
            this.cache = cache;
        }
    }

    public CrystMenuRenderer(MenuConfig cfg) {
        this.cfg = cfg;
        weather = new CrystMenuWeather(cfg.weather);
        Time.mark();
        generate();
        cache();
        MenuConfig.debug("[Crystallize] Time to generate menu: @", Time.elapsed());
    }

    private static boolean isWallOre(Block b) {
        return b instanceof Floor f && f.wallOre;
    }
    
    private static boolean isTerrainWall(Block b) {
        return b instanceof StaticWall && !(b instanceof StaticTree);
    }

    private static int darkness(Tile t) {
        return t.isDarkened() ? t.data : 0;
    }

    private void generate() {
        world.setGenerating(true);

        Tiles tiles = world.resize(width, height);
        shadows = new FrameBuffer(width, height);
        darkBuf = new FrameBuffer(width, height);

        int offset = Mathf.random(100000);
        int s1 = offset, s2 = offset + 1, s3 = offset + 2, s4 = offset + 3;

        Block[] main = !cfg.primary.isEmpty() ? cfg.primary.random() : cfg.secondary.random();
        Block[] sec = !cfg.secondary.isEmpty() ? cfg.secondary.random() : main;
        
        Seq<Block> floorOres = cfg.ores.select(o -> !isWallOre(o));
        Seq<Block> wallOres = cfg.ores.select(CrystMenuRenderer::isWallOre);

        final Block ore1 = floorOres.isEmpty() ? null : floorOres.random();
        final Block ore2 = floorOres.size > 1 ? floorOres.select(o -> o != ore1).random() : ore1;
        final Block wore1 = wallOres.isEmpty() ? null : wallOres.random();
        final Block wore2 = wallOres.size > 1 ? wallOres.select(o -> o != wore1).random() : wore1;

        double tr1 = Mathf.random(0.65f, 0.85f);
        double tr2 = Mathf.random(0.65f, 0.85f);
        double trw1 = Mathf.random(0.55f, 0.7f);
        double trw2 = Mathf.random(0.55f, 0.7f);

        for(int x = 0; x < width; x++) {
            for(int y = 0; y < height; y++) {
                Block floor = main[0];
                Block ore = Blocks.air;
                Block wall = Blocks.air;

                if(Simplex.noise2d(s1, 3, 0.5, 1 / 20.0, x, y) > 0.5) {
                    wall = main[1];
                }

                if(Simplex.noise2d(s3, 3, 0.5, 1 / 20.0, x, y) > 0.5) {
                    floor = sec[0];
                    if(wall != Blocks.air) wall = sec[1];
                }
                
                boolean pooled = false;
                for(int pi = 0; pi < cfg.pools.size; pi++) {
                    MenuConfig.Pool p = cfg.pools.get(pi);
                    double n = Simplex.noise2d(s4 + pi * 7, 3, 0.5, 1.0 / p.scale, x, y);
                    if(n > p.threshold) {
                        floor = p.floor;
                        pooled = true;
                        if(p.carve) wall = Blocks.air;
                    }else if(p.shore != null && n > p.threshold - p.shoreWidth && !pooled) {
                        floor = p.shore;
                    }
                }

                Floor fl = floor.asFloor();
                
                if(wall == Blocks.air && !fl.isLiquid) {
                    if(ore1 != null && Simplex.noise2d(s2, 3, 0.3, 1 / 30.0, x, y) > tr1) ore = ore1;
                    if(ore2 != null && Simplex.noise2d(s2, 2, 0.2, 1 / 15.0, x, y + 99999) > tr2) ore = ore2;
                }
                
                if(wall != Blocks.air && wall.solid) {
                    if(wore1 != null && Simplex.noise2d(s2, 3, 0.3, 1 / 20.0, x + 4242, y) > trw1) ore = wore1;
                    if(wore2 != null && Simplex.noise2d(s2, 2, 0.2, 1 / 12.0, x, y + 31337) > trw2) ore = wore2;
                }
                
                if(wall == Blocks.air) {
                    for(int di = 0; di < cfg.decor.size; di++) {
                        MenuConfig.Decor d = cfg.decor.get(di);
                        if(d.liquid != fl.isLiquid) continue;
                        if(!d.floors.isEmpty() && !d.floors.contains(floor)) continue;

                        float p = d.chance;
                        if(d.cluster > 0f) {
                            float n = (float)Simplex.noise2d(s4 + 100 + di * 13, 2, 0.5, 1.0 / d.scale, x, y);
                            p *= Mathf.lerp(1f, Mathf.clamp((n - 0.5f) * 4f + 1f, 0f, 2.5f), d.cluster);
                        }
                        if(Mathf.chance(p)) {
                            wall = d.block;
                            break;
                        }
                    }
                }

                Tile tile;
                tiles.set(x, y, (tile = new CachedTile()));
                tile.x = (short)x;
                tile.y = (short)y;
                tile.setFloor(fl);
                tile.setBlock(wall);
                tile.setOverlay(ore);
            }
        }
        
        world.addDarkness(tiles);

        world.setGenerating(false);
    }

    private void cache() {
        Draw.flush();
        Mat savedProj = new Mat().set(Draw.proj());
        
        Draw.proj().setOrtho(0, 0, shadows.getWidth(), shadows.getHeight());
        shadows.begin(Color.clear);
        Draw.color(Color.black);
        for(Tile tile : world.tiles) {
            if(isTerrainWall(tile.block())) Fill.rect(tile.x + 0.5f, tile.y + 0.5f, 1, 1);
        }
        Draw.flush();
        Draw.color();
        shadows.end();
        
        darkBuf.getTexture().setFilter(TextureFilter.linear);
        Draw.proj().setOrtho(0, 0, darkBuf.getWidth(), darkBuf.getHeight());
        darkBuf.begin(Color.clear);
        Draw.blend(Blending.disabled);
        for(Tile tile : world.tiles) {
            if(!tile.isDarkened()) continue;
            float a = Math.min((tile.data + 0.5f) / 4f, 1f) * cfg.wallDarkness;
            Draw.color(0f, 0f, 0f, a);
            Fill.rect(tile.x + 0.5f, tile.y + 0.5f, 1, 1);
        }
        Draw.flush();
        Draw.blend();
        Draw.color();
        darkBuf.end();

        Draw.proj(savedProj);

        Batch prev = Core.batch;
        Core.batch = batch = new CacheBatch(new SpriteCache(width * height * 12, false));

        floorPasses.clear();
        for(CacheLayer layer : CacheLayer.all) {
            if(layer == CacheLayer.walls) continue;

            boolean used = false;
            for(Tile tile : world.tiles) {
                if(tile.floor().cacheLayer == layer) {
                    used = true;
                    break;
                }
            }
            if(!used) continue;

            batch.beginCache();
            for(Tile tile : world.tiles) {
                Floor floor = tile.floor();
                if(floor.cacheLayer == layer) floor.drawBase(tile);
                else floor.drawNonLayer(tile, layer);
            }

            for(Tile tile : world.tiles) {
                if(tile.floor().cacheLayer == layer && !isWallOre(tile.overlay())) tile.overlay().drawBase(tile);
            }
            floorPasses.add(new FloorPass(layer, batch.endCache()));
        }

        batch.beginCache();
        for(Tile tile : world.tiles) {
            if(isTerrainWall(tile.block())) tile.block().drawBase(tile);
        }
        cacheWall = batch.endCache();
        
        batch.beginCache();
        for(int y = height - 1; y >= 0; y--) {
            for(int x = 0; x < width; x++) {
                Tile tile = world.tile(x, y);
                Block b = tile.block();
                if(b != Blocks.air && !isTerrainWall(b)) b.drawBase(tile);
            }
        }
        cacheProps = batch.endCache();

        Core.batch = prev;
    }

    private void drawDarkness() {
        if(cfg.wallDarkness <= 0f) return;
        Draw.flush();
        Draw.color();
        Draw.rect(Draw.wrap(darkBuf.getTexture()),
        width * tilesize / 2f - 4f, height * tilesize / 2f - 4f,
        width * tilesize, -height * tilesize);
        Draw.flush();
    }

    public void render() {
        float scaling = Math.max(Scl.scl(4f), Math.max(Core.graphics.getWidth() / ((width - 1f) * tilesize), Core.graphics.getHeight() / ((height - 1f) * tilesize)));
        camera.position.set(width * tilesize / 2f, height * tilesize / 2f);
        camera.resize(Core.graphics.getWidth() / scaling, Core.graphics.getHeight() / scaling);

        weather.update();

        mat.set(Draw.proj());
        Draw.flush();

        //shader của cacheLayer và weather đọc Core.camera, nên đổi sang camera của menu trong lúc vẽ
        Camera prevCamera = Core.camera;
        Core.camera = camera;
        try {
            Draw.proj(camera);
            batch.setProjection(camera.mat);

            drawFloor();

            Draw.color();
            Draw.rect(Draw.wrap(shadows.getTexture()),
            width * tilesize / 2f - 4f, height * tilesize / 2f - 4f,
            width * tilesize, -height * tilesize);
            Draw.flush();

            weather.drawUnder();
            Draw.flush();

            batch.beginDraw();
            batch.drawCache(cacheWall);
            batch.drawCache(cacheProps);
            batch.endDraw();

            weather.drawOver();
            Draw.flush();

            drawDarkness();
        } finally {
            Core.camera = prevCamera;
            Draw.proj(mat);
        }

        Draw.color(0f, 0f, 0f, cfg.darkness);
        Fill.crect(0, 0, Core.graphics.getWidth(), Core.graphics.getHeight());
        Draw.color();
    }

    private void drawFloor() {
        boolean shaderLayers = renderer.animateWater;
        if(shaderLayers) renderer.effectBuffer.resizeCheck(Core.graphics.getWidth(), Core.graphics.getHeight());

        for(FloorPass pass : floorPasses) {
            pass.layer.begin();
            batch.beginDraw();
            batch.drawCache(pass.cache);
            batch.endDraw();
            pass.layer.end();
        }
    }

    @Override
    public void dispose() {
        weather.dispose();
        batch.dispose();
        shadows.dispose();
        darkBuf.dispose();
    }
}