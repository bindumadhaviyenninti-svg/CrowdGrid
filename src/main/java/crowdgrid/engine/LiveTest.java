package crowdgrid.engine;

import crowdgrid.model.Event;
import crowdgrid.model.Outcome;
import crowdgrid.model.Student;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/** Unit 3: many threads try to book the same event at the same moment. */
public final class LiveTest {
    private LiveTest() { }

    public static String run(boolean safe, int users, int capacity, int rounds) throws InterruptedException {
        int worst = 0, lastConfirmed = 0, lastWaiting = 0;
        for (int r = 0; r < rounds; r++) {
            Event ev = new Event(99, "Test", "Test",
                    LocalDateTime.of(2026, 11, 30, 10, 0), LocalDateTime.of(2026, 11, 30, 12, 0), capacity);
            Engine engine = new Engine(null);
            AtomicInteger confirmed = new AtomicInteger();
            AtomicInteger waiting = new AtomicInteger();
            CountDownLatch startSignal = new CountDownLatch(1);
            List<Thread> threads = new ArrayList<>();
            for (int i = 1; i <= users; i++) {
                Student s = new Student("T" + i, "User" + i, 1 + i % 4, 7 + (i % 30) / 10.0);
                Thread t = new Thread(() -> {
                    try {
                        startSignal.await();                      // all threads wait here, then start together
                        Outcome o = safe ? engine.bookSafe(s, ev) : engine.bookUnsafe(s, ev);
                        if (o == Outcome.CONFIRMED) confirmed.incrementAndGet(); else waiting.incrementAndGet();
                    } catch (Exception ignored) {
                        // a rejected booking is not counted
                    }
                });
                threads.add(t);
                t.start();
            }
            startSignal.countDown();
            for (Thread t : threads) t.join();
            worst = Math.max(worst, confirmed.get() - capacity);
            lastConfirmed = confirmed.get();
            lastWaiting = waiting.get();
        }
        return String.format("%s | users=%d seats=%d rounds=%d | last round: confirmed=%d waiting=%d | worst overbooking=%d seat(s)",
                safe ? "WITH synchronized   " : "WITHOUT synchronized", users, capacity, rounds, lastConfirmed, lastWaiting, worst);
    }
}
