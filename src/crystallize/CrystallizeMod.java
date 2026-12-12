package crystallize;

import arc.Events;
import arc.graphics.Color;
import crystallize.ai.MiteAI;
import crystallize.ai.SegmentBodyAI;
import crystallize.ai.stealth.StealthAI;
import crystallize.config.GameplayConfig;
import crystallize.content.CrystPlanets;
import crystallize.graphics.CrystShaders;
import crystallize.graphics.InfectOverlay;
import crystallize.graphics.menu.CrystMenu;
import crystallize.type.status.InfectEffect;
import crystallize.type.unit.MiteUnitType;
import crystallize.type.unit.StealthUnitType;
import crystallize.type.unit.XenoCrystalType;
import crystallize.type.unit.XenoUnitType;
import crystallize.type.unit.burrow.BurrowUnitType;
import crystallize.type.unit.segment.SegmentBodyType;
import crystallize.type.unit.segment.SegmentUnitType;
import crystallize.util.CrystContent;
import crystallize.util.CrystLog;
import crystallize.world.block.defense.LandMine;
import crystallize.world.block.defense.TileRadar;
import crystallize.world.block.production.RampDrill;
import crystallize.world.draw.DrawXenoTurret;
import crystallize.world.xeno.XenoBlock;
import crystallize.world.xeno.defense.XenoDriver;
import crystallize.world.xeno.defense.XenoMender;
import crystallize.world.xeno.defense.XenoMine;
import crystallize.world.xeno.defense.XenoProjector;
import crystallize.world.xeno.defense.XenoTurret;
import crystallize.world.xeno.defense.XenoWeather;
import crystallize.world.xeno.env.XenoCoreZone;
import crystallize.world.xeno.env.XenoSpike;
import crystallize.world.xeno.evolve.XenoEvolution;
import crystallize.world.xeno.fluid.XenoFluid;
import crystallize.world.xeno.fluid.XenoFluidFloor;
import crystallize.world.xeno.grow.XenoCore;
import crystallize.world.xeno.grow.XenoPump;
import crystallize.world.xeno.grow.XenoRoot;
import crystallize.world.xeno.unit.XenoEvolveHive;
import crystallize.world.xeno.unit.XenoHive;
import mindustry.Vars;
import mindustry.ctype.ContentType;
import mindustry.game.EventType.SectorCaptureEvent;
import mindustry.mod.ClassMap;
import mindustry.mod.Mod;

public class CrystallizeMod extends Mod {
    public static InfectEffect infect;
    public static XenoFluid xenoFluid;

    private static final Class<?>[] CONTENT_CLASSES = {
        XenoBlock.class, XenoCore.class, XenoRoot.class, XenoPump.class,
        
        XenoSpike.class, XenoCoreZone.class, XenoFluidFloor.class,
        
        XenoProjector.class, XenoMine.class, XenoHive.class, XenoEvolveHive.class, XenoMender.class, XenoTurret.class, XenoDriver.class, XenoWeather.class,
        
        RampDrill.class, LandMine.class, TileRadar.class,
        
        XenoUnitType.class, XenoCrystalType.class, MiteUnitType.class, StealthUnitType.class, BurrowUnitType.class,
        SegmentUnitType.class, SegmentBodyType.class,
        
        MiteAI.class, StealthAI.class, SegmentBodyAI.class,
        DrawXenoTurret.class
    };

    public CrystallizeMod() {
        for(Class<?> type : CONTENT_CLASSES) {
            ClassMap.classes.put(type.getSimpleName(), type);
        }


        MiteAI.MitePathfinder.addonFieldTypes();
    }

    @Override
    public void loadContent() {
        loadStatuses();
        loadLiquids();
        CrystPlanets.load();
    }

    private static void loadStatuses() {
        infect = new InfectEffect("infect-status") {{
            color = Color.valueOf("f12ddb");
            show = false;
            keepHealth = true;
        }};
    }

    private static void loadLiquids() {
        xenoFluid = new XenoFluid("xeno-fluid") {
            {
                damagePercent = 4f;
                reach = 1;
                minPuddle = 2f;
                affectDerelict = true;
                convertUnits = true;
                crystalInterval = 3f;
                crystalsPerSize = 1;
                affectFlying = false;
                affectHovering = false;
                legsDamageMultiplier = 0.5f;
            }

            @Override
            public void init() {
                if(crystal == null) {
                    crystal = CrystContent.find(ContentType.unit, "xeno-crystal");
                    if(crystal == null) CrystLog.warn("@: unit 'xeno-crystal' not found.", name);
                }
                super.init();
            }
        };
    }

    @Override
    public void init() {
        widenPlanetView();
        CrystShaders.init();
        CrystMenu.init();
        GameplayConfig.init();
        XenoEvolution.init();
        InfectOverlay.init();

        Events.on(SectorCaptureEvent.class, event -> onSectorCaptured());
    }
    
    private void widenPlanetView() {
        if(Vars.headless) return;

        try {
            Vars.renderer.planets.cam.far = 1500f;
            CrystPlanets.virelith.maxZoom = 8f;

        } catch(Throwable t) {
            CrystLog.err("Unable to widen the planet view.", t);
        }
    }
    
    private void onSectorCaptured() {
        if(!Vars.state.isCampaign() || Vars.state.rules.planet != CrystPlanets.virelith) return;

        Vars.state.rules.waveSending = false;
        Vars.state.wave = 1;
        Vars.state.wavetime = Float.MAX_VALUE;
        Vars.state.rules.waves = true;
        Vars.state.rules.dropZoneRadius = 0f;
    }
}