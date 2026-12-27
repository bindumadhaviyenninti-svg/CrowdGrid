package crowdgrid.model;

/**
 * One place in an event's waiting list.
 * Ranking is decided by the Event's PriorityPolicy (not by a fixed formula).
 */
public class WaitEntry implements Comparable<WaitEntry> {
    private final Student student;
    private final long order;
    private final Event event;   // needed so compareTo can ask the policy

    public WaitEntry(Student student, long order, Event event) {
        this.student = student;
        this.order = order;
        this.event = event;
    }

    /** Convenience for restore paths that do not yet have the event reference. */
    public WaitEntry(Student student, long order) {
        this(student, order, null);
    }

    public Student getStudent() { return student; }
    public long getOrder() { return order; }
    public Event getEvent() { return event; }

    @Override
    public int compareTo(WaitEntry o) {
        Event e = this.event != null ? this.event : o.event;
        if (e != null && e.getPriorityPolicy() != null) {
            return e.getPriorityPolicy().compare(this, o, e);
        }
        // fallback: original behaviour
        int c = Double.compare(o.student.priorityScore(), student.priorityScore());
        return c != 0 ? c : Long.compare(order, o.order);
    }
}
