package crystallize.graphics.planet;

import arc.graphics.Color;
import arc.graphics.Gl;
import arc.graphics.Mesh;
import arc.graphics.VertexAttribute;
import arc.graphics.gl.Shader;
import arc.math.Mathf;
import arc.math.geom.Mat3D;
import arc.struct.FloatSeq;
import arc.struct.IntSeq;
import arc.struct.LongMap;
import arc.util.Time;
import mindustry.Vars;
import mindustry.graphics.g3d.PlanetMesh;
import mindustry.graphics.g3d.PlanetParams;
import mindustry.type.Planet;

public class StarMesh extends PlanetMesh {
    public enum Layer { SURFACE, CORONA, GLARE }
    
    private static final int ICOSPHERE_DIVISIONS = 6;

    public static float exposeNear = 2.5f, exposeFar = 5.5f;

    private static StarShader surfaceShader;
    private static GlareShader glareShader;
    private static final Mat3D inv = new Mat3D();

    private final Layer layer;
    private final float scale;
    private final Color c0, c1, c2, c3;
    
    public StarMesh(Planet planet, Layer layer, float scale, Color c0, Color c1, Color c2, Color c3) {
        super(planet, buildMesh(planet, layer, scale), layer == Layer.GLARE ? glare() : surface());
        this.layer = layer;
        this.scale = scale;
        this.c0 = c0;
        this.c1 = c1;
        this.c2 = c2;
        this.c3 = c3;
    }

    private static Mesh buildMesh(Planet planet, Layer layer, float scale) {
        if(layer == Layer.GLARE) {
            Mesh m = new Mesh(true, 4, 6, VertexAttribute.position3);
            m.setVertices(new float[]{-1, -1, 0, 1, -1, 0, 1, 1, 0, -1, 1, 0});
            m.setIndices(new short[]{0, 1, 2, 0, 2, 3});

            return m;
        }

        return icosphere(ICOSPHERE_DIVISIONS, planet.radius * (layer == Layer.CORONA ? scale : 1f));
    }

    private static final float PHI = (Mathf.sqrt(5f) - 1f) / 2f;

    private static final float[][] BASE_VERTICES = {
        {-1, -PHI, 0}, {0, 1, PHI}, {0, 1, -PHI}, {1, PHI, 0}, {1, -PHI, 0}, {0, -1, -PHI},
        {0, -1, PHI}, {PHI, 0, 1}, {-PHI, 0, 1}, {PHI, 0, -1}, {-PHI, 0, -1}, {-1, PHI, 0}
    };

    private static final int[][] BASE_FACES = {
        {3, 7, 1}, {4, 7, 3}, {6, 7, 4}, {8, 7, 6}, {7, 8, 1}, {9, 4, 3}, {2, 9, 3}, {2, 3, 1}, {11, 2, 1}, {10, 2, 11},
        {10, 9, 2}, {9, 5, 4}, {6, 4, 5}, {0, 6, 5}, {0, 11, 8}, {11, 1, 8}, {10, 0, 5}, {10, 5, 9}, {0, 8, 6}, {0, 10, 11}
    };
    
    private static Mesh icosphere(int divisions, float radius) {
        FloatSeq vertices = new FloatSeq();
        IntSeq faces = new IntSeq();

        for(float[] v : BASE_VERTICES) {
            float len = (float)Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            vertices.add(v[0] / len, v[1] / len, v[2] / len);
        }

        for(int[] f : BASE_FACES) faces.add(f[0], f[1], f[2]);

        for(int level = 0; level < divisions; level++) {
            LongMap<Integer> midpoints = new LongMap<>();
            IntSeq next = new IntSeq(faces.size * 4);

            for(int i = 0; i < faces.size; i += 3) {
                int a = faces.get(i), b = faces.get(i + 1), c = faces.get(i + 2);
                int ab = midpoint(vertices, midpoints, a, b);
                int bc = midpoint(vertices, midpoints, b, c);
                int ca = midpoint(vertices, midpoints, c, a);

                next.add(a, ab, ca);
                next.add(ab, b, bc);
                next.add(ca, bc, c);
                next.add(ab, bc, ca);
            }

            faces = next;
        }

        int vertexCount = vertices.size / 3;

        if(vertexCount > 0xFFFF) throw new IllegalArgumentException("Too many vertices for 16-bit indices: " + vertexCount);

        float[] positions = new float[vertices.size];
        for(int i = 0; i < positions.length; i++) positions[i] = vertices.get(i) * radius;

        short[] indices = new short[faces.size];
        for(int i = 0; i < indices.length; i++) indices[i] = (short)faces.get(i);

        Mesh mesh = new Mesh(true, vertexCount, indices.length, VertexAttribute.position3);
        mesh.setVertices(positions);
        mesh.setIndices(indices);

        return mesh;
    }

    private static int midpoint(FloatSeq vertices, LongMap<Integer> cache, int a, int b) {
        long key = ((long)Math.min(a, b) << 32) | Math.max(a, b);
        Integer found = cache.get(key);
        if(found != null) return found;

        float x = vertices.get(a * 3) + vertices.get(b * 3);
        float y = vertices.get(a * 3 + 1) + vertices.get(b * 3 + 1);
        float z = vertices.get(a * 3 + 2) + vertices.get(b * 3 + 2);
        float len = (float)Math.sqrt(x * x + y * y + z * z);

        int index = vertices.size / 3;
        vertices.add(x / len, y / len, z / len);
        cache.put(key, index);

        return index;
    }

    private static StarShader surface() {
        if(surfaceShader == null) {
            StarShader s = new StarShader();

            if(!s.isCompiled()) throw new IllegalStateException("star shader did not compile: " + s.getLog());
            surfaceShader = s;
        }

        return surfaceShader;
    }

    private static GlareShader glare() {
        if(glareShader == null) {
            GlareShader s = new GlareShader();

            if(!s.isCompiled()) throw new IllegalStateException("glare shader did not compile: " + s.getLog());
            glareShader = s;
        }

        return glareShader;
    }
    
    private float exposure() {
        float dist = Vars.renderer.planets.cam.position.dst(planet.position) / planet.radius;

        return Mathf.clamp((dist - exposeNear) / Math.max(0.01f, exposeFar - exposeNear));
    }

    @Override
    public void render(PlanetParams params, Mat3D projection, Mat3D transform) {
        if(mesh.isDisposed()) return;
        float expo = exposure();

        if(layer == Layer.GLARE) {
            GlareShader s = glareShader;
            s.expo = expo;
            s.size = planet.radius * scale;
            s.c1 = c1;
            s.c2 = c2;
            s.c3 = c3;
            s.viewW = params.viewW;
            s.viewH = params.viewH;

            Gl.enable(Gl.blend);
            Gl.blendFunc(Gl.srcAlpha, Gl.one);
            Gl.depthMask(false);
            Gl.disable(Gl.cullFace);

            drawWith(s, projection, transform);

            Gl.enable(Gl.cullFace);
            Gl.depthMask(true);
            Gl.blendFunc(Gl.srcAlpha, Gl.oneMinusSrcAlpha);
            return;
        }

        StarShader s = surfaceShader;
        s.corona = layer == Layer.CORONA;
        s.scale = scale;
        s.expo = expo;
        s.radius = planet.radius;
        s.inv = inv.set(transform).inv();
        s.c0 = c0;
        s.c1 = c1;
        s.c2 = c2;
        s.c3 = c3;

        if(s.corona) {
            Gl.enable(Gl.blend);
            Gl.blendFunc(Gl.srcAlpha, Gl.one);
            Gl.depthMask(false);
        }

        drawWith(s, projection, transform);

        if(s.corona) {
            Gl.depthMask(true);
            Gl.blendFunc(Gl.srcAlpha, Gl.oneMinusSrcAlpha);
        }
    }

    private void drawWith(Shader s, Mat3D projection, Mat3D transform) {
        s.bind();
        s.setUniformMatrix4("u_proj", projection.val);
        s.setUniformMatrix4("u_trans", transform.val);
        s.apply();
        mesh.render(s, Gl.triangles);
    }

    public static class StarShader extends Shader {
        public boolean corona;
        public float scale = 1.6f, expo = 0f, radius = 1f;
        public Mat3D inv = new Mat3D();
        public Color c0 = Color.black, c1 = Color.gray, c2 = Color.lightGray, c3 = Color.white;

        public StarShader() {
            super(Vars.tree.get("shaders/star.vert"), Vars.tree.get("shaders/star.frag"));
        }

        @Override
        public void apply() {
            setUniformf("u_time", Time.globalTime / 60f);
            setUniformf("u_campos", Vars.renderer.planets.cam.position);
            setUniformf("u_corona", corona ? 1f : 0f);
            setUniformf("u_scale", scale);
            setUniformf("u_radius", radius);
            setUniformf("u_expo", expo);
            setUniformMatrix4("u_inv", inv.val);
            setUniformf("u_c0", c0.r, c0.g, c0.b);
            setUniformf("u_c1", c1.r, c1.g, c1.b);
            setUniformf("u_c2", c2.r, c2.g, c2.b);
            setUniformf("u_c3", c3.r, c3.g, c3.b);
        }
    }

    public static class GlareShader extends Shader {
        public float expo, size = 1f;
        public int viewW, viewH;
        public Color c1 = Color.gray, c2 = Color.lightGray, c3 = Color.white;

        public GlareShader() {
            super(Vars.tree.get("shaders/glare.vert"), Vars.tree.get("shaders/glare.frag"));
        }

        @Override
        public void apply() {
            float w = viewW <= 0 ? arc.Core.graphics.getWidth() : viewW;
            float h = viewH <= 0 ? arc.Core.graphics.getHeight() : viewH;
            float py = 1f / (float)Math.tan(Vars.renderer.planets.cam.fov * Mathf.degRad / 2f);

            setUniformf("u_pscale", py * h / w, py);
            setUniformf("u_size", size);
            setUniformf("u_time", Time.globalTime / 60f);
            setUniformf("u_expo", expo);
            setUniformf("u_c1", c1.r, c1.g, c1.b);
            setUniformf("u_c2", c2.r, c2.g, c2.b);
            setUniformf("u_c3", c3.r, c3.g, c3.b);
        }
    }
}