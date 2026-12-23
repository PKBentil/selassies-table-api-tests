package com.selassies.apitests.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

// Does the same thing many times at the same moment, as on a busy night.
public final class Together {

    // How often a test should repeat its rush. The moment in which a careless API double-books is so
    // short that a single rush usually misses it.
    public static final int ROUNDS = 40;

    private Together() { }

    // Everyone waits at the barrier until all are ready. Sent one by one, the requests would never
    // overlap, and an API that double-books under pressure would still pass.
    public static <T> List<T> run(int times, Callable<T> action) throws Exception {
        CyclicBarrier allReady = new CyclicBarrier(times);
        try (ExecutorService people = Executors.newFixedThreadPool(times)) {
            List<Future<T>> pending = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                pending.add(people.submit(() -> {
                    allReady.await(30, TimeUnit.SECONDS);
                    return action.call();
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> one : pending) {
                results.add(one.get(60, TimeUnit.SECONDS));
            }
            return results;
        }
    }
}
