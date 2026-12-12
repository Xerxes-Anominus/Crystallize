package crystallize.graphics.menu;

import static mindustry.Vars.*;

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
import arc.scene.ui.layout.Scl;
import arc.struct.Seq;
import arc.util.Disposable;
import arc.util.Time;
import mindustry.content.Blocks;
import mindustry.graphics.CacheLayer;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.Tiles;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.environment.StaticTree;
import mindustry.world.blocks.environment.StaticWall;

public class CrystMenuRenderer implements Disposable {
    private final int width = !mobile ? 100 : 60, height = !mobile ? 50 : 40;
    private final MenuConfig cfg;
    private final Camera camera = new Camera();
    private final Mat mat = new Mat();
    private final CrystMenuWeather weather;
    private final Seq<FloorPass> floorPasses = new Seq<>();

    private FrameBuffer shadows, darkBuf;
    private CacheBatch batch;
    private int cacheWall, cacheProps;
    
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
        MenuConfig.debug("Time to generate menu: @", Time.elapsed());
    }

    private static boolean isTerrainWall(Block b) {
        return b instanceof StaticWall && !(b instanceof StaticTree);
    }
    

    private void generate() {
        world.setGenerating(true);
        Tiles tiles = world.resize(width, height);
        shadows = new FrameBuffer(width, height);
        darkBuf = new FrameBuffer(width, height);

        new MenuTerrain(cfg).fill(tiles, width, height);

        world.addDarkness(tiles);
        world.setGenerating(false);
    }

    private void cache() {
        Draw.flush();
        Mat savedProj = new Mat().set(Draw.proj());

        renderShadows();
        renderDarkness();
        Draw.proj(savedProj);

        buildCaches();
    }
    
    private void renderShadows() {
        Draw.proj().setOrtho(0, 0, shadows.getWidth(), shadows.getHeight());
        shadows.begin(Color.clear);
        Draw.color(Color.black);

        for(Tile tile : world.tiles) {
            if(isTerrainWall(tile.block())) Fill.rect(tile.x + 0.5f, tile.y + 0.5f, 1, 1);
        }

        Draw.flush();
        Draw.color();
        shadows.end();
    }
    
    private void renderDarkness() {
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
    }

    private void buildCaches() {
        Batch prev = Core.batch;
        Core.batch = batch = new CacheBatch(new SpriteCache(width * height * 12, false));

        try {
            floorPasses.clear();

            for(CacheLayer layer : CacheLayer.all) {
                if(layer == CacheLayer.walls || !usesLayer(layer)) continue;
                floorPasses.add(new FloorPass(layer, buildFloorCache(layer)));
            }

            cacheWall = buildWallCache();
            cacheProps = buildPropCache();

        } finally {
            Core.batch = prev;
        }
    }

    private boolean usesLayer(CacheLayer layer) {
        for(Tile tile : world.tiles) {
            if(tile.floor().cacheLayer == layer) return true;
        }

        return false;
    }

    private int buildFloorCache(CacheLayer layer) {
        batch.beginCache();

        for(Tile tile : world.tiles) {
            Floor floor = tile.floor();
            if(floor.cacheLayer == layer) floor.drawBase(tile);
            else floor.drawNonLayer(tile, layer);
        }

        for(Tile tile : world.tiles) {
            if(tile.floor().cacheLayer == layer && !MenuTerrain.isWallOre(tile.overlay())) tile.overlay().drawBase(tile);
        }

        return batch.endCache();
    }

    private int buildWallCache() {
        batch.beginCache();

        for(Tile tile : world.tiles) {
            if(isTerrainWall(tile.block())) tile.block().drawBase(tile);
        }

        return batch.endCache();
    }
    
    private int buildPropCache() {
        batch.beginCache();

        for(int y = height - 1; y >= 0; y--) {
            for(int x = 0; x < width; x++) {
                Tile tile = world.tile(x, y);
                Block b = tile.block();
                if(b != Blocks.air && !isTerrainWall(b)) b.drawBase(tile);
            }
        }

        return batch.endCache();
    }

    public void render() {
        float scaling = Math.max(Scl.scl(4f), Math.max(Core.graphics.getWidth() / ((width - 1f) * tilesize), Core.graphics.getHeight() / ((height - 1f) * tilesize)));
        camera.position.set(width * tilesize / 2f, height * tilesize / 2f);
        camera.resize(Core.graphics.getWidth() / scaling, Core.graphics.getHeight() / scaling);
        weather.update();
        mat.set(Draw.proj());
        Draw.flush();
        Camera prevCamera = Core.camera;
        Core.camera = camera;

        try {
            Draw.proj(camera);
            batch.setProjection(camera.mat);
            drawFloor();
            Draw.color();
            drawBuffer(shadows);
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
        if(renderer.animateWater) renderer.effectBuffer.resizeCheck(Core.graphics.getWidth(), Core.graphics.getHeight());

        for(FloorPass pass : floorPasses) {
            pass.layer.begin();
            batch.beginDraw();
            batch.drawCache(pass.cache);
            batch.endDraw();
            pass.layer.end();
        }
    }

    private void drawDarkness() {
        if(cfg.wallDarkness <= 0f) return;
        Draw.flush();
        Draw.color();
        drawBuffer(darkBuf);
        Draw.flush();
    }
    
    private void drawBuffer(FrameBuffer buffer) {
        Draw.rect(Draw.wrap(buffer.getTexture()),
            width * tilesize / 2f - 4f, height * tilesize / 2f - 4f,
            width * tilesize, -height * tilesize);
    }

    @Override
    public void dispose() {
        weather.dispose();
        batch.dispose();
        shadows.dispose();
        darkBuf.dispose();
    }
}