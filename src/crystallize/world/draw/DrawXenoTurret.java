package crystallize.world.draw;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.struct.Seq;
import arc.util.Eachable;
import arc.util.Nullable;
import arc.util.Tmp;
import crystallize.world.xeno.defense.XenoTurret;
import crystallize.world.xeno.defense.XenoTurret.XenoTurretBuild;
import mindustry.entities.part.DrawPart;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.Liquid;
import mindustry.world.Block;
import mindustry.world.draw.DrawBlock;

public class DrawXenoTurret extends DrawBlock {
    public Seq<DrawPart> parts = new Seq<>();
    public String basePrefix = "";
    public @Nullable Liquid liquidDraw;
    public float turretLayer = Layer.turret,
            shadowLayer = Layer.turret - 0.5f,
            heatLayer = Layer.turretHeat;
    public TextureRegion base, liquid, top, heat, preview, outline;

    public DrawXenoTurret(String basePrefix) {
        this.basePrefix = basePrefix;
    }

    public DrawXenoTurret() {
    }

    @Override
    public void load(Block block) {
        if (!(block instanceof XenoTurret))
            throw new ClassCastException("DrawXenoTurret can only be used for XenoTurret.");

        preview = Core.atlas.find(block.name + "-preview", block.region);
        outline = Core.atlas.find(block.name + "-outline");
        liquid = Core.atlas.find(block.name + "-liquid");
        top = Core.atlas.find(block.name + "-top");
        heat = Core.atlas.find(block.name + "-heat");
        base = Core.atlas.find(block.name + "-base");

        for (var part : parts) {
            part.turretShading = true;
            part.load(block.name);
        }

        if (!base.found() && block.minfo.mod != null)
            base = Core.atlas.find(block.minfo.mod.name + "-" + basePrefix + "block-" + block.size);
        if (!base.found())
            base = Core.atlas.find(basePrefix + "block-" + block.size);
    }

    @Override
    public void getRegionsToOutline(Block block, Seq<TextureRegion> out) {
        for (var part : parts) {
            part.getOutlines(out);
        }

        if (block.region.found() && !(block.outlinedIcon > 0
                && block.outlinedIcon < block.getGeneratedIcons().length
                && block.getGeneratedIcons()[block.outlinedIcon].equals(block.region))) {
            out.add(block.region);
        }

        block.resetGeneratedIcons();
    }

    @Override
    public TextureRegion[] icons(Block block) {
        return top.found() ? new TextureRegion[]{base, preview, top} : new TextureRegion[]{base, preview};
    }

    @Override
    public void drawPlan(Block block, BuildPlan plan, Eachable<BuildPlan> list) {
        float rot = block.rotate ? plan.rotation * 90f - 90f : 0f;

        Draw.rect(base, plan.drawx(), plan.drawy());
        Draw.rect(preview, plan.drawx(), plan.drawy(), rot);
        if (top.found()) {
            Draw.rect(top, plan.drawx(), plan.drawy(), rot);
        }
    }

    @Override
    public void draw(Building build) {
        XenoTurret turret = (XenoTurret) build.block;
        XenoTurretBuild tb = (XenoTurretBuild) build;

        float rx = tb.recoilOffset.x, ry = tb.recoilOffset.y;

        Draw.rect(base, build.x, build.y);
        Draw.color();

        Draw.z(shadowLayer);
        Drawf.shadow(preview, build.x + rx - turret.elevation, build.y + ry - turret.elevation, tb.drawrot());

        Draw.z(turretLayer);

        drawTurret(turret, tb);
        drawHeat(turret, tb);

        if (parts.size > 0) {
            if (outline.found()) {
                Draw.z(turretLayer - 0.01f);
                Draw.rect(outline, build.x + rx, build.y + ry, tb.drawrot());
                Draw.z(turretLayer);
            }

            float progress = tb.progress();
            var params = DrawPart.params.set(
                    tb.shootWarmup, 1f - progress, 1f - progress,
                    tb.heat, tb.curRecoil, tb.charge,
                    tb.x + rx, tb.y + ry, tb.turretRotation);

            for (var part : parts) {
                params.setRecoil(tb.curRecoil);
                part.draw(params);
            }
        }
    }

    public void drawTurret(XenoTurret block, XenoTurretBuild build) {
        float x = build.x + build.recoilOffset.x, y = build.y + build.recoilOffset.y;

        if (block.region.found()) {
            Draw.rect(block.region, x, y, build.drawrot());
        }

        if (liquid.found() && build.liquids != null) {
            Liquid toDraw = liquidDraw == null ? build.liquids.current() : liquidDraw;
            Drawf.liquid(liquid, x, y,
                    build.liquids.get(toDraw) / block.liquidCapacity,
                    toDraw.color.write(Tmp.c1).a(1f), build.drawrot());
        }

        if (top.found()) {
            Draw.rect(top, x, y, build.drawrot());
        }
    }

    public void drawHeat(XenoTurret block, XenoTurretBuild build) {
        if (build.heat <= 0.00001f || !heat.found()) return;

        Drawf.additive(heat, block.heatColor.write(Tmp.c1).a(build.heat),
                build.x + build.recoilOffset.x, build.y + build.recoilOffset.y,
                build.drawrot(), heatLayer);
    }
}