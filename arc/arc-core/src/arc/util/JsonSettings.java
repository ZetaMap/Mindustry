/**
 * This file is part of MoreCommands. The plugin that adds a bunch of commands to your server.
 * Copyright (c) 2025  ZetaMap
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package arc.util;

import arc.files.*;
import arc.func.*;
import arc.struct.*;
import arc.util.serialization.*;
import arc.util.serialization.Jval.*;

import java.io.IOException;
import java.io.RandomAccessFile;

/** Simple re-implementation of {@link arc.Settings}, storing the values as plain or binary JSON. */
public class JsonSettings implements Autosaver.Saveable{
    protected final ObjectMap<String, Jval> defaults = new ObjectMap<>();
    /** Ordered, so a file written by hand keeps its order when saved. The new keys are added at the end. */
    protected final OrderedMap<String, Jval> values = new OrderedMap<>();
    protected final Fi file, backupFile;
    protected final boolean plainJson;
    protected final Json json = new Json();
    protected @Nullable Cons<Throwable> errorHandler;
    protected boolean loaded, modified, autosaved, backuped, compressed;

    public JsonSettings(Fi file){
        this(file, true, true, false, false);
    }

    /** Enables backups implicitly. */
    public JsonSettings(Fi file, Fi backupFile){
        this(file, backupFile, true, true, true, false);
    }

    public JsonSettings(Fi file, boolean autosave){
        this(file, true, autosave, false, false);
    }

    /** Enables backups implicitly. */
    public JsonSettings(Fi file, Fi backupFile, boolean autosave){
        this(file, backupFile, true, autosave, true, false);
    }

    /** Prefer compression when using binary json. */
    public JsonSettings(Fi file, boolean plainJson, boolean autosave){
        this(file, plainJson, autosave, false, !plainJson);
    }

    /** Enables backups implicitly. Prefer compression when using binary json. */
    public JsonSettings(Fi file, Fi backupFile, boolean plainJson, boolean autosave){
        this(file, backupFile, plainJson, autosave, true, !plainJson);
    }

    /** Prefer compression when using binary json. */
    public JsonSettings(Fi file, boolean plainJson, boolean autosave, boolean backuped){
        this(file, plainJson, autosave, backuped, !plainJson);
    }

    public JsonSettings(Fi file, boolean plainJson, boolean autosave, boolean backuped, boolean compressed){
        this(file, null, plainJson, autosave, backuped, compressed);
    }

    /**
     * @param file the file to write and read.
     * @param backupFile the backup file to use in case of corruption, or null for one next to the file.
     * @param plainJson whether the values are stored as plain or binary json.
     * @param autosave whether the values are saved regularly by the {@link Autosaver}.
     * @param compressed whether the file is compressed, or for plain json, not formatted.
     */
    public JsonSettings(Fi file, @Nullable Fi backupFile, boolean plainJson, boolean autosave, boolean backuped, boolean compressed){
        this.file = file;
        this.backupFile = backupFile != null ? backupFile : withSuffix(file, "_backup");
        this.plainJson = plainJson;
        this.backuped = backuped;
        this.compressed = compressed;
        setAutosaved(autosave);
    }

    public Json getJson(){
        return json;
    }

    public <T> void addSerializer(Class<T> type, Json.JsonSerializer<T> serializer){
        json.setSerializer(type, serializer);
    }

    public boolean isPlainJson(){
        return plainJson;
    }

    public void setAutosaved(boolean autosave){
        if(autosave == autosaved) return;
        autosaved = autosave;
        // The file should be the last thing saved
        if(autosaved) Autosaver.add(this, Priority.low);
        else Autosaver.remove(this);
    }

    public boolean isAutosaved(){
        return autosaved;
    }

    public void setBackuped(boolean backuped){
        this.backuped = backuped;
    }

    public boolean isBackuped(){
        return backuped;
    }

    public void setCompressed(boolean compressed){
        this.compressed = compressed;
    }

    public boolean isCompressed(){
        return compressed;
    }

    /**
     * Sets the error handler function, called when {@link #save()} or {@link #load()} fails.
     * Without handler, the errors are thrown.
     */
    public void setErrorHandler(@Nullable Cons<Throwable> handler){
        errorHandler = handler;
    }

    @Override
    public boolean modified(){
        return modified;
    }

    public boolean loaded(){
        return loaded;
    }

    /** Loads all the values, from the backup if the file is corrupted. */
    public synchronized void load(){
        // A save was interrupted after the old file was removed, but the temporary file is complete
        Fi temp = tempFile(file());
        if(!exists() && temp.exists()) temp.moveTo(file());

        RuntimeException error = null;
        if(exists()){
            try{
                loadValues(file());
                // The values have been loaded successfully, so the file is a valid backup
                if(backuped) file().copyTo(backupFile());
                modified = false;
                loaded = true;
                return;
            }catch(RuntimeException e){
                error = e;
            }
        }

        if(backuped && backupExists()){
            if(error != null) Log.err("Failed to load settings file, attempting to load backup: @", error.toString());
            try{
                loadValues(backupFile());
                // Renames the original, so the user can know what happened, and copy back the file
                if(exists()) moveCorrupted(file());
                backupFile().copyTo(file());
                Log.info("Loaded backup settings file successfully!");
            }catch(RuntimeException e){
                loadFailed("Failed to load backup settings file", e);
            }
            modified = false;
        }else if(error != null){
            loadFailed("Failed to load settings file", error);
        }

        // Even if loading failed
        loaded = true;
    }

    private void loadFailed(String message, RuntimeException error){
        // The next save would overwrite the corrupted file, so keep it for the user
        if(errorHandler != null && exists()) moveCorrupted(file());
        handleError(message, error);
    }

    protected void handleError(String message, RuntimeException error){
        Log.err(message, error);
        if(errorHandler == null) throw error;
        errorHandler.get(error);
    }

    /** Saves the values if they were modified. */
    @Override
    public synchronized void save(){
        if(modified()) forceSave();
    }

    @Override
    public synchronized void forceSave(){
        if(!loaded) return;
        try{
            saveValues(file());
        }catch(RuntimeException e){
            handleError("Error writing settings", e);
        }
        modified = false;
    }

    public synchronized void loadValues(Fi file){
        try{
            Jval content = plainJson ? Jval.read(file) : UBJson.read(file);
            if(!content.isObject()) throw new SerializationException("The settings must be a JSON object.");
            for(ObjectMap.Entry<String, Jval> entry : content.asObject()) values.put(entry.key, entry.value);
        }catch(Throwable e){
            throw new RuntimeException("Error reading file: " + file, e);
        }
    }

    public synchronized void saveValues(Fi file){
        // Written to a temporary file first, so a failure can't corrupt the existing one
        Fi temp = tempFile(file);
        boolean written = false;
        try{
            JsonMap root = Jval.newObject();
            for(ObjectMap.Entry<String, Jval> entry : values) root.putAdd(entry.key, entry.value);

            if(plainJson) root.writeTo(temp, compressed ? Jformat.json : Jformat.jsonFormatted);
            else UBJson.write(root, temp, compressed);

            // Force sync data to the disk before replacing the file
            try(RandomAccessFile access = new RandomAccessFile(temp.file(), "rw")){
                access.getFD().sync();
            }
            written = true;
            // A rename can't replace a file on Windows, the copy fallback isn't atomic
            file.delete();
            temp.moveTo(file);
        }catch(Throwable e){
            // Once complete and without the file, the temporary one is the only copy of the values
            if(temp.exists() && (!written || file.exists())) temp.delete();
            throw new RuntimeException("Error writing file: " + file, e);
        }
    }

    protected Fi tempFile(Fi file){
        return file.sibling(file.name() + ".tmp");
    }

    /** Renames the file, so the user knows the file causing issues, and the backup can be loaded next time. */
    protected void moveCorrupted(Fi file){
        file.moveTo(withSuffix(file, "_corrupted-" + Time.millis()));
    }

    protected Fi withSuffix(Fi file, String suffix){
        String extension = file.extension();
        return file.sibling(file.nameWithoutExtension() + suffix + (extension.isEmpty() ? "" : "." + extension));
    }

    /** @return whether the file exists. */
    public boolean exists(){
        return file().exists();
    }

    /** @return whether the backup file exists. */
    public boolean backupExists(){
        return backupFile().exists();
    }

    @Override
    public String name(){
        return "'" + file().path() + "'";
    }

    /** @return the file used for writing settings to. */
    public Fi file(){
        return file;
    }

    /** @return the file used for recovering settings. */
    public Fi backupFile(){
        return backupFile;
    }

    /** Clears all the values. */
    public synchronized void clear(){
        values.clear();
        modified = true;
    }

    public synchronized Iterable<String> keys(){
        return values.keys();
    }

    public synchronized int size(){
        return values.size;
    }

    public synchronized boolean has(String name){
        return values.containsKey(name);
    }

    public synchronized void remove(String name){
        values.remove(name);
        modified = true;
    }

    /** Sets up a list of default values. Format: name1, default1, name2, default2, etc. */
    public synchronized void defaults(Object... objects){
        for(int i = 0; i < objects.length; i += 2) setDefault((String)objects[i], objects[i + 1]);
    }

    public synchronized void setDefault(String name, Object value){
        defaults.put(name, toJval(value, null, null));
    }

    public synchronized @Nullable Jval getDefault(String name){
        return defaults.get(name);
    }

    public synchronized void putAll(ObjectMap<String, Object> map){
        map.each(this::put);
    }

    public void put(String name, Object value){
        put(name, null, null, value);
    }

    public <E> void put(String name, Class<E> elementType, Object value){
        put(name, elementType, null, value);
    }

    public synchronized <K, E> void put(String name, Class<E> elementType, Class<K> keyType, Object value){
        values.put(name, toJval(value, elementType, keyType));
        modified = true;
    }

    protected Jval toJval(@Nullable Object value, @Nullable Class<?> elementType, @Nullable Class<?> keyType){
        // Fast path for primitives, strings, null and Jval
        return value == null || value instanceof Jval || Reflect.isValueType(value.getClass())
            ? Jval.valueOf(value) : json.toJval(value, value.getClass(), elementType, keyType);
    }

    public <T> T get(String name, Class<T> type, Prov<T> def){
        return get(name, type, null, null, def);
    }

    public <T, E> T get(String name, Class<T> type, Class<E> elementType, Prov<T> def){
        return get(name, type, elementType, null, def);
    }

    public <T, K, E> T get(String name, Class<T> type, Class<E> elementType, Class<K> keyType, Prov<T> def){
        return has(name) ? get(name, type, elementType, keyType) : def.get();
    }

    /** Does not check for key existency. */
    public synchronized <T> T get(String name, Class<T> type){
        return get(name, type, null, (Class<Object>)null);
    }

    /** Does not check for key existency. */
    @SuppressWarnings("unchecked")
    public synchronized <T, K, E> T get(String name, Class<T> type, Class<E> elementType, Class<K> keyType){
        Jval value = values.get(name);
        if(value == null) return null;
        // Jval structs are also a Seq or an ArrayMap
        if(type != null && Jval.class.isAssignableFrom(type) && type.isInstance(value)) return (T)value;
        return json.readValue(type, elementType, keyType, value);
    }

    public <T> T getOrPut(String name, Class<T> type, Prov<T> def){
        return getOrPut(name, type, null, null, def);
    }

    public <T, E> T getOrPut(String name, Class<T> type, Class<E> elementType, Prov<T> def){
        return getOrPut(name, type, elementType, null, def);
    }

    /** Puts and returns {@code def} if the key is not found. */
    public synchronized <T, K, E> T getOrPut(String name, Class<T> type, Class<E> elementType, Class<K> keyType, Prov<T> def){
        return has(name) ? get(name, type, elementType, keyType) : putDefault(name, elementType, keyType, def.get());
    }

    /** Puts and returns {@code def} if the key is not found. */
    public synchronized <T> T getOrPut(String name, Class<T> type, T def){
        return has(name) ? get(name, type) : putDefault(name, def);
    }

    protected synchronized @Nullable Jval value(String name){
        Jval value = values.get(name);
        return value == null || value.isNull() ? null : value;
    }

    protected synchronized Jval valueOr(String name, Jval fallback){
        Jval value = value(name);
        if(value == null) value = defaults.get(name);
        return value == null || value.isNull() ? fallback : value;
    }

    protected synchronized Jval putIfMissing(String name, Jval def){
        Jval value = value(name);
        if(value != null) return value;
        values.put(name, def);
        modified = true;
        return def;
    }

    protected <T> T putDefault(String name, T def){
        return putDefault(name, null, null, def);
    }

    protected <T> T putDefault(String name, @Nullable Class<?> elementType, @Nullable Class<?> keyType, T def){
        put(name, elementType, keyType, def);
        return def;
    }

    public float getFloat(String name, float def){
        Jval value = value(name);
        return (value != null ? value : putIfMissing(name, Jval.valueOf(def))).asFloat();
    }

    public double getDouble(String name, double def){
        Jval value = value(name);
        return (value != null ? value : putIfMissing(name, Jval.valueOf(def))).asDouble();
    }

    public int getInt(String name, int def){
        Jval value = value(name);
        return (value != null ? value : putIfMissing(name, Jval.valueOf(def))).asInt();
    }

    public long getLong(String name, long def){
        Jval value = value(name);
        return (value != null ? value : putIfMissing(name, Jval.valueOf(def))).asLong();
    }

    public boolean getBool(String name, boolean def){
        Jval value = value(name);
        return (value != null ? value : putIfMissing(name, Jval.valueOf(def))).asBool();
    }

    public String getString(String name, String def){
        Jval value = value(name);
        return (value != null ? value : putIfMissing(name, Jval.valueOf(def))).asString();
    }

    public float getFloat(String name){
        return valueOr(name, Jval.ZERO).asFloat();
    }

    public double getDouble(String name){
        return valueOr(name, Jval.ZERO).asDouble();
    }

    public int getInt(String name){
        return valueOr(name, Jval.ZERO).asInt();
    }

    public long getLong(String name){
        return valueOr(name, Jval.ZERO).asLong();
    }

    public boolean getBool(String name){
        return valueOr(name, Jval.FALSE).asBool();
    }

    /** Runs the specified code once, and never again. */
    public void getBoolOnce(String name, Runnable run){
        if(!getBool(name)){
            run.run();
            put(name, true);
        }
    }

    /** Returns {@code true} once, and never again. */
    public synchronized boolean getBoolOnce(String name){
        boolean value = getBool(name);
        if(!value) put(name, true);
        return !value;
    }

    /** Toggles a boolean value. */
    public synchronized boolean toggle(String name){
        boolean value = getBool(name);
        put(name, !value);
        return value;
    }

    /** @return null if not found. */
    public String getString(String name){
        return valueOr(name, Jval.NULL).asString();
    }
}
