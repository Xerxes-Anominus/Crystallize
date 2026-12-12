package crystallize.world.xeno.grow;

import arc.struct.Seq;
import crystallize.world.xeno.XenoBlock;
import crystallize.world.xeno.fluid.XenoFluidFloor;
import mindustry.game.Team;
import mindustry.world.Tile;

public class XenoPump extends XenoBlock {
    private static final Seq<Tile> tmp = new Seq<>();
    
    public float growPerTile = 0.004f;
    public float upgradePerTile = 0.02f;
    public int minFluidTiles = 1;
    
    public int maxPerCore = 6;
    public boolean ignoreDistance = true;

    public XenoPump(String name) {
        super(name);
        solid = true;
        update = true;
    }
    
    public int fluidTiles(Tile tile) {
        tmp.clear();
        tile.getLinkedTilesAs(this, tmp);
        int n = 0;

        for(Tile t : tmp) {
            if(XenoFluidFloor.is(t)) n++;
        }

        tmp.clear();

        return n;
    }

    @Override
    public boolean canPlaceOn(Tile tile, Team team, int rotation) {
        return tile != null && fluidTiles(tile) >= minFluidTiles;
    }

    public class XenoPumpBuild extends XenoBuild {
        private int fluid = -1;
        private float recount;

        @Override
        public void updateTile() {
            super.updateTile();
            recount -= delta();

            if(fluid < 0 || recount <= 0f) {
                fluid = fluidTiles(tile);
                recount = 120f;
            }

            if(fluid < minFluidTiles || !(owner instanceof XenoCore.XenoCoreBuild core) || !core.isValid()) return;
            core.addGrow(growPerTile * fluid * delta());
            core.addUpgrade(upgradePerTile * fluid * delta());
        }
    }
}