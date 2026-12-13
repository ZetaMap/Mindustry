package mindustry.core;

import arc.*;
import arc.assets.*;
import arc.assets.loaders.*;
import arc.assets.loaders.MusicLoader.*;
import arc.assets.loaders.SoundLoader.*;
import arc.audio.*;
import arc.files.*;
import arc.func.*;
import arc.struct.*;
import arc.util.*;
import mindustry.*;
import mindustry.gen.*;

/** Handles files in a modded context. */
public class FileTree implements FileHandleResolver{
    private ObjectMap<String, Fi> files = new ObjectMap<>();
    private ObjectMap<String, Sound> loadedSounds = new ObjectMap<>();
    private ObjectMap<String, Music> loadedMusic = new ObjectMap<>();

    public void addFile(String path, Fi f){
        files.put(path.replace('\\', '/'), f);
    }

    /** Gets an asset file.*/
    public Fi get(String path){
        return get(path, false);
    }

    /** Gets an asset file.*/
    public Fi get(String path, boolean safe){
        Fi file = files.get(path);
        if(file == null) file = files.get("/" + path);
        if(file != null) return file;
        //headless
        return Core.files == null && !safe ? Fi.get(path) : Core.files.internal(path);
    }

    /** Clears all mod files.*/
    public void clear(){
        files.clear();
    }

    @Override
    public Fi resolve(String fileName){
        return get(fileName);
    }

    /**
     * Loads a sound by name from the sounds/ folder. OGG and MP3 are supported; the extension is automatically added to the end of the file name.
     * Results are cached; consecutive calls to this method with the same name will return the same sound instance.
     * */
    public Sound loadSound(String soundName){
        if(Vars.headless) return Sounds.none;

        return loadAudio(loadedSounds, "sounds/", soundName, Sound.class, Sound::new, SoundParameter::new);
    }

    /**
     * Loads a music file by name from the music/ folder. OGG and MP3 are supported; the extension is automatically added to the end of the file name.
     * Results are cached; consecutive calls to this method with the same name will return the same music instance.
     * */
    public Music loadMusic(String musicName){
        if(Vars.headless) return new Music();

        return loadAudio(loadedMusic, "music/", musicName, Music.class, Music::new, MusicParameter::new);
    }

    private <T> T loadAudio(ObjectMap<String, T> cache, String folder, String fileName, Class<T> type, Prov<T> create, Func<T, AssetLoaderParameters<T>> parameter){
        return cache.get(fileName, () -> {
            T audio = create.get();
            String path = getAudioPath(folder + fileName);

            if(path != null){
                Core.assets.load(path, type, parameter.get(audio)).errored = Throwable::printStackTrace;
            }

            return audio;
        });
    }

    public static @Nullable String getAudioPath(String name){
        if(Vars.tree.get(name + ".ogg").exists()) return name + ".ogg";
        if(Vars.tree.get(name + ".mp3").exists()) return name + ".mp3";

        Log.warn("Audio file not found: @ (.mp3 or .ogg)", name);
        return null;
    }
}
