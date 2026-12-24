package com.selassies.apitests.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

// Does the same thing many times at the same moment, as on a busy night.
public final class Together {

    // How often a test should repeat its rush. The moment in which a careless API double-books is so
    // short that a single rush usually misses it. Set RACE_ROUNDS to change it.
    public static final int ROUNDS = rounds();

    private Together() { }

    // Everyone waits at the barrier until all are ready. Sent one by one, the requests would never
    // overlap, and an API that double-books under pressure would still pass.
    //
    // If one fails, the rest are told to stop and are not waited for, so a stuck API can't hang the suite.
    // That is why the pool isn't in a try-with-resources: closing it would wait for every request to end.
    public static <T> List<T> run(int times, Callable<T> action) throws Exception {
        CyclicBarrier allReady = new CyclicBarrier(times);
        ExecutorService people = Executors.newFixedThreadPool(times, Thread.ofPlatform().daemon().factory());
        try {
            CompletionService<T> pending = new ExecutorCompletionService<>(people);
            for (int i = 0; i < times; i++) {
                pending.submit(() -> {
                    allReady.await(30, TimeUnit.SECONDS);
                    return action.call();
                });
            }
            List<T> results = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                // Whichever finishes next, so that a failure is seen at once and not after slower ones.
                Future<T> next = pending.poll(60, TimeUnit.SECONDS);
                if (next == null) {
                    throw new TimeoutException("Only " + i + " of " + times + " finished; the rest were stuck for 60 seconds");
                }
                results.add(next.get());
            }
            return results;
        } finally {
            people.shutdownNow();
        }
    }

    private static int rounds() {
        int rounds = Integer.parseInt(System.getenv().getOrDefault("RACE_ROUNDS", "40"));
        if (rounds < 1) {
            // With no rounds, the rush tests would pass without sending anything.
            throw new IllegalArgumentException("RACE_ROUNDS must be at least 1, but was " + rounds);
        }
        return rounds;
    }
}
