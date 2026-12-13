package mindustry.world.blocks;

import arc.util.serialization.*;
import arc.util.serialization.Json.*;
import arc.util.*;
import mindustry.world.meta.*;

import java.util.*;

public class Attributes implements JsonSerializable{
    private float[] arr = new float[Attribute.all.length];

    public void clear(){
        Arrays.fill(arr, 0);
    }

    public float get(Attribute attr){
        check();
        return arr[attr.id];
    }

    public void set(Attribute attr, float value){
        check();
        arr[attr.id] = value;
    }

    public void add(Attributes other){
        check();
        other.check();
        for(int i = 0; i < arr.length; i++){
            arr[i] += other.arr[i];
        }
    }

    public void add(Attributes other, float scl){
        check();
        other.check();
        for(int i = 0; i < arr.length; i++){
            arr[i] += other.arr[i] * scl;
        }
    }

    @Override
    public void write(Json json, JsonWriter writer){
        check();
        Structs.each(at -> arr[at.id] != 0, at -> json.writeValue(writer, at.name, arr[at.id]), Attribute.all);
    }

    @Override
    public void read(Json json, Jval data){
        check();
        Structs.each(at -> arr[at.id] = data.getFloat(at.name, 0), Attribute.all);
    }

    private void check(){
        if(arr.length != Attribute.all.length){
            var last = arr;
            arr = new float[Attribute.all.length];
            System.arraycopy(last, 0, arr, 0, Math.min(last.length, arr.length));
        }
    }

    @Override
    public String toString(){
        StringBuilder res = new StringBuilder();
        res.append("Attributes{");
        boolean any = false;
        for(int i = 0; i < arr.length; i++){
            if(arr[i] != 0){
                res.append(Attribute.all[i]).append(": ").append(arr[i]).append(", ");
                any = true;
            }
        }
        if(any) res.setLength(res.length() - 2);
        res.append("}");
        return res.toString();
    }
}
