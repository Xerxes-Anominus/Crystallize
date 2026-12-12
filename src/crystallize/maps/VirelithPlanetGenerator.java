package crystallize.maps;

import arc.graphics.Color;
import arc.math.Mathf;
import arc.math.Rand;
import arc.math.geom.Vec3;
import arc.struct.Seq;
import arc.util.noise.Ridged;
import arc.util.noise.Simplex;
import crystallize.config.GameplayConfig;
import crystallize.content.CrystPlanets;
import crystallize.util.CrystContent;
import crystallize.util.CrystLog;
import crystallize.util.Hjson;
import crystallize.world.xeno.grow.XenoCore;
import crystallize.world.xeno.fluid.XenoFluidFloor;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.ctype.ContentType;
import mindustry.game.Team;
import mindustry.game.Waves;
import mindustry.maps.planet.SerpuloPlanetGenerator;
import mindustry.type.Sector;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.TileGen;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.meta.BlockFlag;

public class VirelithPlanetGenerator extends SerpuloPlanetGenerator {
    private Floor ferrite, envast, warin;
    private XenoFluidFloor xenoFluid;
    private VirelithGenRegistry registry;
    private volatile boolean loaded;

    @Override
    public void genTile(Vec3 position, TileGen tile) {
        if(!GameplayConfig.virelithGeneratorEnabled()) {
            super.genTile(position, tile);
            return;
        }

        loadContent();

        Floor selected = floorAt(position);
        tile.floor = selected;
        tile.block = selected.asFloor().wall;

        float wallNoise = Ridged.noise3d(seed + 2, position.x, position.y, position.z, 2, 22);
        if(wallNoise > GameplayConfig.virelithWallDensity()) tile.block = Blocks.air;
    }
    
    private Floor floorAt(Vec3 position) {
        float scale = GameplayConfig.virelithTerrainScale();
        float continental = Simplex.noise3d(seed, 5, 0.55, 1f / scale,
            position.x * scale, position.y * scale, position.z * scale);
        float ridge = Ridged.noise3d(seed + 1, position.x, position.y, position.z, 2, 18);

        Floor selected = ridge > 0.28f ? warin : continental > 0.02f ? envast : ferrite;

        return selected == null ? (Floor)Blocks.stone : selected;
    }

    @Override
    public void getColor(Vec3 position, Color out) {
        if(!GameplayConfig.virelithGeneratorEnabled()) {
            super.getColor(position, out);
            return;
        }

        loadContent();
        Block floor = floorAt(position);
        out.set(floor.mapColor).a(1f - floor.albedo);
    }

    @Override
    protected void generate() {
        super.generate();

        if(!GameplayConfig.virelithGeneratorEnabled()) return;

        loadContent();
        generateOres();
        generateFluid();
        generateXeno();
        configureWaves();
    }

    private void loadContent() {
        if(loaded) return;

        synchronized(this) {
            if(loaded) return;

            ferrite = floorOrStone("ferrite-floor");
            envast = floorOrStone("envast-floor");
            warin = floorOrStone("warin-floor");
            xenoFluid = CrystContent.find(ContentType.block, "xeno-fluid-floor");

            registry = VirelithGenRegistry.build(GameplayConfig.virelithOreDensity());

            if(GameplayConfig.printLog()) {
                CrystLog.info("Virelith generator: @ ore(s), @ XenoCore type(s) registered.", registry.ores.size, registry.cores.size);
            }

            loaded = true;
        }
    }

    private Floor floorOrStone(String name) {
        Block block = CrystContent.find(ContentType.block, name);

        if(!(block instanceof Floor floor)) {
            CrystLog.warn("Virelith generator: floor '@' not found, using stone.", name);
            return (Floor)Blocks.stone;
        }

        linkWall(floor);
        return floor;
    }
    
    private static void linkWall(Floor floor) {
        if(floor.wall != null && floor.wall != Blocks.air) return;

        String base = floor.name.endsWith("-floor") ? floor.name.substring(0, floor.name.length() - "-floor".length()) : floor.name;
        Block wall = Vars.content.getByName(ContentType.block, base + "-wall");

        if(wall != null) floor.wall = wall;
    }
    
    private float sectorProgress() {
        if(sector == null) return -1f;

        Sector start = CrystPlanets.virelith.sectors.find(s -> s.id == CrystPlanets.virelith.startSector);
        if(start == null) return -1f;

        float maxDistance = Math.max(0.01f, GameplayConfig.virelithXenoMaxDistance());
        return Mathf.clamp(sector.tile.v.dst(start.tile.v) / maxDistance);
    }

    private float num(Jval value, String key, float fallback) {
        return Hjson.num(value, key, fallback);
    }

    private boolean bool(Jval value, String key, boolean fallback) {
        return Hjson.bool(value, key, fallback);
    }

    private void generateOres() {
        if(registry.ores.isEmpty()) return;

        float progress = Math.max(0f, sectorProgress());
        Seq<VirelithGenRegistry.OreEntry> active = registry.ores.select(o ->
            o.chance > 0f && progress >= o.minDistance && progress <= o.maxDistance);

        for(Tile tile : tiles) {
            if(tile.overlay().itemDrop != null) tile.clearOverlay();
            if(!tile.floor().hasSurface() || tile.overlay() != Blocks.air || tile.build != null) continue;

            boolean isWall = tile.block() != Blocks.air;
            VirelithGenRegistry.OreEntry best = null;
            float bestMargin = 0f;

            for(VirelithGenRegistry.OreEntry e : active) {
                if(e.wall != isWall) continue;

                float value = Math.abs(noise(tile.x + e.offX, tile.y + e.offY, 3, 0.7, e.scale));
                float margin = value - (0.5f - e.chance * 0.42f);
                
                if(margin > bestMargin) {
                    bestMargin = margin;
                    best = e;
                }
            }

            if(best != null) tile.setOverlay(best.ore);
        }
    }

    private void generateFluid() {
        Jval config = GameplayConfig.virelithFluidConfig();
        if(!Hjson.isObject(config) || !bool(config, "enabled", true) || xenoFluid == null || sector == null) return;

        float progress = sectorProgress();
        if(progress < 0f) return;

        float minDistance = Mathf.clamp(num(config, "minDistance", 0f));
        float maxAllowed = Mathf.clamp(num(config, "maxSectorDistance", 1f));
        if(progress < minDistance || progress > maxAllowed) return;

        float chance = Mathf.lerp(num(config, "minChance", 0.025f), num(config, "maxChance", 0.16f), progress);
        float patchNoiseScale = Math.max(1f, num(config, "patchScale", 36f));
        float threshold = 0.5f - Mathf.clamp(chance) * 0.42f;

        for(Tile tile : tiles) {
            if(tile.floor().isLiquid || tile.floor().isDeep() || tile.block() != Blocks.air
                || tile.overlay() == Blocks.spawn || tile.overlay().itemDrop != null || tile.build != null) continue;

            float patch = Math.abs(noise(tile.x + 1201, tile.y - 701, 3, 0.7, patchNoiseScale));
            if(patch > threshold) tile.setFloor(xenoFluid);
        }
    }

    private void generateXeno() {
        if(!GameplayConfig.virelithXenoEnabled()) return;
        if(registry.cores.isEmpty()) {
            CrystLog.warn("Virelith generator: no XenoCore type is registered; skipping Xeno placement.");
            return;
        }

        float progress = sectorProgress();
        if(progress < 0f) return;

        int min = GameplayConfig.virelithXenoMinCores();
        int max = Math.max(min, GameplayConfig.virelithXenoMaxCores());
        int count = Mathf.round(Mathf.lerp(min, max, progress));
        if(count <= 0) return;

        Seq<VirelithGenRegistry.CoreEntry> active = registry.cores.select(c ->
            c.weight > 0f && progress >= c.minDistance && progress <= c.maxDistance);
        if(active.isEmpty()) return;

        Tile playerCore = findPlayerCore();
        float minPlayerDistance = Math.min(width, height) * 0.22f;
        float minPlayerDistance2 = minPlayerDistance * minPlayerDistance;
        float spacing = GameplayConfig.virelithXenoMinSpacing();
        float spacing2 = spacing * spacing;
        
        Seq<Tile> candidates = new Seq<>();

        for(Tile tile : tiles) {
            if(tile.build != null || tile.floor().isLiquid || tile.floor().isDeep()) continue;
            if(tile.block() != Blocks.air || tile.overlay() == Blocks.spawn) continue;
            if(playerCore != null && Mathf.dst2(tile.x, tile.y, playerCore.x, playerCore.y) < minPlayerDistance2) continue;

            candidates.add(tile);
        }

        shuffle(candidates);

        Seq<Tile> placedAt = new Seq<>();
        Seq<String> placedNames = new Seq<>();

        for(Tile tile : candidates) {
            if(placedAt.size >= count) break;
            if(spacing > 0f && placedAt.contains(t -> Mathf.dst2(t.x, t.y, tile.x, tile.y) < spacing2)) continue;

            XenoCore chosen = chooseCore(active, tile);
            if(chosen == null) continue;

            tile.setBlock(chosen, Team.blue, 0);
            if(tile.build == null) continue;

            placedAt.add(tile);
            placedNames.add(chosen.name);
        }

        if(GameplayConfig.printLog()) {
            CrystLog.info("Virelith sector @: distance=@%, Xeno cores=@/@ @",
                sector.id, Mathf.round(progress * 100f), placedAt.size, count, placedNames);
        }
    }
    
    private void shuffle(Seq<Tile> list) {
        for(int i = list.size - 1; i > 0; i--) {
            list.swap(i, rand.random(i));
        }
    }

    private XenoCore chooseCore(Seq<VirelithGenRegistry.CoreEntry> active, Tile tile) {
        float total = 0f;
        Seq<VirelithGenRegistry.CoreEntry> valid = new Seq<>();

        for(VirelithGenRegistry.CoreEntry e : active) {
            if(!canPlace(e.core, tile)) continue;
            valid.add(e);
            total += e.weight;
        }

        if(valid.isEmpty() || total <= 0f) return null;

        float roll = rand.random(total);
        for(VirelithGenRegistry.CoreEntry e : valid) {
            roll -= e.weight;
            if(roll <= 0f) return e.core;
        }
        return valid.peek().core;
    }

    private void configureWaves() {
        Jval config = GameplayConfig.virelithWaveConfig();
        if(!Hjson.isObject(config)) return;
        boolean enabled = bool(config, "enabled", true);
        Vars.state.rules.waves = enabled;
        if(!enabled) return;

        Vars.state.rules.waveTimer = true;
        Vars.state.rules.waveTeam = Team.blue;
        Vars.state.rules.attackMode = bool(config, "attackMode", true);
        Vars.state.rules.waveSpacing = Math.max(60f, num(config, "spacing", 60f) * 60f);
        Vars.state.rules.initialWaveSpacing = Math.max(0f, num(config, "initialSpacing", 0f) * 60f);
        Vars.state.rules.winWave = Math.max(0, (int)num(config, "winWave", 0));
        if(sector != null) {
            sector.info.attack = Vars.state.rules.attackMode;
            float threat = Math.max(0f, sector.threat * num(config, "threatMultiplier", 1f));
            Vars.state.rules.spawns = Waves.generate(threat, new Rand(sector.id), Vars.state.rules.attackMode,
                Vars.spawner.countGroundSpawns() == 0, false);
        }
    }

    private boolean canPlace(Block block, Tile tile) {
        if(block == null || tile == null || !block.canPlaceOn(tile, Team.blue, 0)) return false;

        int offset = -(block.size - 1) / 2;
        int lowX = tile.x + offset, lowY = tile.y + offset;

        for(int x = 0; x < block.size; x++) {
            for(int y = 0; y < block.size; y++) {
                Tile other = tiles.get(lowX + x, lowY + y);
                if(other == null || other.build != null || other.block() != Blocks.air
                    || other.overlay() == Blocks.spawn || other.floor().isLiquid || other.floor().isDeep()) return false;
            }
        }

        return true;
    }

    private Tile findPlayerCore() {
        for(Tile tile : tiles) {
            if(tile.build != null && tile.build.team == Team.sharded
                && tile.build.block.flags.contains(BlockFlag.core)) return tile;
        }

        return null;
    }
}