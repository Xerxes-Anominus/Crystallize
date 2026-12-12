package crystallize.graphics.menu;

import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.noise.Simplex;
import mindustry.content.Blocks;
import mindustry.world.Block;
import mindustry.world.CachedTile;
import mindustry.world.Tile;
import mindustry.world.Tiles;
import mindustry.world.blocks.environment.Floor;

final class MenuTerrain {
    private final MenuConfig cfg;

    private final int baseSeed, oreSeed, themeSeed, poolSeed;
    
    private final Block[] main, sec;
    
    private final Block ore1, ore2, wallOre1, wallOre2;
    private final double oreLimit1, oreLimit2, wallOreLimit1, wallOreLimit2;
    
    private Block floorBlock, wall, ore;
    private Floor floor;

    MenuTerrain(MenuConfig cfg) {
        this.cfg = cfg;

        int offset = Mathf.random(100000);
        baseSeed = offset;
        oreSeed = offset + 1;
        themeSeed = offset + 2;
        poolSeed = offset + 3;

        main = !cfg.primary.isEmpty() ? cfg.primary.random() : cfg.secondary.random();
        sec = !cfg.secondary.isEmpty() ? cfg.secondary.random() : main;

        Seq<Block> floorOres = cfg.ores.select(o -> !isWallOre(o));
        Seq<Block> wallOres = cfg.ores.select(MenuTerrain::isWallOre);
        ore1 = floorOres.isEmpty() ? null : floorOres.random();
        ore2 = floorOres.size > 1 ? floorOres.select(o -> o != ore1).random() : ore1;
        wallOre1 = wallOres.isEmpty() ? null : wallOres.random();
        wallOre2 = wallOres.size > 1 ? wallOres.select(o -> o != wallOre1).random() : wallOre1;

        oreLimit1 = Mathf.random(0.65f, 0.85f);
        oreLimit2 = Mathf.random(0.65f, 0.85f);
        wallOreLimit1 = Mathf.random(0.55f, 0.7f);
        wallOreLimit2 = Mathf.random(0.55f, 0.7f);
    }

    static boolean isWallOre(Block b) {
        return b instanceof Floor f && f.wallOre;
    }
    
    void fill(Tiles tiles, int width, int height) {
        for(int x = 0; x < width; x++) {
            for(int y = 0; y < height; y++) {
                generate(x, y);

                Tile tile = new CachedTile();
                tiles.set(x, y, tile);
                tile.x = (short)x;
                tile.y = (short)y;
                tile.setFloor(floor);
                tile.setBlock(wall);
                tile.setOverlay(ore);
            }
        }
    }

    private void generate(int x, int y) {
        floorBlock = main[0];
        wall = Blocks.air;
        ore = Blocks.air;

        applyThemes(x, y);
        applyPools(x, y);
        floor = floorBlock.asFloor();
        applyOres(x, y);
        applyDecor(x, y);
    }
    
    private void applyThemes(int x, int y) {
        if(Simplex.noise2d(baseSeed, 3, 0.5, 1 / 20.0, x, y) > 0.5) {
            wall = main[1];
        }

        if(Simplex.noise2d(themeSeed, 3, 0.5, 1 / 20.0, x, y) > 0.5) {
            floorBlock = sec[0];
            if(wall != Blocks.air) wall = sec[1];
        }
    }

    private void applyPools(int x, int y) {
        boolean pooled = false;

        for(int i = 0; i < cfg.pools.size; i++) {
            MenuConfig.Pool p = cfg.pools.get(i);
            double n = Simplex.noise2d(poolSeed + i * 7, 3, 0.5, 1.0 / p.scale, x, y);

            if(n > p.threshold) {
                floorBlock = p.floor;
                pooled = true;
                if(p.carve) wall = Blocks.air;

            }else if(p.shore != null && n > p.threshold - p.shoreWidth && !pooled) {
                floorBlock = p.shore;
            }
        }
    }

    private void applyOres(int x, int y) {
        if(wall == Blocks.air && !floor.isLiquid) {
            if(ore1 != null && Simplex.noise2d(oreSeed, 3, 0.3, 1 / 30.0, x, y) > oreLimit1) ore = ore1;
            if(ore2 != null && Simplex.noise2d(oreSeed, 2, 0.2, 1 / 15.0, x, y + 99999) > oreLimit2) ore = ore2;
        }

        if(wall != Blocks.air && wall.solid) {
            if(wallOre1 != null && Simplex.noise2d(oreSeed, 3, 0.3, 1 / 20.0, x + 4242, y) > wallOreLimit1) ore = wallOre1;
            if(wallOre2 != null && Simplex.noise2d(oreSeed, 2, 0.2, 1 / 12.0, x, y + 31337) > wallOreLimit2) ore = wallOre2;
        }
    }
    
    private void applyDecor(int x, int y) {
        if(wall != Blocks.air) return;

        for(int i = 0; i < cfg.decor.size; i++) {
            MenuConfig.Decor d = cfg.decor.get(i);

            if(d.liquid != floor.isLiquid) continue;
            if(!d.floors.isEmpty() && !d.floors.contains(floorBlock)) continue;

            float chance = d.chance;

            if(d.cluster > 0f) {
                float n = Simplex.noise2d(poolSeed + 100 + i * 13, 2, 0.5, 1.0 / d.scale, x, y);
                chance *= Mathf.lerp(1f, Mathf.clamp((n - 0.5f) * 4f + 1f, 0f, 2.5f), d.cluster);
            }

            if(Mathf.chance(chance)) {
                wall = d.block;
                break;
            }
        }
    }
}