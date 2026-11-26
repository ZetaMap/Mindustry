package arc.util;

import java.util.concurrent.atomic.*;

/** A thread-safe queue of tasks, run by one thread at a time. Allocation is only done when growing. */
public class TaskQueue{
    private Runnable[] tasks = new Runnable[16];
    private int head, size, batch;
    private final AtomicBoolean running = new AtomicBoolean();

    /** Runs the tasks posted before this call. Does nothing if another thread is running them. */
    public void run(){
        if(!running.compareAndSet(false, true)) return;
        try{
            synchronized(this){
                batch = size;
            }
            Runnable task;
            while((task = poll()) != null) task.run();
        }finally{
            running.set(false);
        }
    }

    public synchronized int size(){
        return size;
    }

    /** Removes the tasks posted before this call, including the ones of a run in progress. */
    public synchronized void clear(){
        for(int i = 0; i < size; i++) tasks[(head + i) & (tasks.length - 1)] = null;
        head = size = batch = 0;
    }

    public synchronized void post(Runnable task){
        if(task == null) throw new IllegalArgumentException("task cannot be null.");
        if(size == tasks.length) grow();
        tasks[(head + size) & (tasks.length - 1)] = task;
        size++;
    }

    private synchronized Runnable poll(){
        if(batch == 0) return null;
        Runnable task = tasks[head];
        tasks[head] = null;
        head = (head + 1) & (tasks.length - 1);
        size--;
        batch--;
        return task;
    }

    private void grow(){
        Runnable[] grown = new Runnable[tasks.length << 1];
        System.arraycopy(tasks, head, grown, 0, tasks.length - head);
        System.arraycopy(tasks, 0, grown, tasks.length - head, head);
        tasks = grown;
        head = 0;
    }
}
