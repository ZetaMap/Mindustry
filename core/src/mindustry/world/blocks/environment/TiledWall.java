package mindustry.world.blocks.environment;

import arc.graphics.g2d.*;
import mindustry.world.*;

/** Renders walls in packed square tiles, sized to be as large as possible given the provided size constraints. Concept and some code taken from Twcash/Aquarion. */
public class TiledWall extends StaticWall{
    public TextureRegion[][][][] sizedRegions;
    public int maxSize = 3;

    public TiledWall(String name){
        super(name);
    }

    public TiledWall(String name, int variants, int maxSize){
        super(name);
        this.variants = variants;
        this.maxSize = maxSize;
    }

    @Override
    public void load(){
        super.load();

        sizedRegions = TiledFloor.loadSizedRegions(this, variants, maxSize);
    }

    @Override
    public void blockChanged(Tile tile){
        TiledFloor.updateTiling(this, tile, maxSize, false);
    }

    @Override
    public void drawBase(Tile tile){
        TiledFloor.drawTiled(this, tile, sizedRegions, maxSize, variants, false);
    }
}
