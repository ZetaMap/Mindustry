package mindustry.mod;

import arc.files.*;
import arc.util.*;
import mindustry.*;
import mindustry.graphics.*;

public abstract class Mod{

    /** @return the folder where configuration files for this mod should go.*/
    public Fi getConfigFolder(){
        return Vars.mods.getModCache(this).getConfigFolder();
    }

    /** @return the settings of this mod, saved automatically in the file 'mods/[mod-name]/config.json'. */
    public JsonSettings getConfig(){
        return Vars.mods.getModCache(this).getConfig();
    }

    /** @return the settings of this mod, saved automatically in the file 'mods/[mod-name]/[name].json'. */
    public static JsonSettings getConfig(String name){
        return Vars.mods.getModCache(Vars.mods.findCallingMod()).getConfig(name);
    }

    /** @return the main logger for the mod/plugin. Searches are expensives so please cache the result. */
    public static Logger getLogger(){
        return Vars.mods.getModCache(Vars.mods.findCallingMod()).getLogger();
    }

    /** @return a logger with the specified topics for the mod/plugin. Searches are expensives so please cache the result. */
    public static Logger getLogger(Class<?>... topics){
        return Vars.mods.getModCache(Vars.mods.findCallingMod()).getLogger(topics);
    }

    /** @return a logger with the specified topics for the mod/plugin. Searches are expensives so please cache the result. */
    public static Logger getLogger(String... topics){
        return Vars.mods.getModCache(Vars.mods.findCallingMod()).getLogger(topics);
    }

    /** Called after all plugins have been created and commands have been registered.*/
    public void init(){

    }

    /** Called on clientside mods. Load content here. */
    public void loadContent(){

    }

    /** Called during sprite packing to allow adding custom textures */
    public void packSprites(PackContext packer){

    }

    /** Register any commands to be used on the server side, e.g. from the console. */
    public void registerServerCommands(CommandHandler handler){

    }

    /** Register any commands to be used on the client side, e.g. sent from an in-game player. */
    public void registerClientCommands(CommandHandler handler){

    }
}
