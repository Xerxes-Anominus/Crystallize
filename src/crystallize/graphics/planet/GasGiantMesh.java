package crystallize.graphics.planet;

import arc.graphics.Color;
import arc.math.Mathf;
import arc.math.geom.Vec3;
import arc.struct.Seq;
import arc.util.noise.Simplex;
import mindustry.graphics.Shaders;
import mindustry.graphics.g3d.HexMesh;
import mindustry.graphics.g3d.HexMesher;
import mindustry.type.Planet;

public class GasGiantMesh extends HexMesh {
    public GasGiantMesh(Planet planet, int divisions, Look look) {
        super(planet, new Painter(look), divisions, Shaders.planet);
    }
    
    public static class Storm {
        public final float lat, lon, width, height;
        public final Color core, rim;

        public Storm(float lat, float lon, float width, float height, String core, String rim) {
            this.lat = lat * Mathf.degRad;
            this.lon = lon * Mathf.degRad;
            this.width = width * Mathf.degRad;
            this.height = height * Mathf.degRad;
            this.core = Color.valueOf(core);
            this.rim = Color.valueOf(rim);
        }
    }
    
    public static class Look {
        public int seed = 1;
        public Color[] palette;
        public float bands = 9f;
        public float turbulence = 0.9f;
        public float streaks = 0.16f;
        public Color pole;
        public final Seq<Storm> storms = new Seq<>();

        public Look(int seed, float bands, float turbulence, float streaks, String... palette) {
            this.seed = seed;
            this.bands = bands;
            this.turbulence = turbulence;
            this.streaks = streaks;
            this.palette = new Color[palette.length];

            for(int i = 0; i < palette.length; i++) this.palette[i] = Color.valueOf(palette[i]);
        }

        public Look pole(String hex) {
            pole = Color.valueOf(hex);
            return this;
        }

        public Look storm(float lat, float lon, float width, float height, String core, String rim) {
            storms.add(new Storm(lat, lon, width, height, core, rim));
            return this;
        }
    }
    
    public static class Painter implements HexMesher {
        private final Look look;
        private final Color a = new Color(), b = new Color();

        public Painter(Look look) {
            this.look = look;
        }

        @Override
        public float getHeight(Vec3 position) {
            return 0f;
        }

        @Override
        public void getColor(Vec3 position, Color out) {
            float x = position.x, y = position.y, z = position.z;
            float len = Mathf.sqrt(x * x + y * y + z * z);
            x /= len;
            y /= len;
            z /= len;
            int s = look.seed;
            
            float t1 = Simplex.noise3d(s, 4, 0.55, 1.4, x * 2f, y * 0.8f, z * 2f) - 0.5f;
            float t2 = Simplex.noise3d(s + 3, 3, 0.5, 1.0, x * 5f, y * 2.2f, z * 5f) - 0.5f;
            float lat = y + (t1 * 0.10f + t2 * 0.025f) * look.turbulence;
            
            float w = Mathf.sin(lat * look.bands * Mathf.PI)
                    + 0.35f * Mathf.sin(lat * look.bands * 2.3f * Mathf.PI + 1.7f)
                    + 0.12f * Mathf.sin(lat * look.bands * 5.1f * Mathf.PI + 0.4f);
            float t = w / 1.47f * 0.5f + 0.5f;
            
            float streak = Simplex.noise3d(s + 9, 3, 0.5, 1.0, x * 3f, y * 16f, z * 3f) - 0.5f;
            t = Mathf.clamp(t + streak * look.streaks * 1.6f);

            gradient(t, out);
            
            if(look.pole != null) {
                float pole = Mathf.clamp((Math.abs(y) - 0.72f) / 0.22f);
                out.lerp(look.pole, pole * pole * 0.85f);
            }

            float lon = Mathf.atan2(z, x);
            float la = (float)Math.asin(y);

            for(Storm st : look.storms) applyStorm(st, lon, la, out);

            out.a = 1f;
        }

        private void gradient(float t, Color out) {
            Color[] p = look.palette;
            float f = Mathf.clamp(t) * (p.length - 1);
            int i = Math.min((int)f, p.length - 2);
            out.set(p[i]).lerp(p[i + 1], f - i);
        }

        private void applyStorm(Storm st, float lon, float la, Color out) {
            float dl = lon - st.lon;

            while(dl > Mathf.PI) dl -= Mathf.PI2;
            while(dl < -Mathf.PI) dl += Mathf.PI2;

            float dx = dl * Mathf.cos(st.lat) / st.width;
            float dy = (la - st.lat) / st.height;
            float d = dx * dx + dy * dy;

            if(d >= 1.6f) return;
            
            if(d > 1f) {
                out.mul(1f - 0.18f * (1.6f - d) / 0.6f);
                return;
            }

            float ang = Mathf.atan2(dy, dx);
            float swirl = 0.5f + 0.5f * Mathf.sin(ang * 2f - d * 9f);
            a.set(st.rim).lerp(st.core, Mathf.clamp(1f - d * 1.3f));
            b.set(a).mul(0.82f);
            a.lerp(b, swirl * 0.6f);
            out.lerp(a, Mathf.clamp((1f - d) * 3.5f));
        }
    }
}