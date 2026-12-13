package mindustry.maps.filters;

import arc.math.*;
import arc.struct.*;
import mindustry.core.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.storage.*;

public class RandomItemFilter extends GenerateFilter{
    public Seq<ItemStack> drops = new Seq<>();
    public float chance = 0.3f;

    @Override
    public FilterOption[] options(){
        return new FilterOption[0];
    }

    @Override
    public void apply(World world, GenerateInput in){
        for(Tile tile : world){
            if(tile.block() instanceof StorageBlock && !(tile.block() instanceof CoreBlock)){
                drops.each(stack -> Mathf.chance(chance), stack -> tile.build.items.add(stack.item, Math.min(Mathf.random(stack.amount), tile.block().itemCapacity)));
            }
        }
    }

    @Override
    public boolean isPost(){
        return true;
    }
}
