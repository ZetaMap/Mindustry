package arc.util;

/** Keeps track of a time interval. */
public class Timekeeper{
    private final long intervalMs;
    private long lastTime;

    Timekeeper(long ms){
        intervalMs = ms;
        zero();
    }

    public static Timekeeper ofMillis(long ms){
        return new Timekeeper(ms);
    }

    public static Timekeeper ofTicks(float ticks){
        return ofSeconds(ticks / Time.toSeconds);
    }

    public static Timekeeper ofSeconds(float seconds){
        return new Timekeeper((long)(seconds * Time.millisPerSecond));
    }

    /** @return true if the interval has passed since the last reset(); resets the timer if true */
    public boolean poll(){
        boolean result = exceeded();
        if(result) reset();
        return result;
    }

    public long interval(){
        return intervalMs;
    }

    /**
     * @return true if the interval has passed since the last reset().
     * @deprecated use {@link #exceeded()} instead.
     */
    @Deprecated
    public boolean get(){
        return exceeded();
    }

    /** @return true if the interval has passed since the last reset(). */
    public boolean exceeded(){
        return elapsed() > intervalMs;
    }

    /** @return the milliseconds passed since the last reset(). */
    public long elapsed(){
        return Time.millisSinceNanos(lastTime);
    }

    /** @return the milliseconds left before the interval has passed. */
    public long remaining(){
        return Math.max(intervalMs - elapsed(), 0);
    }

    /** @return the time of the last reset(), in milliseconds of the system timer. */
    public long last(){
        return Time.nanosToMillis(lastTime);
    }

    /** Resets the timer; the interval will need to pass until exceeded() returns true again. */
    public void reset(){
        lastTime = Time.nanos();
    }

    /** Makes the interval passed, like it was never reset. */
    public void zero(){
        lastTime = Time.nanos() - Time.millisToNanos(intervalMs + 1);
    }
}
