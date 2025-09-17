package allseeingeye;

import java.util.concurrent.TimeUnit;

public class BasicFuture<V> implements java.util.concurrent.Future<V>
{
    private boolean done;
    private V data;

    public boolean cancel(boolean mayInterruptIfRunning)
    {
        return false;
    }

    public boolean isCancelled()
    {
        return false;
    }

    public synchronized boolean isDone()
    {
        return done;
    }

    public synchronized V get()
        throws java.lang.InterruptedException
    {
        while(!isDone())
        {
            this.wait();
        }
        return data;
    }

    public synchronized V get(long timeout, TimeUnit unit)
        throws java.lang.InterruptedException, java.util.concurrent.TimeoutException
    {
        if (!isDone())
        {
            unit.timedWait(this, timeout);
        }
        if (!isDone())
        {
            throw new java.util.concurrent.TimeoutException();
        }

        return data;
    }

    public synchronized void complete(V data)
    {
        done = true;
        this.data = data;
        this.notifyAll();
    }




}
