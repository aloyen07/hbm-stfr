package fun.aloyenz.stfr.ai.workspace;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongFunction;

import fun.aloyenz.stfr.reactor.simulation.ReactorEnvironment;

/** Static partitions preserve row order and give each environment exactly one writer. */
final class SimulationPool implements AutoCloseable {

    final ReactorEnvironment[] rows;
    private final ExecutorService executor;
    private final int workers;
    private final LongFunction<ReactorEnvironment> factory;
    private final long[] episodes;

    SimulationPool(int count, int workers, LongFunction<ReactorEnvironment> factory) {
        this.workers = Math.min(count, workers);
        this.factory = factory;
        rows = new ReactorEnvironment[count];
        episodes = new long[count];
        for (int i = 0; i < count; i++)
            reset(i);
        executor = Executors.newFixedThreadPool(this.workers);
    }

    void reset(int i) {
        rows[i] = factory.apply(i + rows.length * episodes[i]++);
    }

    double[][][][] forecast(int[][][] targets, boolean detailed) throws Exception {
        var result = new double[rows.length][][][];
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int w = 0; w < workers; w++) {
            int start = w;
            tasks.add(() -> {
                for (int i = start; i < rows.length; i += workers)
                    result[i] = rows[i].forecast(targets[i], detailed);
                return null;
            });
        }
        for (var future : executor.invokeAll(tasks))
            future.get();
        return result;
    }

    long advance(int steps, boolean repeat) throws Exception {
        List<Callable<Long>> tasks = new ArrayList<>(workers);
        for (int w = 0; w < workers; w++) {
            int start = w;
            tasks.add(() -> {
                long total = 0;
                for (int i = start; i < rows.length; i += workers) {
                    int left = steps;
                    while (left > 0) {
                        if (rows[i].done()) {
                            if (!repeat)
                                break;
                            reset(i);
                        }
                        long before = rows[i].ticks();
                        rows[i].step(left);
                        long executed = rows[i].ticks() - before;
                        total += executed;
                        left -= (int) executed;
                    }
                }
                return total;
            });
        }
        long total = 0;
        for (var result : executor.invokeAll(tasks))
            total += result.get();
        return total;
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
