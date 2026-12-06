package com.github.postyizhan.betterquesting.platform.fml;

import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;

/** Releases request producers together and gives the server thread all pending requests in arrival order. */
final class ConcurrentEvidenceRequests {
    static final int ROUNDS = 20;
    private static final int TIMEOUT_SECONDS = 10;

    private ConcurrentEvidenceRequests() {}

    static <T> List<T> arriveTogether(int callers, IntFunction<T> request)
        throws InterruptedException, ExecutionException, TimeoutException {
        var start = new CyclicBarrier(callers);
        var workers = Executors.newFixedThreadPool(callers, work -> {
            var thread = new Thread(work, "concurrency-evidence-request");
            thread.setDaemon(true);
            return thread;
        });
        var pending = new ExecutorCompletionService<T>(workers);
        try {
            for (int index = 0; index < callers; index++) {
                int caller = index;
                pending.submit(() -> {
                    start.await(TIMEOUT_SECONDS, SECONDS);
                    return request.apply(caller);
                });
            }
            var requests = new ArrayList<T>(callers);
            for (int index = 0; index < callers; index++) {
                var arrived = pending.poll(TIMEOUT_SECONDS, SECONDS);
                if (arrived == null) throw new TimeoutException("a concurrent request did not arrive");
                requests.add(arrived.get());
            }
            return requests;
        } finally {
            workers.shutdownNow();
        }
    }
}
