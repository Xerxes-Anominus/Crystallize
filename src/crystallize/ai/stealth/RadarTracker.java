package crystallize.ai.stealth;

import arc.struct.Seq;
import arc.util.Time;
import crystallize.world.block.defense.TileRadar;
import mindustry.content.StatusEffects;
import mindustry.game.Team;
import mindustry.gen.Groups;

final class RadarTracker {
    private static final float SCAN_INTERVAL = 30f;

    private static final Seq<Radar> radars = new Seq<>();

    private static float lastScan = -999f;
    private static int signature, lastSignature, version;
    
    static final class Radar {

        final Team team;
        final float x, y, radius;
        
        final boolean active;

        Radar(Team team, float x, float y, float radius, boolean active) {
            this.team = team;
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.active = active;
        }
    }

    private RadarTracker() {}

    static Seq<Radar> all() {
        return radars;
    }

    static int version() {
        return version;
    }
    
    static void scan() {
        if(Time.time >= lastScan && Time.time - lastScan < SCAN_INTERVAL) return;
        lastScan = Time.time;
        radars.clear();
        signature = 1;

        Groups.build.each(b -> {
            if(!(b instanceof TileRadar.TileRadarBuild) || !b.isValid()) return;
            TileRadar block = (TileRadar)b.block;
            if(block.markEffect == StatusEffects.none) return;

            radars.add(new Radar(b.team, b.x, b.y, block.radius, b.enabled && b.efficiency > 0f));
            signature = 31 * signature + b.tile.pos();
            signature = 31 * signature + Float.floatToIntBits(block.radius);
        });

        if(signature != lastSignature) {
            lastSignature = signature;
            version++;
        }
    }
}