package mindustry.world.blocks.environment;

import arc.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.math.geom.*;
import mindustry.annotations.Annotations.*;
import mindustry.gen.*;
import mindustry.world.*;

import static mindustry.Vars.*;

/** Renders floors in packed square tiles, sized to be as large as possible given the provided size constraints. Concept and some code taken from Twcash/Aquarion. */
public class TiledFloor extends Floor{
    public TextureRegion[][][][] sizedRegions;
    public int maxSize = 3;

    public TiledFloor(String name){
        super(name);
    }

    public TiledFloor(String name, int variants, int maxSize){
        super(name);
        this.variants = variants;
        this.maxSize = maxSize;
    }

    @Override
    public void load(){
        super.load();

        sizedRegions = loadSizedRegions(this, variants, maxSize);
    }

    @Override
    public void floorChanged(Tile tile){
        updateTiling(this, tile, maxSize, true);
    }

    @Override
    public void drawMain(Tile tile){
        drawTiled(this, tile, sizedRegions, maxSize, variants, true);
    }

    //the tiling of floors and walls, whose states are kept in different temporary states of the world

    /** @return the regions of each size and variant of this block, split into tiles; its region is used for the missing sizes. */
    public static TextureRegion[][][][] loadSizedRegions(Block block, int variants, int maxSize){
        TextureRegion[][][][] sizedRegions = new TextureRegion[maxSize + 1][Math.max(variants, 1)][][];

        for(int size = 1; size <= maxSize; size++){
            for(int v = 0; v < Math.max(variants, 1); v++){
                TextureRegion base = Core.atlas.find(block.name + "-" + size + "-" + v);
                int actualSize = size;
                if(!base.found()) base = Core.atlas.find(block.name + "-" + size);
                if(!base.found()){
                    actualSize = 1; //the 1x1 sprite should not be split like a larger region
                    base = block.region;
                }

                sizedRegions[size][v] = base.split(base.width / actualSize, base.height / actualSize);
            }
        }
        return sizedRegions;
    }

    /** Scans the tiling again if this tile changed. */
    public static void updateTiling(Block block, Tile tile, int maxSize, boolean floor){
        //TODO: none of this state needs to update on servers right now, but it could cause issues if blocks require a certain alignment
        //either way, this wouldn't be called on map load on servers, so it's broken there
        if(headless) return;

        if(!state.generating && TiledState.changes(tiledState(tile, floor)) != tiledChanges(floor)){
            scanTiling(block, tile, maxSize, floor);
        }
    }

    /** Draws the part of its square that this tile covers. */
    public static void drawTiled(Block block, Tile tile, TextureRegion[][][][] sizedRegions, int maxSize, int variants, boolean floor){
        long state = tiledState(tile, floor);
        //stale state, start scanning.
        if(TiledState.changes(state) != tiledChanges(floor)){
            scanTiling(block, tile, maxSize, floor);
            //state has most likely updated
            state = tiledState(tile, floor);
        }

        int size = Mathf.clamp(TiledState.size(state), 1, maxSize);
        int cx = TiledState.x(state), cy = TiledState.y(state);
        //same as the variants of floors and walls
        int variant = Mathf.randomSeed(Point2.pack(tile.x - cx, tile.y - cy), 0, Math.max(0, variants - 1));

        TextureRegion[][] regions = sizedRegions[size][variant];

        Draw.rect(regions[Mathf.clamp(cx, 0, regions.length - 1)][Mathf.clamp(size - 1 - cy, 0, regions[0].length - 1)], tile.worldx(), tile.worldy());
    }

    /** Finds the biggest square starting at this tile, and assigns it to the tiles it covers. */
    static void scanTiling(Block block, Tile tile, int maxSize, boolean floor){
        //max size possible
        int size = maxSize;
        int changes = tiledChanges(floor);
        boolean isOverlay = floor && tile.overlay() == block;

        //scan to the top right for the biggest size possible
        for(int cx = 0; cx < size; cx++){
            for(int cy = 0; cy < size; cy++){
                Tile other = tile.nearby(cx, cy);
                if(other == null || (floor ? (isOverlay ? other.overlay() : other.floor()) : other.block()) != block || TiledState.changes(tiledState(other, floor)) == changes){
                    int max = Math.max(cx, cy);
                    size = Math.min(max, size);
                }
            }
        }

        //assign roots based on max value
        for(int cx = 0; cx < size; cx++){
            for(int cy = 0; cy < size; cy++){
                Tile other = tile.nearby(cx, cy);
                if(other != null){
                    long otherState = tiledState(other, floor);

                    if(!headless && TiledState.changes(otherState) != 0){
                        Tile otherRoot = other.nearby(-TiledState.x(otherState), -TiledState.y(otherState));
                        if(otherRoot != null){
                            Core.app.post(() -> renderer.blocks.floor.recacheTile(otherRoot));
                        }
                    }

                    //mark as updated
                    long tiledState = TiledState.get(cx, cy, size, changes);
                    if(floor){
                        state.world.setTmpFloorState(other.array(), tiledState);
                    }else{
                        state.world.setTmpBlockState(other.array(), tiledState);
                    }
                    if(!headless && otherState != 0){
                        Core.app.post(() -> renderer.blocks.floor.recacheTile(other));
                    }
                }
            }
        }
    }

    static long tiledState(Tile tile, boolean floor){
        return floor ? state.world.getTmpFloorState(tile.array()) : state.world.getTmpBlockState(tile.array());
    }

    /** @return the change counter of the world; tiling states older than it are stale. */
    static int tiledChanges(boolean floor){
        return floor ? state.world.floorChanges : state.world.tileChanges;
    }

    @Struct
    class TiledStateStruct{
        @StructField(4)
        int x;
        @StructField(4)
        int y;
        @StructField(8)
        int size;

        int changes;
    }
}
