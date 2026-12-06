package pl.tboty.bot;

import java.util.ArrayDeque;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Jednowątkowy "worker" bota (jak ScheduledExecutorService w modzie), ale bez własnego wątku:
 * zadania jednego bota wykonują się po kolei na wspólnej puli. Dzięki temu 500 botów
 * nie potrzebuje 1000 wątków.
 */
public final class Worker implements Executor {
    public static final ExecutorService POOL = Executors.newFixedThreadPool(
            Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors())), factory("TBoty-pool"));
    public static final ScheduledExecutorService TIMER = Executors.newScheduledThreadPool(1, factory("TBoty-timer"));
    /** Do operacji blokujących (DNS, pobieranie paczek zasobów). */
    public static final ExecutorService IO = Executors.newCachedThreadPool(factory("TBoty-io"));

    private final ArrayDeque<Runnable> queue = new ArrayDeque<>();
    private boolean running;
    private volatile boolean shutdown;

    public static ThreadFactory factory(String name) {
        AtomicInteger n = new AtomicInteger();
        return r -> {
            Thread t = new Thread(null, r, name + "-" + n.incrementAndGet(), 512 * 1024);
            t.setDaemon(true);
            return t;
        };
    }

    @Override
    public void execute(Runnable r) {
        if (this.shutdown) {
            return;
        }
        synchronized (this.queue) {
            this.queue.add(r);
            if (this.running) {
                return;
            }
            this.running = true;
        }
        POOL.execute(this::drain);
    }

    private void drain() {
        int done = 0;
        while (true) {
            Runnable r;
            synchronized (this.queue) {
                r = this.queue.poll();
                if (r == null || this.shutdown) {
                    this.running = false;
                    if (this.shutdown) {
                        this.queue.clear();
                    }
                    return;
                }
            }
            try {
                r.run();
            } catch (Throwable t) {
                t.printStackTrace();
            }
            if (++done >= 64) {
                // oddaj wątek innym botom
                synchronized (this.queue) {
                    if (this.queue.isEmpty()) {
                        this.running = false;
                        return;
                    }
                }
                POOL.execute(this::drain);
                return;
            }
        }
    }

    public ScheduledFuture<?> schedule(Runnable r, long delay, TimeUnit unit) {
        return TIMER.schedule(() -> this.execute(r), delay, unit);
    }

    public int pending() {
        synchronized (this.queue) {
            return this.queue.size();
        }
    }

    public void shutdown() {
        this.shutdown = true;
    }
}
