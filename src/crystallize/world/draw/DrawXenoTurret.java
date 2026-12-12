package crystallize.world.draw;

import arc.Core;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.struct.Seq;
import arc.util.Eachable;
import arc.util.Nullable;
import arc.util.Tmp;
import crystallize.graphics.CrystGradient;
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
    
    private String[] indexKeys = {}, suffixKeys = {};

    public DrawXenoTurret() {}

    public DrawXenoTurret(String basePrefix) {
        this.basePrefix = basePrefix;
    }

    @Override
    public void load(Block block) {
        if(!(block instanceof XenoTurret)) {
            throw new ClassCastException("DrawXenoTurret can only be used for XenoTurret.");
        }

        preview = Core.atlas.find(block.name + "-preview", block.region);
        outline = Core.atlas.find(block.name + "-outline");
        liquid = Core.atlas.find(block.name + "-liquid");
        top = Core.atlas.find(block.name + "-top");
        heat = Core.atlas.find(block.name + "-heat");
        base = Core.atlas.find(block.name + "-base");

        indexKeys = new String[parts.size];
        suffixKeys = new String[parts.size];

        for(int i = 0; i < parts.size; i++) {
            DrawPart part = parts.get(i);
            part.turretShading = true;
            part.load(block.name);
            indexKeys[i] = CrystGradient.partKey(i);
            suffixKeys[i] = CrystGradient.partSuffixKey(part, i);
        }

        if(!base.found() && block.minfo.mod != null) {
            base = Core.atlas.find(block.minfo.mod.name + "-" + basePrefix + "block-" + block.size);
        }

        if(!base.found()) base = Core.atlas.find(basePrefix + "block-" + block.size);
    }

    @Override
    public void getRegionsToOutline(Block block, Seq<TextureRegion> out) {
        for(var part : parts) {
            part.getOutlines(out);
        }

        boolean regionAlreadyOutlined = block.outlinedIcon > 0
            && block.outlinedIcon < block.getGeneratedIcons().length
            && block.getGeneratedIcons()[block.outlinedIcon].equals(block.region);

        if(block.region.found() && !regionAlreadyOutlined) out.add(block.region);
        block.resetGeneratedIcons();
    }

    @Override
    public TextureRegion[] icons(Block block) {
        return top.found() ? new TextureRegion[]{base, preview, top} : new TextureRegion[]{base, preview};
    }
    
    protected void rect(XenoTurret turret, String key, TextureRegion region, float x, float y, float rot, float cx, float cy) {
        CrystGradient g = turret.gradientFor(key);

        if(g == null) Draw.rect(region, x, y, rot);
        else g.draw(region, x, y, rot, cx, cy, turret.size * 8f);
    }

    protected void drawPart(XenoTurret turret, DrawPart part, int index, DrawPart.PartParams params, float cx, float cy, float rot) {
        CrystGradient g = turret.gradientFor(indexKeys[index], suffixKeys[index], "parts");

        if(g == null || !CrystGradient.canShade()) {
            part.draw(params);
            return;
        }

        g.shadePart(part, params, Draw.z(), cx, cy, rot, turret.size * 8f);
    }

    @Override
    public void drawPlan(Block block, BuildPlan plan, Eachable<BuildPlan> list) {
        float rot = block.rotate ? plan.rotation * 90f - 90f : 0f;
        XenoTurret turret = (XenoTurret)block;
        float px = plan.drawx(), py = plan.drawy();

        rect(turret, "base", base, px, py, 0f, px, py);
        rect(turret, "body", preview, px, py, rot, px, py);

        if(top.found()) rect(turret, "top", top, px, py, rot, px, py);
    }

    @Override
    public void draw(Building build) {
        XenoTurret turret = (XenoTurret)build.block;
        XenoTurretBuild tb = (XenoTurretBuild)build;
        float rx = tb.recoilOffset.x, ry = tb.recoilOffset.y;

        rect(turret, "base", base, build.x, build.y, 0f, build.x, build.y);
        Draw.color();
        Draw.z(shadowLayer);
        Drawf.shadow(preview, build.x + rx - turret.elevation, build.y + ry - turret.elevation, tb.drawrot());
        Draw.z(turretLayer);
        drawTurret(turret, tb);
        drawHeat(turret, tb);

        if(parts.size > 0) drawParts(turret, tb);
    }

    private void drawParts(XenoTurret turret, XenoTurretBuild tb) {
        float rx = tb.recoilOffset.x, ry = tb.recoilOffset.y;

        if(outline.found()) {
            Draw.z(turretLayer - 0.01f);
            Draw.rect(outline, tb.x + rx, tb.y + ry, tb.drawrot());
            Draw.z(turretLayer);
        }

        float progress = tb.progress();
        var params = DrawPart.params.set(
            tb.shootWarmup, 1f - progress, 1f - progress,
            tb.heat, tb.curRecoil, tb.charge,
            tb.x + rx, tb.y + ry, tb.turretRotation);

        for(int i = 0; i < parts.size; i++) {
            params.setRecoil(tb.curRecoil);
            drawPart(turret, parts.get(i), i, params, tb.x, tb.y, tb.drawrot());
        }
    }

    public void drawTurret(XenoTurret block, XenoTurretBuild build) {
        float x = build.x + build.recoilOffset.x, y = build.y + build.recoilOffset.y;

        if(block.region.found()) {
            rect(block, "body", block.region, x, y, build.drawrot(), build.x, build.y);
        }

        if(liquid.found() && build.liquids != null) {
            Liquid toDraw = liquidDraw == null ? build.liquids.current() : liquidDraw;
            Drawf.liquid(liquid, x, y,
                build.liquids.get(toDraw) / block.liquidCapacity,
                toDraw.color.write(Tmp.c1).a(1f), build.drawrot());
        }

        if(top.found()) rect(block, "top", top, x, y, build.drawrot(), build.x, build.y);
    }

    public void drawHeat(XenoTurret block, XenoTurretBuild build) {
        if(build.heat <= 0.00001f || !heat.found()) return;

        Drawf.additive(heat, block.heatColor.write(Tmp.c1).a(build.heat),
            build.x + build.recoilOffset.x, build.y + build.recoilOffset.y,
            build.drawrot(), heatLayer);
    }
}