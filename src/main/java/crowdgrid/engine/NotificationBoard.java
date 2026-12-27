package crowdgrid.engine;

import java.util.LinkedList;

/**
 * Unit 3: inter-thread communication with wait() and notifyAll().
 * The engine (producer) posts messages; a background thread (consumer) sleeps in wait()
 * until a message arrives, then shows it in the window.
 */
public class NotificationBoard {
    private final LinkedList<String> messages = new LinkedList<>();

    public synchronized void post(String message) {
        messages.add(message);
        notifyAll();                       // wake the consumer thread
    }

    public synchronized String take() throws InterruptedException {
        while (messages.isEmpty()) {
            wait();                        // sleep until post() calls notifyAll()
        }
        return messages.removeFirst();
    }
}
