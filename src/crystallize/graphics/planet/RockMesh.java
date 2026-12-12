package crystallize.graphics.planet;

import arc.graphics.Color;
import arc.math.geom.Vec3;
import mindustry.graphics.Shaders;
import mindustry.graphics.g3d.NoiseMesh;
import mindustry.graphics.g3d.PlanetParams;
import mindustry.type.Planet;

public class RockMesh extends NoiseMesh {
    private final Vec3 light = new Vec3();
        
    public RockMesh(Planet star, int seed, int divisions, float radius, int octaves, float persistence, float scale,
                    float mag, Color c1, Color c2, int coct, float cper, float cscl, float cthresh,
                    float x, float y, float z) {
        super(star, seed, divisions, radius, octaves, persistence, scale, mag, c1, c2, coct, cper, cscl, cthresh);
        light.set(-x, -y, -z).nor();
    }

    @Override
    public void preRender(PlanetParams params) {
        super.preRender(params);
        Shaders.planet.lightDir.set(light);
    }
}