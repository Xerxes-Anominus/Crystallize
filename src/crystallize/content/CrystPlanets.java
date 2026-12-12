package crystallize.content;

import arc.func.Cons;
import arc.graphics.Color;
import arc.math.Mathf;
import arc.math.Rand;
import arc.math.geom.Mat3D;
import arc.struct.Seq;
import arc.util.Tmp;
import crystallize.graphics.planet.GasGiantMesh;
import crystallize.graphics.planet.RockMesh;
import crystallize.graphics.planet.StarMesh;
import crystallize.maps.VirelithPlanetGenerator;
import crystallize.util.CrystLog;
import mindustry.content.Blocks;
import mindustry.game.Team;
import mindustry.graphics.g3d.GenericMesh;
import mindustry.graphics.g3d.HexSkyMesh;
import mindustry.graphics.g3d.MatMesh;
import mindustry.graphics.g3d.MultiMesh;
import mindustry.graphics.g3d.NoiseMesh;
import mindustry.graphics.g3d.SunMesh;
import mindustry.type.Planet;

public final class CrystPlanets {
    public static Planet norus, redan, folust, arpun, virelith, zenda, kesh, benaut, sequo, ilmara, thessa,
        nox, aurel, vesk;
    
    private static final float STAR_RADIUS = 12f;
    
    private static final float MAIN_INNER = 108f, MAIN_OUTER = 124f;
    private static final int MAIN_ROCKS = 2200;
    
    private static final float KUIPER_INNER = 335f, KUIPER_OUTER = 420f;
    private static final int KUIPER_ROCKS = 2600;

    private static final float ROCK_BUMP = 4f;

    private CrystPlanets() {}

    public static void load() {
        norus = createStar();
        
        redan = body("redan", "Redan", norus, 0.3f, 28f, false, p -> {
            p.tidalLock = true;
            p.meshLoader = () -> new MultiMesh(
                noise(p, 11, 4, "f2a93b", 0.3f, 2, 0.8f, 1.2f, 0.9f),
                noise(p, 23, 4, "d98a22", 0.303f, 3, 0.7f, 1.4f, 0.8f),
                noise(p, 37, 4, "ffc15a", 0.306f, 4, 0.9f, 1.1f, 0.6f)
            );
        });

        folust = body("folust", "Folust", norus, 0.38f, 38f, false, p ->
            p.meshLoader = () -> new MultiMesh(
                noise(p, 51, 4, "d9501f", 0.38f, 2, 0.8f, 1.2f, 0.9f),
                noise(p, 63, 4, "b8381a", 0.384f, 3, 0.7f, 1.4f, 0.8f),
                noise(p, 79, 4, "f06a2e", 0.388f, 4, 0.9f, 1.1f, 0.6f)
            ));

        arpun = body("arpun", "Arpun", norus, 0.8f, 52f, true, p -> {
            p.meshLoader = () -> new MultiMesh(
                noise(p, 101, 5, "1a0a0a", 0.8f, 3, 0.7f, 1.3f, 1.0f),
                noise(p, 113, 5, "ff2a00", 0.804f, 4, 0.9f, 1.6f, 0.7f),
                noise(p, 127, 5, "3a0a05", 0.808f, 3, 0.8f, 1.2f, 0.85f)
            );
            p.cloudMeshLoader = () -> new HexSkyMesh(p, 5, 0.6f, 0.1f, 5, Color.valueOf("ff3a10").a(0.35f), 3, 0.5f, 1f, 0.55f);
            atmosphere(p, "ff3a10", 0.8f, 0.02f, 0.25f);
        });
        moon("pyrel", "Pyrel", arpun, 0.18f, 1.8f, "5a4a48", "8a3a2a", 140);
        moon("ashka", "Ashka", arpun, 0.09f, 2.7f, "6a5a58", "4a2a22", 150);
        
        virelith = createVirelith();

        zenda = body("zenda", "Zenda", virelith, 0.43f, 3.5f, true, p ->
            p.meshLoader = () -> new MultiMesh(
                noise(p, 97, 3, "c8c8c8", 0.44f, 2, 0.9f, 1.1f, 1.32f),
                noise(p, 45, 4, "ebebeb", 0.444f, 1, 0.8f, 0.8f, 1.19f),
                noise(p, 182, 5, "b2b2b2", 0.4444f, 4, 0.99f, 1.27f, 0.9f)
            ));
        
        kesh = body("kesh", "Kesh", norus, 0.62f, 92f, true, p -> {
            p.meshLoader = () -> new MultiMesh(
                noise(p, 601, 5, "9a4a78", 0.62f, 3, 0.8f, 1.2f, 0.7f),
                noise(p, 613, 5, "d9809e", 0.625f, 4, 0.7f, 1.5f, 0.55f),
                noise(p, 627, 4, "f4c8d8", 0.63f, 2, 0.6f, 0.9f, 0.4f)
            );
            atmosphere(p, "e07ac0", 0.55f, 0.01f, 0.12f);
        });
        moon("dru", "Dru", kesh, 0.07f, 1.1f, "6e645a", "4a423a", 640);
        moon("fen", "Fen", kesh, 0.055f, 1.6f, "7a6e62", "52483e", 650);
        
        benaut = body("benaut", "Benaut", norus, 2.8f, 150f, true, p -> {
            p.clipRadius = 8f;
            p.meshLoader = () -> new MultiMesh(
                new GasGiantMesh(p, 7, new GasGiantMesh.Look(2011, 7f, 1.0f, 0.12f,
                    "6b4a34", "a07a52", "d8b88a", "efdcb8", "c79a6a", "8e5f3d", "e6c9a0")
                    .pole("a89a88")
                    .storm(-24f, 40f, 15f, 6.5f, "b8442a", "d98a5a")
                    .storm(-24f, 130f, 5f, 2.6f, "f4ead8", "e0d0b0")
                    .storm(30f, 250f, 4f, 2.2f, "f4ead8", "e0d0b0")),
                makeRing(p, 900, 3.8f, 5.9f, 0.05f, 0.014f, 0.06f, 20f, 7001,
                    "e8d4b0", "d9c7a0", "b89a70", "f5e6c8", "8a6a4a")
            );
            p.cloudMeshLoader = () -> new HexSkyMesh(p, 7, 0.8f, 0.04f, 6, Color.valueOf("f5e6c8").a(0.12f), 3, 0.5f, 0.9f, 0.55f);
            atmosphere(p, "d9b88a", 0.8f, 0.02f, 0.3f);
        });
        moon("oruk", "Oruk", benaut, 0.22f, 8.2f, "9a8f84", "6e645a", 410);
        moon("venmar", "Venmar", benaut, 0.30f, 11f, "c8b090", "a08060", 420);
        moon("talis", "Talis", benaut, 0.16f, 14.5f, "d8d8e0", "a8a8b8", 430);
        moon("hesk", "Hesk", benaut, 0.12f, 18f, "8c8478", "5c5448", 440);

        sequo = body("sequo", "Sequo", norus, 2.3f, 195f, true, p -> {
            p.clipRadius = 7f;
            p.meshLoader = () -> new MultiMesh(
                new GasGiantMesh(p, 7, new GasGiantMesh.Look(3021, 5f, 0.8f, 0.1f,
                    "1d4a44", "2f7a62", "5aa88a", "a8d4b8", "e4f2e8", "7fbfa0", "36806a")
                    .pole("2a5a54")
                    .storm(18f, 70f, 11f, 6f, "123a3a", "2a6a5e")
                    .storm(-12f, 200f, 6f, 2.4f, "f2fbf4", "cfe8d6")),
                makeRing(p, 450, 3.0f, 4.1f, 0.03f, 0.01f, 0.04f, 28f, 7301,
                    "e0f0e8", "b8d4c4", "98b8a8", "f4fbf6")
            );
            p.cloudMeshLoader = () -> new HexSkyMesh(p, 11, 0.7f, 0.04f, 6, Color.valueOf("e4f2e8").a(0.12f), 3, 0.5f, 0.9f, 0.55f);
            atmosphere(p, "5aa88a", 0.8f, 0.02f, 0.28f);
        });
        moon("sela", "Sela", sequo, 0.20f, 4.8f, "c0c4c0", "90968f", 510);
        moon("miru", "Miru", sequo, 0.28f, 6.7f, "7a9a88", "4a6a58", 520);
        moon("ovan", "Ovan", sequo, 0.14f, 8.6f, "c8a890", "987860", 530);
        moon("quill", "Quill", sequo, 0.24f, 10.8f, "6fa0b0", "48707e", 540);
        moon("davar", "Davar", sequo, 0.18f, 13f, "a09890", "706860", 550);
        moon("neris", "Neris", sequo, 0.30f, 15.4f, "d8e4dc", "a8bcb0", 560);
        
        ilmara = body("ilmara", "Ilmara", norus, 1.7f, 245f, true, p -> {
            p.clipRadius = 5f;
            p.meshLoader = () -> new MultiMesh(
                noise(p, 701, 5, "5a8fd0", 1.7f, 2, 0.9f, 0.5f, 0.3f),
                noise(p, 713, 5, "7fb4e8", 1.71f, 3, 0.8f, 0.7f, 0.25f),
                makeRing(p, 320, 2.3f, 3.2f, 0.03f, 0.01f, 0.035f, 55f, 7101,
                    "b8d4f0", "8fb0d8", "e0f0ff", "6a8ab0")
            );
            p.cloudMeshLoader = () -> new HexSkyMesh(p, 9, 0.5f, 0.08f, 6, Color.valueOf("d0e8ff").a(0.35f), 3, 0.5f, 0.9f, 0.5f);
            atmosphere(p, "7fb4e8", 0.8f, 0.02f, 0.28f);
        });
        moon("tamsin", "Tamsin", ilmara, 0.19f, 4.2f, "c0d0e0", "90a4bc", 710);
        moon("brae", "Brae", ilmara, 0.26f, 5.8f, "a8b8c8", "788898", 720);
        moon("ketu", "Ketu", ilmara, 0.12f, 7.4f, "d8e4f0", "a0b0c4", 730);

        thessa = body("thessa", "Thessa", norus, 1.55f, 290f, true, p -> {
            p.meshLoader = () -> new MultiMesh(
                new GasGiantMesh(p, 6, new GasGiantMesh.Look(4041, 5f, 0.6f, 0.08f,
                    "6a3a9a", "9a5ac8", "d890e0", "f4c8f0", "b870d8", "8a4aa8")
                    .pole("5a3a8a")
                    .storm(-20f, 110f, 9f, 4f, "4a2a78", "8a58b8")),
                makeRing(p, 260, 2.2f, 2.9f, 0.03f, 0.01f, 0.035f, 80f, 7201,
                    "f0c8f0", "d8a0e0", "b878d0", "ffe8ff")
            );
            p.clipRadius = 4.5f;
            p.cloudMeshLoader = () -> new HexSkyMesh(p, 10, -0.6f, 0.05f, 6, Color.valueOf("f8d8ff").a(0.2f), 3, 0.5f, 0.9f, 0.55f);
            atmosphere(p, "d890e0", 0.8f, 0.02f, 0.26f);
        });
        moon("lorn", "Lorn", thessa, 0.22f, 3.9f, "c0b8c8", "908898", 810);
        moon("vael", "Vael", thessa, 0.15f, 5.6f, "d0c8d8", "a098a8", 820);
        
        nox = body("nox", "Nox", norus, 0.22f, 345f, false, p ->
            p.meshLoader = () -> new MultiMesh(
                noise(p, 901, 4, "b070c8", 0.22f, 2, 0.8f, 1.2f, 0.6f),
                noise(p, 913, 4, "e8a0d8", 0.223f, 3, 0.7f, 1.4f, 0.5f)
            ));
        moon("nyx", "Nyx", nox, 0.08f, 0.7f, "b0a8b8", "807890", 920);

        aurel = body("aurel", "Aurel", norus, 0.18f, 378f, false, p ->
            p.meshLoader = () -> new MultiMesh(
                noise(p, 951, 4, "d8c8a8", 0.18f, 2, 0.8f, 1.3f, 0.5f),
                noise(p, 963, 4, "a89870", 0.182f, 3, 0.7f, 1.5f, 0.45f)
            ));

        vesk = body("vesk", "Vesk", norus, 0.14f, 412f, false, p ->
            p.meshLoader = () -> new MultiMesh(
                noise(p, 991, 4, "8aa0b8", 0.14f, 2, 0.8f, 1.2f, 0.5f),
                noise(p, 1003, 4, "5a7088", 0.142f, 3, 0.7f, 1.4f, 0.45f)
            ));
    }

    private static Planet createStar() {
        return new Planet("norus", null, STAR_RADIUS) {{
            localizedName = "Norus";
            bloom = true;
            alwaysUnlocked = true;
            accessible = false;
            orbitRadius = 10000;
            updateLighting = false;
            solarSystem = this;
            clipRadius = KUIPER_OUTER + 20f;
            meshLoader = () -> new MultiMesh(
                starMeshes(this),
                makeRing(this, MAIN_ROCKS, MAIN_INNER, MAIN_OUTER,
                    0.5f, 0.05f, 0.18f, 3f, 9001,
                    "6e6660", "8a7f74", "4f4a46", "a09284", "5b3f35"),
                makeRing(this, KUIPER_ROCKS, KUIPER_INNER, KUIPER_OUTER,
                    1.2f, 0.06f, 0.28f, 6f, 9501,
                    "9fb0c4", "c8d4e0", "7a8898", "e8f0f8", "5a6272")
            );
        }};
    }
    
    private static GenericMesh starMeshes(Planet star) {
        try {
            Color c0 = Color.valueOf("4a0058"), c1 = Color.valueOf("ff00ff"),
                c2 = Color.valueOf("ff7fff"), c3 = Color.valueOf("fff0ff");

            return new MultiMesh(
                new StarMesh(star, StarMesh.Layer.SURFACE, 1f, c0, c1, c2, c3),
                new StarMesh(star, StarMesh.Layer.CORONA, 2.6f, c0, c1, c2, c3),
                new StarMesh(star, StarMesh.Layer.GLARE, 7f, c0, c1, c2, c3)
            );

        } catch(Throwable t) {
            CrystLog.err("Unable to build the star shader mesh, using the plain sun.", t);

            return new SunMesh(star, 5, 5, 0.3, 1.7, 1.2, 1, 1.1f,
                Color.valueOf("ff00ff"), Color.valueOf("ff3fff"), Color.valueOf("ff7fff"), Color.valueOf("ffbfff"));
        }
    }
    
    private static Planet createVirelith() {
        return new Planet("virelith", norus, 0.95f, 3) {{
            localizedName = "Virelith";
            generator = new VirelithPlanetGenerator();
            solarSystem = norus;
            orbitRadius = 72;
            iconColor = Color.valueOf("7f00ff");

            meshLoader = () -> new MultiMesh(
                new NoiseMesh(this, 10, 4, Color.valueOf("bf00ff"), 0.96f, 2, 0.98f, 1.1f, 0.76f),
                new SunMesh(this, 2, 2.8, 1.2, 1.4, 0.869, 1.22, 0.9f,
                    Color.valueOf("3f00ff"),
                    Color.valueOf("7f00ff"))
            );
            cloudMeshLoader = () -> new MultiMesh(
                new HexSkyMesh(this, 3, 1.2f, 0.2f, 6, Color.valueOf("7f00ff").a(0.7f), 3, 0.5f, 1, 0.5f),
                new HexSkyMesh(this, 4, -2f, 0.15f, 5, Color.valueOf("bf00ff").a(0.55f), 4, 0.44f, 1, 0.6f)
            );
            atmosphereColor = Color.valueOf("7f00ff").a(0.9f);
            atmosphereRadIn = 0.015f;
            atmosphereRadOut = 0.2f;

            alwaysUnlocked = true;
            accessible = true;
            startSector = 41;
            defaultCore = Blocks.coreAcropolis;
            allowLaunchLoadout = true;
            allowLaunchSchematics = false;
            allowLaunchToNumbered = true;
            allowSectorInvasion = false;
            showRtsAIRule = false;

            campaignRules.clearSectorOnLose = true;
            campaignRules.pauseDisabled = true;
            campaignRules.rtsAI = true;
            campaignRuleDefaults.clearSectorOnLose = true;
            campaignRuleDefaults.pauseDisabled = true;
            campaignRuleDefaults.rtsAI = true;

            ruleSetter = rule -> {
                rule.allowEditRules = false;
                rule.allowEditWorldProcessors = false;
                rule.allowEnvironmentDeconstruct = false;
                rule.derelictRepair = false;
                rule.disableUnitCap = false;
                rule.editor = false;
                rule.waveTeam = Team.blue;
            };
        }};
    }
    
    private static Planet body(String id, String display, Planet host, float size, float dist,
                               boolean withAtmosphere, Cons<Planet> setup) {
        return new Planet(id, host, size) {{
            localizedName = display;
            alwaysUnlocked = false;
            accessible = false;
            hasAtmosphere = withAtmosphere;
            updateLighting = true;
            orbitRadius = dist;
            solarSystem = norus;
            setup.get(this);
        }};
    }

    private static Planet moon(String id, String display, Planet host, float size, float dist,
                               String baseColor, String accentColor, int noiseSeed) {
        return body(id, display, host, size, dist, false, p ->
            p.meshLoader = () -> new MultiMesh(
                noise(p, noiseSeed, 3, baseColor, size, 2, 0.8f, 1.2f, 0.9f),
                noise(p, noiseSeed + 13, 3, accentColor, size * 1.01f, 3, 0.7f, 1.4f, 0.7f)
            ));
    }

    private static NoiseMesh noise(Planet p, int seed, int divisions, String hex, float radius,
                                   int octaves, float persistence, float scale, float magnitude) {
        return new NoiseMesh(p, seed, divisions, Color.valueOf(hex), radius, octaves, persistence, scale, magnitude);
    }

    private static void atmosphere(Planet p, String hex, float alpha, float radIn, float radOut) {
        p.atmosphereColor = Color.valueOf(hex).a(alpha);
        p.atmosphereRadIn = radIn;
        p.atmosphereRadOut = radOut;
    }
    
    private static GenericMesh makeRing(Planet host, int count, float inner, float outer, float thickness,
                                        float minSize, float maxSize, float tilt, int noiseSeed, String... palette) {
        Rand rand = new Rand(noiseSeed);
        Seq<GenericMesh> meshes = new Seq<>();
        float cos = Mathf.cosDeg(tilt), sin = Mathf.sinDeg(tilt);

        for(int i = 0; i < count; i++) {
            float ang = rand.random(Mathf.PI2);
            float d = Mathf.sqrt(rand.random(inner * inner, outer * outer));
            float x = Mathf.cos(ang) * d;
            float z = Mathf.sin(ang) * d;
            float y = rand.range(thickness);
            float ty = y * cos - z * sin;
            float tz = y * sin + z * cos;
            Color c1 = Color.valueOf(palette[rand.random(palette.length - 1)]);
            Color c2 = Color.valueOf(palette[rand.random(palette.length - 1)]);
            float t = rand.random(1f);
            float size = minSize + (maxSize - minSize) * t * t * t;
            GenericMesh rock = host.parent == null
                ? new RockMesh(host, noiseSeed + i + 1, 1, size, 2, 0.6f, 0.38f, ROCK_BUMP,
                    c1, c2, 3, 0.6f, 0.38f, 0.5f, x, ty, tz)
                : new NoiseMesh(host, noiseSeed + i + 1, 1, size, 2, 0.6f, 0.38f, ROCK_BUMP,
                    c1, c2, 3, 0.6f, 0.38f, 0.5f);
            meshes.add(new MatMesh(
                rock,
                new Mat3D().setToTranslation(Tmp.v31.set(x, ty, tz))
            ));
        }

        return new MultiMesh(meshes.toArray(GenericMesh.class));
    }
}