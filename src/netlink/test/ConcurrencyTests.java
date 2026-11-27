// Role: Proves 50 concurrent threads cannot overbook a 40-seat Bus.
// Inputs: A shared Bus, fixed departure, 50 Callable tasks released together by a CountDownLatch.
// Output: PASS/FAIL cases recorded in TestRunner; exactly 40 successes, 10 rejections, 40 unique seats.
// Threats: Races between check and reserve, thread pool not draining before assertions, flaky timing.
// Stack: java.time.LocalDateTime, java.util.Set, java.util.Collections, java.util.HashSet, java.util.concurrent.CountDownLatch, java.util.concurrent.ExecutorService, java.util.concurrent.Executors, java.util.concurrent.TimeUnit, java.util.concurrent.atomic.AtomicInteger, netlink.exception.SeatUnavailableException, netlink.model.Bus, netlink.test.Assert, netlink.test.TestRunner
package netlink.test;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import netlink.exception.SeatUnavailableException;
import netlink.model.Bus;

public final class ConcurrencyTests {

    private ConcurrencyTests() {
    }

    public static void run() {
        TestRunner.check("50 threads cannot overbook a 40-seat Bus", () -> {
            Bus bus = new Bus("BUS-CONC");
            LocalDateTime departure = LocalDateTime.of(2026, 12, 2, 18, 0);
            int threads = 50;
            CountDownLatch startGate = new CountDownLatch(1);
            CountDownLatch finishGate = new CountDownLatch(threads);
            AtomicInteger confirmed = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();
            Set<Integer> seats = Collections.synchronizedSet(new HashSet<>());
            ExecutorService pool = Executors.newFixedThreadPool(threads);

            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    try {
                        startGate.await();
                        seats.add(bus.reserve(departure, null).getSeatNumber());
                        confirmed.incrementAndGet();
                    } catch (SeatUnavailableException expected) {
                        rejected.incrementAndGet();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    } finally {
                        finishGate.countDown();
                    }
                    return null;
                });
            }

            startGate.countDown();
            boolean finished = finishGate.await(15, TimeUnit.SECONDS);
            pool.shutdown();
            pool.awaitTermination(15, TimeUnit.SECONDS);

            Assert.assertTrue(finished, "all booking threads must finish");
            Assert.assertEquals(40L, confirmed.get(), "confirmed bookings");
            Assert.assertEquals(10L, rejected.get(), "rejected bookings");
            Assert.assertEquals(40, seats.size(), "every confirmed booking holds a distinct seat");
            Assert.assertEquals(0, bus.availableCount(departure), "no capacity left");
        });
    }
}
