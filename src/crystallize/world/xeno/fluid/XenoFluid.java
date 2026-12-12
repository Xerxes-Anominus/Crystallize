package crystallize.world.xeno.fluid;

import arc.util.Nullable;
import arc.graphics.Color;
import mindustry.content.StatusEffects;
import mindustry.type.Liquid;
import mindustry.type.UnitType;

public class XenoFluid extends Liquid {
    public float damagePercent = 4f;
    
    public int reach = 1;
    
    public float minPuddle = 2f;
    
    public boolean affectDerelict = true;
    
    public float legsDamageMultiplier = 0.5f;
    
    public boolean affectFlying = false;
    
    public boolean affectHovering = false;
    
    public boolean convertUnits = true;
    
    public float crystalInterval = 3f;
    
    public int crystalsPerSize = 1;
    
    @Nullable
    public UnitType crystal;

    public XenoFluid(String name) {
        super(name, Color.valueOf("ae16d2"));
        lightColor = Color.valueOf("ae16d2").a(0.4f);
        effect = StatusEffects.none;
        flammability = 0f;
        explosiveness = 0f;
        XenoFluidSystem.hook();
    }

    @Override
    public void init() {
        super.init();
        XenoFluidSystem.register(this);
    }
}