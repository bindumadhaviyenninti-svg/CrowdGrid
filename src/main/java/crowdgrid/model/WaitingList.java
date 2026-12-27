package crowdgrid.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/**
 * Unit 5: generic class. A thread-safe priority waiting list for any type T that can be compared.
 * Unit 4: uses a PriorityQueue (collection) and Iterators.
 */
public class WaitingList<T extends Comparable<T>> implements Iterable<T> {
    private final PriorityQueue<T> queue = new PriorityQueue<>();

    public synchronized void add(T item) { queue.add(item); }

    public synchronized int size() { return queue.size(); }

    /** All items, best first. */
    public synchronized List<T> sorted() {
        List<T> copy = new ArrayList<>(queue);
        Collections.sort(copy);
        return copy;
    }

    /** Removes and returns the best item that passes the test, or null if none does. */
    public synchronized T pollFirstMatching(Predicate<T> test) {
        Iterator<T> it = sorted().iterator();
        while (it.hasNext()) {
            T item = it.next();
            if (test.test(item)) {
                queue.remove(item);
                return item;
            }
        }
        return null;
    }

    public synchronized boolean removeIf(Predicate<T> test) {
        boolean removed = false;
        Iterator<T> it = queue.iterator();
        while (it.hasNext()) {
            if (test.test(it.next())) { it.remove(); removed = true; }
        }
        return removed;
    }

    public synchronized boolean anyMatch(Predicate<T> test) {
        for (T item : queue) if (test.test(item)) return true;
        return false;
    }

    @Override public Iterator<T> iterator() { return sorted().iterator(); }
}
