package crystallize.type.unit;

import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.struct.Seq;
import crystallize.graphics.CrystGradient;
import mindustry.entities.part.DrawPart;

public class TintedPart extends DrawPart {
    public final XenoUnitType type;
    public final DrawPart inner;
    public final int index;

    private final String indexKey, suffixKey;

    public TintedPart(XenoUnitType type, DrawPart inner, int index) {
        this.type = type;
        this.inner = inner;
        this.index = index;
        this.under = inner.under;
        this.weaponIndex = inner.weaponIndex;
        this.recoilIndex = inner.recoilIndex;
        this.turretShading = inner.turretShading;
        
        indexKey = CrystGradient.partKey(index);
        suffixKey = CrystGradient.partSuffixKey(inner, index);
    }

    @Override
    public void draw(PartParams params) {
        CrystGradient g = type.gradientFor(indexKey, suffixKey, "parts");

        if(g == null || !CrystGradient.canShade()) {
            inner.draw(params);
            return;
        }

        g.shadePart(inner, params, Draw.z(), params.x, params.y, params.rotation, type.gradientSize());
    }

    @Override
    public void load(String name) {
        inner.load(name);
    }

    @Override
    public void getOutlines(Seq<TextureRegion> out) {
        inner.getOutlines(out);
    }
}