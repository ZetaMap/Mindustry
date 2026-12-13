package mindustry.mod.patch;

import arc.struct.*;
import arc.util.*;

@SuppressWarnings("unchecked")
public class ObjectMapNode extends MapNode{
    final ObjectMap<Object, Object> map;

    public ObjectMapNode(PatchContext context, @Nullable PatchNode parent, String name, Object value, PatchType type){
        super(context, parent, name, value, type);
        map = (ObjectMap<Object, Object>)value;
    }

    @Override
    protected @Nullable Class<?> keyType(){
        return type.keyType;
    }

    @Override
    protected PatchType childType(Object key){
        return PatchType.of(type.elementType);
    }

    @Override
    protected @Nullable Object get(Object key){
        return map.get(key);
    }

    @Override
    protected void put(Object key, @Nullable Object value){
        context.snapshot(map);
        map.put(key, value);
    }

    @Override
    protected void remove(Object key){
        context.snapshot(map);
        map.remove(key);
    }
}
