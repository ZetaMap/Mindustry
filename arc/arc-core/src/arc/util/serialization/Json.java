package arc.util.serialization;

import arc.files.*;
import arc.func.*;
import arc.struct.*;
import arc.struct.Queue;
import arc.struct.OrderedMap.*;
import arc.util.*;
import arc.util.io.*;
import arc.util.serialization.Jval.*;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/**
 * Reads/writes Java objects to/from JSON, automatically.
 * @author Nathan Sweet
 */
@SuppressWarnings("unchecked")
public class Json{
    private static final Object[] noDefaultValues = new Object[0];
    protected static final OrderedMap<Class, JsonSerializer> defaultInheritSerializers = new OrderedMap();

    private final ObjectMap<Class, OrderedMap<String, FieldMetadata>> typeToFields = new ObjectMap();
    private final ObjectMap<String, Class> tagToClass = new ObjectMap();
    private final ObjectMap<Class, String> classToTag = new ObjectMap();
    private final ObjectMap<Class, JsonSerializer> classToSerializer = new ObjectMap();
    private final OrderedMap<Class, JsonSerializer> inheritSerializers = new OrderedMap();
    private final ObjectMap<Class, Object[]> classToDefaultValues = new ObjectMap();
    private final ObjectMap<Class, Constructor> classToConstructor = new ObjectMap();
    private final ObjectMap<String, Class> nameToClass = new ObjectMap();
    private final ObjectMap<Class, ObjectMap<String, Enum>> classToEnumConstants = new ObjectMap();
    private final Object[] equals1 = {null}, equals2 = {null};

    /** Sets the serializer to use when the type being deserialized is not known (null). */
    public @Nullable JsonSerializer<?> defaultSerializer;
    /**
     * Sets the name of the JSON field to store the Java class name or class tag when required to avoid ambiguity during
     * deserialization. Set to null to never output this information, but be warned that deserialization may fail. Default is
     * "class".
     */
    public String typeName = "class";
    /** When true, field values that are identical to a newly constructed instance are not written. Default is true. */
    public boolean skipDefaultValues = true;
    /** When true, fields in the JSON that are not found on the class will not throw a {@link SerializationException}. Default is true. */
    public boolean ignoreUnknownFields = true;
    /** When true, {@link Enum#name()} is used to write enum values. When false, {@link Enum#toString()} is used which may not be unique. Default is true. */
    public boolean enumNames = true;
    /** When true, classes not implementing Serializable are allowed. This is very unsafe! */
    public boolean allowNonSerializableClasses = false;

    /** Sets a tag to use instead of the fully qualifier class name. This can make the JSON easier to read. */
    public void addClassTag(String tag, Class type){
        tagToClass.put(tag, type);
        classToTag.put(type, tag);
    }

    /** Returns the class for the specified tag, or null. */
    public Class getClass(String tag){
        return tagToClass.get(tag);
    }

    /** Returns the tag for the specified class, or null. */
    public String getTag(Class type){
        return classToTag.get(type);
    }

    /**
     * Registers a serializer to use for the specified type instead of the default behavior of serializing all of an objects
     * fields.
     */
    public <T> void setSerializer(Class<T> type, JsonSerializer<T> serializer){
        classToSerializer.put(type, serializer);
    }

    public <T> JsonSerializer<T> getSerializer(Class<T> type){
        return classToSerializer.get(type);
    }

    /** @return the serializer of the type, else the inherited one. */
    public @Nullable <T> JsonSerializer<T> findSerializer(Class<T> type){
        JsonSerializer<T> serializer = getSerializer(type);
        return serializer != null ? serializer : getInheritSerializer(type);
    }

    /** Keeps the subclasses before their parents, so the most specific serializer is found first. */
    public <T> void setInheritSerializer(Class<T> type, JsonSerializer<T> serializer){
        putInheritSerializer(inheritSerializers, type, serializer);
    }

    /** @return the inherited serializer of the type, the ones set having priority over the default serializers. */
    public @Nullable <T> JsonSerializer<T> getInheritSerializer(Class<T> type){
        JsonSerializer<T> serializer = inheritSerializers.get(inheritType(inheritSerializers, type));
        return serializer != null ? serializer : defaultInheritSerializers.get(inheritType(defaultInheritSerializers, type));
    }

    protected static void putInheritSerializer(OrderedMap<Class, JsonSerializer> serializers, Class type, JsonSerializer serializer){
        serializers.remove(type);
        Seq<Class> keys = serializers.orderedKeys();
        int index = keys.indexOf(c -> c.isAssignableFrom(type));
        serializers.put(type, serializer); // added at the end
        if(index != -1) keys.insert(index, keys.pop());
    }

    protected static @Nullable Class inheritType(OrderedMap<Class, JsonSerializer> serializers, Class type){
        return type == null ? null : serializers.orderedKeys().find(t -> t.isAssignableFrom(type));
    }

    public boolean isTypeNameSet(){
        return typeName != null;
    }

    /**
     * Sets the type of elements in a struct. When the element type is known, the class for each element in the struct
     * does not need to be written unless different from the element type.
     */
    public void setElementType(Class type, String fieldName, Class elementType){
        ObjectMap<String, FieldMetadata> fields = getFields(type);
        FieldMetadata metadata = fields.get(fieldName);
        if(metadata == null)
            throw new SerializationException("Field not found: " + fieldName + " (" + type.getName() + ")");
        metadata.elementType = elementType;
    }

    @SuppressWarnings("deprecation")
    public OrderedMap<String, FieldMetadata> getFields(Class type){
        OrderedMap<String, FieldMetadata> fields = typeToFields.get(type);
        if(fields != null) return fields;

        Seq<Class> classHierarchy = new Seq();
        Class nextClass = type;
        while(nextClass != Object.class){
            classHierarchy.add(nextClass);
            nextClass = nextClass.getSuperclass();
        }
        Seq<Field> allFields = new Seq<>();
        for(int i = classHierarchy.size - 1; i >= 0; i--)
            allFields.addAll(classHierarchy.get(i).getDeclaredFields());

        OrderedMap<String, FieldMetadata> nameToField = new OrderedMap(allFields.size);

        for(Field field: allFields){
            if(Modifier.isTransient(field.getModifiers())) continue;
            if(Modifier.isStatic(field.getModifiers())) continue;
            if(field.isSynthetic() || type.isEnum() || Reflect.isWrapper(type)) continue;

            //this is deprecated, but I know what I'm doing
            if(!field.isAccessible()){
                try{
                    field.setAccessible(true);
                }catch(Exception ex){
                    continue;
                }
            }

            FieldMetadata data = new FieldMetadata(field);

            nameToField.put(field.getName(), data);
        }
        typeToFields.put(type, nameToField);
        return nameToField;
    }


    public String toJson(Object object){
        return toJson(object, object == null ? null : object.getClass(), (Class)null);
    }

    public String toJson(Object object, Class knownType){
        return toJson(object, knownType, (Class)null);
    }

    public void toUBJson(Object object, Class knownType, OutputStream stream){
        writeValue(new UBJsonWriter(stream), object, knownType, null);
    }

    public void toUBJson(Object object, Class knownType, Class elementType, OutputStream stream){
        writeValue(new UBJsonWriter(stream), object, knownType, elementType);
    }

    public void toUBJson(Object object, OutputStream stream){
        toUBJson(object, object == null ? null : object.getClass(), null, stream);
    }

    public Jval toJval(Object object){
        return toJval(object, object == null ? null : object.getClass(), null);
    }

    public Jval toJval(Object object, Class knownType){
        return toJval(object, knownType, null);
    }

    public Jval toJval(Object object, Class knownType, Class elementType){
        return toJval(object, knownType, elementType, null);
    }

    /** @param keyType The type of the keys of a map. May be null if the type is unknown. */
    public Jval toJval(Object object, Class knownType, Class elementType, Class keyType){
        JvalBuilder builder = new JvalBuilder();
        writeValue(builder, object, knownType, elementType, keyType);
        return builder.result();
    }

    /**
     * @param knownType May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     */
    public String toJson(Object object, Class knownType, Class elementType){
        StringWriter buffer = new StringWriter();
        toJson(object, knownType, elementType, buffer);
        return buffer.toString();
    }

    public void toJson(Object object, Fi file){
        toJson(object, object == null ? null : object.getClass(), null, file);
    }

    /** @param knownType May be null if the type is unknown. */
    public void toJson(Object object, Class knownType, Fi file){
        toJson(object, knownType, null, file);
    }

    /**
     * @param knownType May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     */
    public void toJson(Object object, Class knownType, Class elementType, Fi file){
        try(Writer writer = file.writer(false, "UTF-8")){
            toJson(object, knownType, elementType, writer);
        }catch(Exception ex){
            throw new SerializationException("Error writing file: " + file, ex);
        }
    }

    public void toJson(Object object, Writer writer){
        toJson(object, object == null ? null : object.getClass(), null, writer);
    }

    /** @param knownType May be null if the type is unknown. */
    public void toJson(Object object, Class knownType, Writer writer){
        toJson(object, knownType, null, writer);
    }

    /**
     * @param knownType May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     */
    public void toJson(Object object, Class knownType, Class elementType, Writer writer){
        JsonWriter jsonWriter = new StringJsonWriter(writer, Jformat.minimal);
        try{
            writeValue(jsonWriter, object, knownType, elementType);
        }finally{
            Streams.close(jsonWriter);
        }
    }

    /** Writes all fields of the specified object to the current JSON object. */
    public void writeFields(JsonWriter writer, Object object){
        Class type = object.getClass();

        Object[] defaultValues = getDefaultValues(type);

        OrderedMap<String, FieldMetadata> fields = getFields(type);
        int i = 0;
        for(FieldMetadata metadata : new OrderedMapValues<>(fields)){
            Field field = metadata.field;
            try{
                Object value = field.get(object);
                if(defaultValues != null){
                    Object defaultValue = defaultValues[i++];
                    if(value == null && defaultValue == null) continue;
                    if(value != null && defaultValue != null){
                        if(value.equals(defaultValue)) continue;
                        if(value.getClass().isArray() && defaultValue.getClass().isArray()){
                            equals1[0] = value;
                            equals2[0] = defaultValue;
                            if(Arrays.deepEquals(equals1, equals2)) continue;
                        }
                    }
                }

                writer.name(field.getName());
                writeValue(writer, value, field.getType(), metadata.elementType);
            }catch(Exception ex){
                throw fieldError(field, type, ex, null);
            }
        }
    }

    private static SerializationException fieldError(Field field, Class type, Exception error, @Nullable Jval value){
        if(error instanceof IllegalAccessException){
            return new SerializationException("Error accessing field: " + field.getName() + " (" + type.getName() + ")", error);
        }
        SerializationException ex = error instanceof SerializationException ? (SerializationException)error : new SerializationException(error);
        if(value != null && ex != error) ex.addTrace(value.toString());
        ex.addTrace(field.getName() + " (" + type.getName() + ")");
        return ex;
    }

    private Object[] getDefaultValues(Class type){
        if(!skipDefaultValues) return null;
        if(type.isAnonymousClass()) type = type.getSuperclass();

        Object[] cached = classToDefaultValues.get(type);
        if(cached != null) return cached == noDefaultValues ? null : cached;

        Object object;
        try{
            object = newInstance(type);
        }catch(Exception ex){
            classToDefaultValues.put(type, noDefaultValues);
            return null;
        }

        ObjectMap<String, FieldMetadata> fields = getFields(type);
        Object[] values = new Object[fields.size];
        classToDefaultValues.put(type, values);

        int i = 0;
        for(FieldMetadata metadata : fields.values()){
            Field field = metadata.field;
            try{
                values[i++] = field.get(object);
            }catch(Exception ex){
                throw fieldError(field, type, ex, null);
            }
        }
        return values;
    }

    /** @see #writeField(JsonWriter, Object, String, String, Class) */
    public void writeField(JsonWriter writer, Object object, String name){
        writeField(writer, object, name, name, null);
    }

    /**
     * @param elementType May be null if the type is unknown.
     * @see #writeField(JsonWriter, Object, String, String, Class)
     */
    public void writeField(JsonWriter writer, Object object, String name, Class elementType){
        writeField(writer, object, name, name, elementType);
    }

    /** @see #writeField(JsonWriter, Object, String, String, Class) */
    public void writeField(JsonWriter writer, Object object, String fieldName, String jsonName){
        writeField(writer, object, fieldName, jsonName, null);
    }

    /**
     * Writes the specified field to the current JSON object.
     * @param elementType May be null if the type is unknown.
     */
    public void writeField(JsonWriter writer, Object object, String fieldName, String jsonName, Class elementType){
        Class type = object.getClass();
        ObjectMap<String, FieldMetadata> fields = getFields(type);
        FieldMetadata metadata = fields.get(fieldName);
        if(metadata == null)
            throw new SerializationException("Field not found: " + fieldName + " (" + type.getName() + ")");
        Field field = metadata.field;
        if(elementType == null) elementType = metadata.elementType;
        try{
            writer.name(jsonName);
            writeValue(writer, field.get(object), field.getType(), elementType);
        }catch(Exception ex){
            throw fieldError(field, type, ex, null);
        }
    }

    /**
     * Writes the value as a field on the current JSON object, without writing the actual class.
     * @param value May be null.
     * @see #writeValue(JsonWriter, String, Object, Class, Class)
     */
    public void writeValue(JsonWriter writer, String name, Object value){
        writer.name(name);
        if(value == null)
            writeValue(writer, value, null, null);
        else
            writeValue(writer, value, value.getClass(), null);
    }

    /**
     * Writes the value as a field on the current JSON object, writing the class of the object if it differs from the specified
     * known type.
     * @param value May be null.
     * @param knownType May be null if the type is unknown.
     * @see #writeValue(JsonWriter, String, Object, Class, Class)
     */
    public void writeValue(JsonWriter writer, String name, Object value, Class knownType){
        writer.name(name);
        writeValue(writer, value, knownType, null);
    }

    /**
     * Writes the value as a field on the current JSON object, writing the class of the object if it differs from the specified
     * known type. The specified element type is used as the default type for collections.
     * @param value May be null.
     * @param knownType May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     */
    public void writeValue(JsonWriter writer, String name, Object value, Class knownType, Class elementType){
        writer.name(name);
        writeValue(writer, value, knownType, elementType);
    }

    /**
     * Writes the value, without writing the class of the object.
     * @param value May be null.
     */
    public void writeValue(JsonWriter writer, Object value){
        if(value == null)
            writeValue(writer, value, null, null);
        else
            writeValue(writer, value, value.getClass(), null);
    }

    /**
     * Writes the value, writing the class of the object if it differs from the specified known type.
     * @param value May be null.
     * @param knownType May be null if the type is unknown.
     */
    public void writeValue(JsonWriter writer, Object value, Class knownType){
        writeValue(writer, value, knownType, null);
    }

    /**
     * Writes the value, writing the class of the object if it differs from the specified known type. The specified element type
     * is used as the default type for collections.
     * @param value May be null.
     * @param knownType May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     */
    public void writeValue(JsonWriter writer, Object value, Class knownType, Class elementType){
        writeValue(writer, value, knownType, elementType, null);
    }

    /**
     * Writes the value, writing the class of the object if it differs from the specified known type.
     * All the values go through this method, so overriding it is enough to change how they are written.
     * @param knownType May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @param keyType The type of the keys of a map. May be null if the type is unknown.
     */
    public void writeValue(JsonWriter writer, Object value, Class knownType, Class elementType, Class keyType){
        knownType = findActualType(knownType);

        if(value == null){
            writer.value(null);
            return;
        }

        if(Reflect.isValueType(knownType) || typeName == null && Reflect.isValueType(value.getClass())){
            writer.value(value);
            return;
        }

        Class actualType = findActualType(value.getClass());

        if(Reflect.isValueType(actualType)){
            writeObjectStart(writer, actualType, null);
            writeValue(writer, "value", value);
            writeObjectEnd(writer);
            return;
        }

        if(value instanceof JsonSerializable){
            writeObjectStart(writer, actualType, knownType);
            ((JsonSerializable)value).write(this, writer);
            writeObjectEnd(writer);
            return;
        }

        JsonSerializer serializer = findSerializer(actualType);
        if(serializer != null){
            serializer.write(this, writer, value, knownType, elementType, keyType);
            return;
        }

        if(actualType.isArray()){
            if(elementType == null) elementType = actualType.getComponentType();
            int length = java.lang.reflect.Array.getLength(value);
            writer.writeArrayStart();
            for(int i = 0; i < length; i++)
                writeValue(writer, java.lang.reflect.Array.get(value, i), elementType, null);
            writer.writeArrayEnd();
            return;
        }

        writeObjectStart(writer, actualType, knownType);
        writeFields(writer, value);
        writeObjectEnd(writer);
    }

    /** @param knownType May be null if the type is unknown. */
    public void writeObjectStart(JsonWriter writer, String name, Class actualType, Class knownType){
        writer.name(name);
        writeObjectStart(writer, actualType, knownType);
    }

    /**
     * Starts writing an object, writing the actualType to a field if needed.
     * @param knownType May be null if the type is unknown.
     */
    public void writeObjectStart(JsonWriter writer, Class actualType, Class knownType){
        writer.writeObjectStart();
        if(knownType == null || knownType != actualType) writeType(writer, actualType);
    }

    public void writeObjectEnd(JsonWriter writer){
        writer.writeObjectEnd();
    }

    public void writeType(JsonWriter writer, Class type){
        if(typeName == null) return;
        String className = getTag(type);
        if(className == null) className = type.getName();
        writer.set(typeName, className);
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, Reader reader){
        return fromJson(type, null, reader);
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, Class elementType, Reader reader){
        return readValue(type, elementType, Jval.read(reader));
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, InputStream input){
        return fromJson(type, null, input);
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, Class elementType, InputStream input){
        return readValue(type, elementType, Jval.read(new InputStreamReader(input)));
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, Fi file){
        return fromJson(type, null, file);
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, Class elementType, Fi file){
        try{
            return readValue(type, elementType, Jval.read(file));
        }catch(Exception ex){
            throw new SerializationException("Error reading file: " + file, ex);
        }
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, char[] data, int offset, int length){
        return fromJson(type, null, data, offset, length);
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, Class elementType, char[] data, int offset, int length){
        return readValue(type, elementType, Jval.read(new String(data, offset, length)));
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, String json){
        return fromJson(type, null, json);
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T fromJson(Class<T> type, Class elementType, String json){
        return readValue(type, elementType, Jval.read(json));
    }

    public void readField(Object object, String name, Jval jsonData){
        readField(object, name, name, null, jsonData);
    }

    public void readField(Object object, String name, Class elementType, Jval jsonData){
        readField(object, name, name, elementType, jsonData);
    }

    public void readField(Object object, String fieldName, String jsonName, Jval jsonData){
        readField(object, fieldName, jsonName, null, jsonData);
    }

    /** @param elementType May be null if the type is unknown. */
    public void readField(Object object, String fieldName, String jsonName, Class elementType, Jval jsonMap){
        Class type = object.getClass();
        ObjectMap<String, FieldMetadata> fields = getFields(type);
        FieldMetadata metadata = fields.get(fieldName);
        if(metadata == null)
            throw new SerializationException("Field not found: " + fieldName + " (" + type.getName() + ")");
        Field field = metadata.field;
        if(elementType == null) elementType = metadata.elementType;
        readField(object, field, jsonName, elementType, metadata.keyType, jsonMap);
    }

    /**
     * @param object May be null if the field is static.
     * @param elementType May be null if the type is unknown.
     */
    public void readField(Object object, Field field, String jsonName, Class elementType, Jval jsonMap){
        readField(object, field, jsonName, elementType, null, jsonMap);
    }

    /**
     * @param object May be null if the field is static.
     * @param elementType May be null if the type is unknown.
     * @param keyType May be null if the type is unknown.
     */
    public void readField(Object object, Field field, String jsonName, Class elementType, Class keyType, Jval jsonMap){
        Jval jsonValue = jsonMap.get(jsonName);
        if(jsonValue != null) setField(object, field, field.getDeclaringClass(), elementType, keyType, jsonValue);
    }

    protected void setField(Object object, Field field, Class type, Class elementType, Class keyType, Jval value){
        try{
            field.set(object, readValue(field.getType(), elementType, keyType, value));
        }catch(Exception ex){
            throw fieldError(field, type, ex, value);
        }
    }

    public void readFields(Object object, Jval jsonMap){
        Class type = object.getClass();
        ObjectMap<String, FieldMetadata> fields = getFields(type);
        for(ObjectMap.Entry<String, Jval> entry : jsonMap.asObject()){
            String name = entry.key;
            Jval child = entry.value;
            FieldMetadata metadata = fields.get(name.indexOf(' ') < 0 ? name : name.replace(" ", "_"));
            if(metadata == null){
                if(name.equals(typeName)) continue;
                if(ignoreUnknownFields || ignoreUnknownField(type, name)){
                    continue;
                }else{
                    SerializationException ex = new SerializationException("Field not found: " + name + " (" + type.getName() + ")");
                    ex.addTrace(child.toString());
                    throw ex;
                }
            }
            setField(object, metadata.field, type, metadata.elementType, metadata.keyType, child);
        }
    }

    /**
     * Called for each unknown field name encountered by {@link #readFields(Object, Jval)} when {@link #ignoreUnknownFields}
     * is false to determine whether the unknown field name should be ignored.
     * @param type The object type being read.
     * @param fieldName A field name encountered in the JSON for which there is no matching class field.
     * @return true if the field name should be ignored and an exception won't be thrown by
     * {@link #readFields(Object, Jval)}.
     */
    protected boolean ignoreUnknownField(Class type, String fieldName){
        return false;
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T readValue(String name, Class<T> type, Jval jsonMap){
        return readValue(type, null, jsonMap.get(name));
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T readValue(String name, Class<T> type, T defaultValue, Jval jsonMap){
        Jval jsonValue = jsonMap.get(name);
        if(jsonValue == null) return defaultValue;
        return readValue(type, null, jsonValue);
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T readValue(String name, Class<T> type, Class elementType, Jval jsonMap){
        return readValue(type, elementType, jsonMap.get(name));
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T readValue(String name, Class<T> type, Class elementType, T defaultValue, Jval jsonMap){
        Jval jsonValue = jsonMap.get(name);
        return readValue(type, elementType, defaultValue, jsonValue);
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T readValue(Class<T> type, Class elementType, T defaultValue, Jval jsonData){
        if(jsonData == null) return defaultValue;
        return readValue(type, elementType, jsonData);
    }

    /**
     * @param type May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T readValue(Class<T> type, Jval jsonData){
        return readValue(type, null, jsonData);
    }

    public <T> T readValue(Class<T> type, Class elementType, Jval jsonData){
        return readValue(type, elementType, (Class)null, jsonData);
    }

    /**
     * @param type May be null if the type is unknown.
     * @param elementType May be null if the type is unknown.
     * @param keyType The type of the keys of a map. May be null if the type is unknown.
     * @return May be null.
     */
    public <T> T readValue(Class<T> type, Class elementType, Class keyType, Jval jsonData){
        if(jsonData == null) return null;

        if(jsonData.isObject()){
            String className = typeName == null ? null : jsonData.getString(typeName, null);
            if(className != null){
                type = resolveClass(className);
            }

            if(type == null){
                if(defaultSerializer != null) return (T)defaultSerializer.read(this, jsonData, type, elementType, keyType);
                return (T)jsonData;
            }
        }else if(jsonData.isArray() && (type == null || type == Object.class)){
            type = (Class<T>)Seq.class;
        }

        if(type != null){
            JsonSerializer serializer = getSerializer(type);
            boolean serializable = JsonSerializable.class.isAssignableFrom(type);

            // A Serializable may be read as an array, even though it will be written as an object.
            if(serializer == null && !(serializable && jsonData.isObject())) serializer = getInheritSerializer(type);
            if(serializer != null) return (T)serializer.read(this, jsonData, type, elementType, keyType);

            if(serializable){
                Object object = newInstance(type);
                ((JsonSerializable)object).read(this, jsonData);
                return (T)object;
            }

            if(jsonData.isObject()){
                if(Reflect.isValueType(type)) return readValue("value", type, jsonData);

                Object object = newInstance(type);
                readFields(object, jsonData);
                return (T)object;
            }
        }

        if(jsonData.isArray()){
            if(!type.isArray()) throw new SerializationException("Unable to convert value to required type: " + jsonData + " (" + type.getName() + ")");
            Class componentType = type.getComponentType();
            if(elementType == null) elementType = componentType;
            JsonArray array = jsonData.asArray();
            Object result = java.lang.reflect.Array.newInstance(componentType, array.size);
            int i = 0;
            for(Jval child : array)
                java.lang.reflect.Array.set(result, i++, readValue(elementType, null, child));
            return (T)result;
        }

        return readPrimitive(type, jsonData);
    }

    public <T> T readPrimitive(Class<T> type, Jval jsonData){
        if(jsonData.isNull()) return null;
        Class<?> boxed = type == null || type == Object.class ? null : Reflect.box(type);
        // Read as float if type is unknown and data is a number
        if(boxed == null) return (T)(jsonData.isNumber() ? (Object)jsonData.asFloat() : jsonData.value());
        if(boxed == Number.class && jsonData.isNumber() || boxed == Boolean.class && jsonData.isBoolean()) return (T)jsonData.value();

        String string = jsonData.asString();
        if(boxed == String.class || boxed == CharSequence.class) return (T)string;
        if(boxed == Boolean.class) return (T)Boolean.valueOf(string);
        if(boxed == Character.class && !string.isEmpty()) return (T)(Character)string.charAt(0);
        if(boxed == Float.class && string.endsWith("f,")) jsonData = Jval.valueOf(string.substring(0, string.length() - 2));

        // The number methods of a string parse it
        try{
            if(boxed == Integer.class) return (T)(Integer)jsonData.asInt();
            if(boxed == Float.class) return (T)(Float)jsonData.asFloat();
            if(boxed == Long.class) return (T)(Long)jsonData.asLong();
            if(boxed == Double.class) return (T)(Double)jsonData.asDouble();
            if(boxed == Short.class) return (T)(Short)jsonData.asShort();
            if(boxed == Byte.class) return (T)(Byte)jsonData.asByte();
        }catch(RuntimeException ignored){}
        throw new SerializationException("Unable to convert value to required type: " + jsonData + " (" + type.getName() + ")");
    }

    protected @Nullable Enum enumValue(Class type, String string){
        ObjectMap<String, Enum> values = classToEnumConstants.get(type);
        if(values == null){
            Enum[] constants = (Enum[])type.getEnumConstants();
            values = new ObjectMap<>(constants.length);
            for(Enum e : constants) values.put(plainString(e), e);
            classToEnumConstants.put(type, values);
        }
        return values.get(string);
    }

    /**
     * Each field on the <code>to</code> object is set to the value for the field with the same name on the <code>from</code>
     * object. The <code>to</code> object must have at least all the fields of the <code>from</code> object with the same name and
     * type.
     */
    public void copyFields(Object from, Object to){
        copyFields(from, to, false);
    }

    public void copyFields(Object from, Object to, boolean setFinals){
        ObjectMap<String, FieldMetadata> toFields = getFields(from.getClass());
        for(ObjectMap.Entry<String, FieldMetadata> entry : getFields(from.getClass())){
            FieldMetadata toField = toFields.get(entry.key);
            Field fromField = entry.value.field;
            if(Modifier.isFinal(fromField.getModifiers()) && !setFinals) continue;

            if(toField == null) throw new SerializationException("To object is missing field" + entry.key);
            try{
                toField.field.set(to, fromField.get(from));
            }catch(IllegalAccessException ex){
                throw new SerializationException("Error copying field: " + fromField.getName(), ex);
            }
        }
    }

    protected <T> Class<T> resolveClass(String className){
        Class<T> type = getClass(className);
        if(type != null) return type;

        type = (Class<T>)nameToClass.get(className);
        if(type != null) return type;

        try{
            type = (Class<T>)Class.forName(className);
            if(allowNonSerializableClasses || JsonSerializable.class.isAssignableFrom(type) || AllowSerialization.class.isAssignableFrom(type)
                || type == String.class || Reflect.isWrapper(type)
                || className.startsWith("java.util.") && (Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type))
                || className.startsWith("arc.struct.") && inheritType(defaultInheritSerializers, type) != null){
                nameToClass.put(className, type);
                return type;
            }else{
                throw new SerializationException("Class deserialization not allowed: " + type);
            }
        }catch(Throwable ex){
            throw new SerializationException(ex);
        }
    }

    /** @return the name of an enum or a class, else the string of the object. */
    protected String plainString(Object object){
        if(object instanceof Enum) return enumNames ? ((Enum)object).name() : object.toString();
        if(object instanceof Class) return ((Class)object).getName();
        return String.valueOf(object);
    }

    protected String convertToString(Object object, Class knownType){
        if(object != null){
            JsonSerializer serializer = findSerializer(findActualType(object.getClass()));
            if(serializer != null) return serializer.toKey(this, object, findActualType(knownType));
        }
        return plainString(object);
    }

    protected <T> T convertFromString(String value, Class type){
        if(value == null) return null;
        if(type == null || type == String.class || type == CharSequence.class || type == Object.class) return (T)value;
        JsonSerializer serializer = findSerializer(type);
        if(serializer != null) return (T)serializer.fromKey(this, value, type);
        return readValue((Class<T>)type, null, Jval.valueOf(value));
    }

    protected boolean isTypeField(String name){
        return typeName != null && typeName.equals(name);
    }

    /** Creates the default type directly, else the specified type with {@link #newInstance(Class)}. */
    protected <T> T newInstance(Class type, Class<?> defaultType, Prov<T> creator){
        return type == defaultType || type.isInterface() && type.isAssignableFrom(defaultType) ? creator.get() : (T)newInstance(type);
    }

    /** @return the class, or its parent for an anonymous class. */
    protected static Class findActualType(Class type){
        while(type != null && type.isAnonymousClass()) type = type.getSuperclass();
        return type;
    }

    protected static void checkKnownType(Class actualType, Class knownType, Class baseType){
        if(knownType != null && actualType != knownType && actualType != baseType)
            throw new SerializationException("Serialization of a " + baseType.getSimpleName() + " other than the known type is not supported.\n"
            + "Known type: " + knownType + "\nActual type: " + actualType);
    }

    protected Object newInstance(Class type){
        Constructor cached = classToConstructor.get(type);
        if(cached != null){
            try{
                return cached.newInstance();
            }catch(Exception ex){
                throw new SerializationException("Error constructing instance of class: " + type.getName(), ex);
            }
        }

        try{
            Constructor constructor = type.getDeclaredConstructor();
            Object result = constructor.newInstance();
            classToConstructor.put(type, constructor);
            return result;
        }catch(Exception ex){
            try{
                // Try a private constructor.
                Constructor constructor = type.getDeclaredConstructor();
                constructor.setAccessible(true);
                Object result = constructor.newInstance();
                classToConstructor.put(type, constructor);
                return result;
            }catch(SecurityException ignored){
            }catch(IllegalAccessException ignored){
                if(Enum.class.isAssignableFrom(type)){
                    if(type.getEnumConstants() == null) type = type.getSuperclass();
                    return type.getEnumConstants()[0];
                }
                if(type.isArray())
                    throw new SerializationException("Encountered JSON object when expected array of type: " + type.getName(), ex);
                else if(type.isMemberClass() && !Modifier.isStatic(type.getModifiers()))
                    throw new SerializationException("Class cannot be created (non-static member class): " + type.getName(), ex);
                else
                    throw new SerializationException("Class cannot be created (missing no-arg constructor): " + type.getName(), ex);
            }catch(Exception privateConstructorException){
                ex = privateConstructorException;
            }
            throw new SerializationException("Error constructing instance of class: " + type.getName(), ex);
        }
    }

    public interface JsonSerializer<T>{
        void write(Json json, JsonWriter writer, T object, Class knownType, Class elementType, Class keyType);
        T read(Json json, Jval jsonData, Class type, Class elementType, Class keyType);

        default String toKey(Json json, T object, Class knownType){ return json.plainString(object); }
        //TODO: use Json#fromJson instead?
        default T fromKey(Json json, String key, Class type){ return read(json, Jval.valueOf(key), type, null, null); }
    }

    public interface JsonSerializable{
        void write(Json json, JsonWriter writer);
        void read(Json json, Jval jsonData);
    }

    public static class FieldMetadata{
        public final Field field;
        public @Nullable Class elementType;
        public @Nullable Class keyType;

        public FieldMetadata(Field field){
            Class type = field.getType();
            boolean isMap = ObjectMap.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type) || ArrayMap.class.isAssignableFrom(type);
            Type[] types = typeArguments(field);

            this.field = field;
            elementType = typeArgument(types, isMap ? 1 : 0);
            keyType = isMap ? typeArgument(types, 0) : null;
        }
    }

    static Class typeArgument(Type[] types, int index){
        return index < types.length ? rawClass(types[index]) : null;
    }

    static Class rawClass(Type type){
        if(type instanceof Class) return (Class)type;
        if(type instanceof ParameterizedType) return (Class)((ParameterizedType)type).getRawType();
        if(!(type instanceof GenericArrayType)) return null;
        Class component = rawClass(((GenericArrayType)type).getGenericComponentType());
        return component == null ? null : java.lang.reflect.Array.newInstance(component, 0).getClass();
    }

    /** @return the type arguments of the field type, resolved for the built-in struct it inherits if any (e.g. String for a StringMap). */
    static Type[] typeArguments(Field field){
        Class type = field.getType(), struct = inheritType(defaultInheritSerializers, type);
        Type generic = field.getGenericType();
        Type[] arguments = generic instanceof ParameterizedType ? ((ParameterizedType)generic).getActualTypeArguments() : type.getTypeParameters();
        return defaultInheritSerializers.get(struct) instanceof StructSerializer ? typeArguments(type, arguments, struct) : arguments;
    }

    /** @return the type arguments of the parent, resolved from the ones of the type when possible. */
    static Type[] typeArguments(Class type, Type[] arguments, Class parent){
        if(type == parent) return arguments;
        Type[] interfaces = type.getGenericInterfaces();
        for(int i = -1; i < interfaces.length; i++){
            Type direct = i == -1 ? type.getGenericSuperclass() : interfaces[i];
            Class raw = rawClass(direct);
            if(raw == null || !parent.isAssignableFrom(raw)) continue;
            if(!(direct instanceof ParameterizedType)) return typeArguments(raw, raw.getTypeParameters(), parent); // raw parent, so unknown
            Type[] directArguments = ((ParameterizedType)direct).getActualTypeArguments().clone();
            TypeVariable[] variables = type.getTypeParameters();
            for(int j = 0; j < directArguments.length; j++) directArguments[j] = resolve(directArguments[j], variables, arguments);
            return typeArguments(raw, directArguments, parent);
        }
        return arguments;
    }

    static Type resolve(Type type, TypeVariable[] variables, Type[] values){
        if(type instanceof GenericArrayType){
            Class component = rawClass(resolve(((GenericArrayType)type).getGenericComponentType(), variables, values));
            return component == null ? type : java.lang.reflect.Array.newInstance(component, 0).getClass();
        }
        for(int i = 0; i < variables.length; i++){
            if(variables[i] == type && i < values.length) return values[i];
        }
        return type;
    }

    /** How a struct is written. */
    public enum StructLayout{
        /** An object of entries, with the type if needed. */
        map(null),
        /** An array of items, which can't hold the type. */
        array(null),
        /** An object with the type if needed, and the array of items as {@code values}. */
        values("values"),
        /** An array of items, or an object with {@code items} and the type when needed. */
        items("items");

        public final @Nullable String wrapper;

        StructLayout(@Nullable String wrapper){
            this.wrapper = wrapper;
        }
    }

    /** Serializer for a list or a map. */
    public static class StructSerializer<S> implements JsonSerializer<S>{
        /** The type created directly, and assumed when writing without known type. */
        public final Class<?> defaultType;
        public final StructLayout layout;
        /** Types of the elements and of the keys of a struct of primitives, replacing the given ones, or null. */
        public final @Nullable Class fixedElementType, fixedKeyType;
        public final Prov<S> creator;
        public final ItemsWriter<S> writer;
        public final ItemReader<S> reader;

        public StructSerializer(Class<?> defaultType, Prov<S> creator, StructLayout layout, @Nullable Class fixedElementType,
                                @Nullable Class fixedKeyType, ItemsWriter<S> writer, ItemReader<S> reader){
            this.defaultType = defaultType;
            this.creator = creator;
            this.layout = layout;
            this.fixedElementType = fixedElementType;
            this.fixedKeyType = fixedKeyType;
            this.writer = writer;
            this.reader = reader;
        }

        public static <S> StructSerializer<S> list(Class<?> defaultType, Prov<S> creator, StructLayout layout, Cons2<S, Cons> each, Cons2<S, Object> add){
            return list(defaultType, creator, layout, null, each, add);
        }

        public static <S> StructSerializer<S> list(Class<?> defaultType, Prov<S> creator, StructLayout layout, @Nullable Class elementType,
                                                   Cons2<S, Cons> each, Cons2<S, Object> add){
            return new StructSerializer<>(defaultType, creator, layout, elementType, null,
                (j, w, l, e, k) -> each.get(l, item -> j.writeValue(w, item, e, null)),
                (j, l, name, child, e, k) -> add.get(l, j.readValue(e, null, child)));
        }

        public static <S> StructSerializer<S> map(Class<?> defaultType, Prov<S> creator, Cons2<S, Cons2> each, Cons3<S, Object, Object> put){
            return map(defaultType, creator, null, null, each, put);
        }

        public static <S> StructSerializer<S> map(Class<?> defaultType, Prov<S> creator, @Nullable Class keyType, @Nullable Class valueType,
                                                  Cons2<S, Cons2> each, Cons3<S, Object, Object> put){
            return new StructSerializer<>(defaultType, creator, StructLayout.map, valueType, keyType,
                (j, w, m, e, k) -> each.get(m, (key, value) -> j.writeValue(w, j.convertToString(key, k), value, e)),
                (j, m, name, child, e, k) -> put.get(m, j.convertFromString(name, k), j.readValue(e, null, child)));
        }

        /** @return the fixed type of the elements, else the given one. */
        public Class elementType(Class elementType){
            return fixedElementType != null ? fixedElementType : elementType;
        }

        /** @return the fixed type of the keys, else the given one, else the given element type if the type of the elements is fixed. */
        public Class keyType(Class elementType, Class keyType){
            if(fixedKeyType != null) return fixedKeyType;
            return keyType == null && fixedElementType != null ? elementType : keyType;
        }

        /** @return the struct written as JSON, so a struct used as a key of a map can be read back. */
        @Override
        public String toKey(Json json, S object, Class knownType){
            return json.toJson(object, knownType);
        }

        @Override
        public S fromKey(Json json, String key, Class type){
            return json.fromJson((Class<S>)type, key);
        }

        @Override
        public void write(Json json, JsonWriter writer, S object, Class knownType, Class elementType, Class keyType){
            Class actualType = findActualType(object.getClass());
            boolean array = layout != StructLayout.map;
            boolean wrapped = layout == StructLayout.map || layout == StructLayout.values ||
                layout == StructLayout.items && json.isTypeNameSet() && actualType != defaultType && knownType != actualType;

            if(wrapped) json.writeObjectStart(writer, actualType, knownType != null ? knownType : defaultType);
            else if(layout == StructLayout.array) checkKnownType(actualType, knownType, defaultType);
            if(array && wrapped) writer.writeArrayStart(layout.wrapper);
            else if(array) writer.writeArrayStart();
            this.writer.write(json, writer, object, elementType(elementType), keyType(elementType, keyType));
            if(array) writer.writeArrayEnd();
            if(wrapped) json.writeObjectEnd(writer);
        }

        @Override
        public S read(Json json, Jval jsonData, Class type, Class elementType, Class keyType){
            if(jsonData.isNull()) return null;
            S result = json.newInstance(type, defaultType, creator);
            // A wrapped array can also be read bare
            Jval items = layout.wrapper != null && jsonData.isObject() ? jsonData.get(layout.wrapper) : jsonData;
            if(items == null){
                if(layout == StructLayout.values) return result;
                throw new SerializationException("Unable to convert object to struct: " + jsonData + " (" + type.getName() + ")");
            }

            Class elements = elementType(elementType), keys = keyType(elementType, keyType);
            if(items.isObject()){
                for(ObjectMap.Entry<String, Jval> entry : items.asObject()){
                    if(layout != StructLayout.map || !json.isTypeField(entry.key))
                        reader.read(json, result, entry.key, entry.value, elements, keys);
                }
            }else if(items.isArray()){
                for(Jval child : items.asArray())
                    reader.read(json, result, null, child, elements, keys);
            }else{
                throw new SerializationException("Unable to convert value to required type: " + jsonData + " (" + type.getName() + ")");
            }
            return result;
        }

        public interface ItemsWriter<S>{
            void write(Json json, JsonWriter writer, S struct, Class elementType, Class keyType);
        }

        public interface ItemReader<S>{
            /** @param name The key of an entry, or null for an item of an array. */
            void read(Json json, S struct, @Nullable String name, Jval child, Class elementType, Class keyType);
        }
    }

    // Default serializers
    static{
        // Lists
        putInheritSerializer(defaultInheritSerializers, Seq.class,
            StructSerializer.list(Seq.class, Seq::new, StructLayout.array, Seq::each, Seq::add));
        putInheritSerializer(defaultInheritSerializers, Queue.class,
            StructSerializer.list(Queue.class, Queue::new, StructLayout.array, Queue::each, Queue::addLast));
        putInheritSerializer(defaultInheritSerializers, IntSeq.class,
            StructSerializer.list(IntSeq.class, IntSeq::new, StructLayout.array, Integer.class, (s, c) -> s.each(c::get), (s, v) -> s.add((Integer)v)));
        putInheritSerializer(defaultInheritSerializers, ObjectSet.class,
            StructSerializer.list(ObjectSet.class, ObjectSet::new, StructLayout.values, ObjectSet::each, ObjectSet::add));
        putInheritSerializer(defaultInheritSerializers, IntSet.class,
            StructSerializer.list(IntSet.class, IntSet::new, StructLayout.values, Integer.class, (s, c) -> s.each(c::get), (s, v) -> s.add((Integer)v)));
        putInheritSerializer(defaultInheritSerializers, Collection.class,
            StructSerializer.<Collection>list(ArrayList.class, ArrayList::new, StructLayout.items, Structs::each, Collection::add));

        // Maps
        putInheritSerializer(defaultInheritSerializers, ObjectMap.class,
            StructSerializer.map(ObjectMap.class, ObjectMap::new, ObjectMap::each, ObjectMap::put));
        putInheritSerializer(defaultInheritSerializers, ArrayMap.class,
            StructSerializer.map(ArrayMap.class, ArrayMap::new, ArrayMap::each, ArrayMap::put));
        putInheritSerializer(defaultInheritSerializers, Map.class,
            StructSerializer.<Map>map(HashMap.class, HashMap::new, (m, c) -> Structs.each(((Map<?, ?>)m).entrySet(), e -> c.get(e.getKey(), e.getValue())), Map::put));
        putInheritSerializer(defaultInheritSerializers, IntMap.class,
            StructSerializer.map(IntMap.class, IntMap::new, Integer.class, null, IntMap::each, (m, k, v) -> m.put((Integer)k, v)));
        putInheritSerializer(defaultInheritSerializers, ObjectIntMap.class,
            StructSerializer.map(ObjectIntMap.class, ObjectIntMap::new, null, Integer.class, ObjectIntMap::each, (m, k, v) -> m.put(k, (Integer)v)));
        putInheritSerializer(defaultInheritSerializers, ObjectFloatMap.class,
            StructSerializer.map(ObjectFloatMap.class, ObjectFloatMap::new, null, Float.class, ObjectFloatMap::each, (m, k, v) -> m.put(k, (Float)v)));

        // Enums
        putInheritSerializer(defaultInheritSerializers, Enum.class, new JsonSerializer<Enum>(){
            @Override
            public void write(Json json, JsonWriter writer, Enum object, Class knownType, Class elementType, Class keyType){
                Class actualType = findActualType(object.getClass());
                if(json.isTypeNameSet() && (knownType == null || knownType != actualType)){
                    // Ensures that enums with specific implementations serialize correctly.
                    if(actualType.getEnumConstants() == null) actualType = actualType.getSuperclass();
                    json.writeObjectStart(writer, actualType, null);
                    writer.name("value");
                    writer.value(json.plainString(object));
                    json.writeObjectEnd(writer);
                }else{
                    writer.value(json.plainString(object));
                }
            }

            @Override
            public Enum read(Json json, Jval jsonData, Class type, Class elementType, Class keyType){
                if(jsonData.isNull()) return null;
                if(jsonData.isObject()) jsonData = jsonData.get("value");
                if(jsonData == null || jsonData.isNull()) return null;
                Class enumType = type.getEnumConstants() == null ? type.getSuperclass() : type;
                Enum found = json.enumValue(enumType, jsonData.asString());
                if(found != null) return found;
                throw new SerializationException("Unable to convert value to required type: " + jsonData + " (" + type.getName() + ")");
            }
        });
    }
}