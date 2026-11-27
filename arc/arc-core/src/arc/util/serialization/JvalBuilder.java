package arc.util.serialization;

import arc.struct.*;
import arc.util.*;

/** Writer building a {@link Jval} tree, instead of writing it to a file. */
public class JvalBuilder implements JsonWriter{
    protected final Seq<Jval> stack = new Seq<>();
    protected @Nullable String name;
    protected @Nullable Jval root;

    public @Nullable Jval result(){
        return root;
    }

    public void reset(){
        stack.clear();
        name = null;
        root = null;
    }

    protected void add(Jval value){
        if(stack.isEmpty()){
            if(root != null)
                throw new SerializationException("A value has already been written.");
            root = value;
        }else{
            Jval parent = stack.peek();
            if(parent.isArray()){
                parent.add(value);
            }else{
                if(name == null)
                    throw new IllegalStateException("Name must be set.");
                parent.put(name, value);
                name = null;
            }
        }
    }

    @Override
    public JsonWriter name(String name){
        if(stack.isEmpty() || !stack.peek().isObject())
            throw new IllegalStateException("Current item must be an object.");
        this.name = name;
        return this;
    }

    @Override
    public JsonWriter object(){
        Jval object = Jval.newObject();
        add(object);
        stack.add(object);
        return this;
    }

    @Override
    public JsonWriter array(){
        Jval array = Jval.newArray();
        add(array);
        stack.add(array);
        return this;
    }

    @Override
    public JsonWriter value(Object value){
        add(Jval.valueOf(value));
        return this;
    }

    @Override
    public JsonWriter object(String name){
        name(name);
        return object();
    }

    @Override
    public JsonWriter array(String name){
        name(name);
        return array();
    }

    @Override
    public JsonWriter set(String name, Object value){
        name(name);
        return value(value);
    }

    @Override
    public JsonWriter pop(){
        if(stack.isEmpty())
            throw new IllegalStateException("No object or array to pop.");
        stack.pop();
        return this;
    }

    @Override
    public void close(){
        stack.clear();
    }
}
