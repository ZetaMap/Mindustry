package arc.util;

import arc.func.Cons2;


/**
 * Save periodically the registered {@link Saveable}s and when the application exit.
 * Run by the {@link arc.Application}, so nothing to start.
 */
public class Autosaver{
    /** Called when a save fail. */
    public static Cons2<Saveable, Throwable> errorHandler;
    /** Seconds between two saves. */
    public static float interval = 1f;
    /** The saved things of each priority. */
    private static final Saveable[][] saves = new Saveable[Priority.all.length][0];
    private static float lastInterval = interval;
    private static Timekeeper rate = Timekeeper.ofSeconds(interval);

    /** Saves the modified things every {@link #interval} seconds. Called each frame by {@link arc.Application#defaultUpdate()}. */
    public static void update(){
        if(interval != lastInterval) rate = Timekeeper.ofSeconds(lastInterval = interval);
        if(rate.poll()) save();
    }

    public static void add(Saveable saveable){
        add(saveable, Priority.normal);
    }

    /** Will remove duplicates. */
    public static synchronized void add(Saveable saveable, Priority priority){
        remove(saveable);
        saves[priority.ordinal()] = Structs.add(saves[priority.ordinal()], saveable);
    }

    public static synchronized void remove(Saveable saveable){
        for(int i = 0; i < saves.length; i++){
            Saveable[] group = saves[i], next = Structs.remove(group, saveable);
            if(next != group){
                saves[i] = next;
                break;
            }
        }
    }

    public static synchronized void clear(){
        Structs.each(Autosaver::clear, Priority.all);
    }

    public static synchronized void clear(Priority priority){
        saves[priority.ordinal()] = new Saveable[0];
    }

    public static boolean has(Saveable saveable){
        return Structs.contains(Priority.all, p -> has(saveable, p));
    }

    public static boolean has(Saveable saveable, Priority priority){
        return Structs.contains(saves[priority.ordinal()], saveable);
    }

    public static Priority priorityOf(Saveable saveable){
        return Structs.find(Priority.all, p -> has(saveable, p));
    }

    public static boolean saveNeeded(){
        return Structs.contains(saves, g -> Structs.contains(g, Saveable::modified));
    }

    /** Save all registered things now, only if modified. */
    public static boolean save(){
        boolean needed = saveNeeded();
        if(needed) saveAll(false);
        return needed;
    }

    /** Save all registered things now, even not modified. */
    public static void forceSave(){
        saveAll(true);
    }

    private static void saveAll(boolean force){
        Structs.each(g -> Structs.each(s -> force || s.modified(), s -> {
            try{
                if(force) s.forceSave();
                else s.save();
            }catch(Throwable t){
                Log.err("Failed to save " + s.name(), t);
                if(errorHandler != null) errorHandler.get(s, t);
            }
        }, g), saves);
    }


    /** Defines a things that can be saved by the {@link Autosaver}. */
    public interface Saveable{
        /** Used for logging. */
        String name();
        boolean modified();
        void save();
        default void forceSave(){ save(); }
    }
}
