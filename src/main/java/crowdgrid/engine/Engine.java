package crowdgrid.engine;

import crowdgrid.exception.BookingException;
import crowdgrid.exception.DuplicateBookingException;
import crowdgrid.exception.SessionClashException;
import crowdgrid.model.Event;
import crowdgrid.model.Outcome;
import crowdgrid.model.Student;
import crowdgrid.model.WaitEntry;

import java.time.Duration;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/** The booking engine: seat check, clash detection, priority waiting list, promotion on cancel. */
public class Engine {
    private final AtomicLong order = new AtomicLong();
    private final NotificationBoard board;        // may be null (used by the live test)

    public Engine(NotificationBoard board) { this.board = board; }

    /** Safe version: "synchronized" = only one thread may be inside at a time (the key to the room). */
    public synchronized Outcome bookSafe(Student s, Event e) throws BookingException {
        return process(s, e);
    }

    /** Unsafe version without the lock. Used only to demonstrate the race condition. */
    public Outcome bookUnsafe(Student s, Event e) throws BookingException {
        return process(s, e);
    }

    private Outcome process(Student s, Event e) throws BookingException {
        if (s.getSchedule().contains(e)) {
            throw new DuplicateBookingException("Already booked: " + e.getName());
        }
        Event clash = findClash(s, e);
        if (clash != null) {
            throw new SessionClashException(e.getName() + " clashes with " + clash.getName());
        }
        if (e.hasFreeSeat()) {                                   // 1. check there is a free seat ...
            try {
                Thread.sleep(1);                                 // simulated processing delay
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            e.addBooked();                                       // 2. ... then take it (race window without the lock)
            s.getSchedule().add(e);
            return Outcome.CONFIRMED;
        }
        if (e.getWaitlist().anyMatch(w -> w.getStudent() == s)) {
            throw new DuplicateBookingException("Already on the waiting list for " + e.getName());
        }
        e.getWaitlist().add(new WaitEntry(s, order.incrementAndGet(), e));
        notifyBoard(s.getName() + " joined the waiting list for " + e.getName());
        return Outcome.WAITLISTED;
    }

    /** Puts a student back on a waiting list when the app reloads from the database. */
    public void restoreWait(Student s, Event e) {
        e.getWaitlist().add(new WaitEntry(s, order.incrementAndGet(), e));
    }

    /**
     * Finds clashes created by organiser rescheduling after a student has already registered.
     * Both confirmed bookings and waiting-list registrations count as registrations. Only events
     * belonging to the same real organiser are compared; SYSTEM/unknown ownership is excluded.
     */
    public List<Event[]> findRegisteredOrganiserClashes(Student student, List<Event> allEvents) {
        List<Event> registered = allEvents.stream()
                .filter(e -> student.getSchedule().contains(e)
                        || e.getWaitlist().anyMatch(w -> w.getStudent() == student))
                .sorted(Comparator.comparing(Event::getStart))
                .collect(Collectors.toList());
        List<Event[]> clashes = new java.util.ArrayList<>();
        for (int i = 0; i < registered.size(); i++) {
            Event first = registered.get(i);
            String owner = first.getCreatedBy();
            if (owner == null || owner.isBlank() || "SYSTEM".equalsIgnoreCase(owner)) continue;
            for (int j = i + 1; j < registered.size(); j++) {
                Event second = registered.get(j);
                if (owner.equalsIgnoreCase(second.getCreatedBy()) && first.overlaps(second))
                    clashes.add(new Event[]{first, second});
            }
        }
        return clashes;
    }

    /** Returns the first event in the student's schedule that overlaps e, or null. Uses an Iterator. */
    public Event findClash(Student s, Event e) {
        Iterator<Event> it = s.getSchedule().iterator();
        while (it.hasNext()) {
            Event x = it.next();
            if (x.overlaps(e)) return x;
        }
        return null;
    }

    /** Cancels a seat and gives it to the best waiting student who has no clash. Returns that student or null. */
    public synchronized Student cancel(Student s, Event e) {
        if (!s.getSchedule().remove(e)) return null;
        e.removeBooked();
        WaitEntry next = e.getWaitlist().pollFirstMatching(w -> findClash(w.getStudent(), e) == null);
        if (next == null) {
            notifyBoard("Seat released in " + e.getName() + " (waiting list empty)");
            return null;
        }
        Student promoted = next.getStudent();
        promoted.getSchedule().add(e);
        e.addBooked();
        notifyBoard("Seat released in " + e.getName() + ": " + promoted.getName() + " promoted from the waiting list");
        return promoted;
    }

    public synchronized void leaveWaitlist(Student s, Event e) {
        e.getWaitlist().removeIf(w -> w.getStudent() == s);
    }

    /** Events with a free seat and no clash, best match first. Uses a stream. */
    public List<Event> suggest(Student s, Event wanted, List<Event> all) {
        return suggest(s, wanted, all, 3);
    }

    /**
     * Suggestions that are actually related to the event that was blocked.
     * Only events that are related enough (relevance of at least MIN_RELEVANCE) are offered; if nothing
     * is related, the closest events in time are shown instead so the student is never left empty-handed.
     */
    public List<Event> suggest(Student s, Event wanted, List<Event> all, int limit) {
        List<Event> open = all.stream()
                .filter(x -> x != wanted && x.hasFreeSeat() && findClash(s, x) == null)
                .collect(Collectors.toList());
        List<Event> related = open.stream()
                .filter(x -> relevance(wanted, x) >= MIN_RELEVANCE)
                .sorted(Comparator.comparingDouble((Event x) -> relevance(wanted, x)).reversed())
                .limit(limit)
                .collect(Collectors.toList());
        if (!related.isEmpty()) return related;
        return open.stream()
                .sorted(Comparator.comparingLong(x -> Math.abs(Duration.between(wanted.getStart(), x.getStart()).toMinutes())))
                .limit(limit)
                .collect(Collectors.toList());
    }

    private static final double MIN_RELEVANCE = 30;

    /** Topic groups: events whose names share a word from the same group are about the same subject. */
    private static final List<List<String>> TOPICS = List.of(
            List.of("ai", "ml", "machine", "learning", "data", "science", "deep", "neural"),
            List.of("code", "coding", "codesprint", "program", "programming", "hackathon", "hack", "hacknova", "sprint", "dev"),
            List.of("cyber", "security", "ctf", "siege", "hacking", "infosec"),
            List.of("design", "thinking", "ui", "ux", "creative"));

    private static java.util.Set<String> words(String text) {
        java.util.Set<String> set = new java.util.HashSet<>();
        for (String w : text.toLowerCase().split("[^a-z0-9]+")) if (w.length() > 1) set.add(w);
        return set;
    }

    private static boolean sameTopic(java.util.Set<String> a, java.util.Set<String> b) {
        for (List<String> group : TOPICS) {
            boolean inA = group.stream().anyMatch(a::contains);
            boolean inB = group.stream().anyMatch(b::contains);
            if (inA && inB) return true;
        }
        return false;
    }

    /** 0-100: how similar two events are (category, subject, organising club, then how close in time). */
    public static double relevance(Event wanted, Event other) {
        double score = 0;
        if (wanted.getCategory().equalsIgnoreCase(other.getCategory())) score += 35;
        java.util.Set<String> a = words(wanted.getName() + " " + wanted.getCategory());
        java.util.Set<String> b = words(other.getName() + " " + other.getCategory());
        if (sameTopic(a, b)) score += 35;
        java.util.Set<String> shared = new java.util.HashSet<>(a);
        shared.retainAll(b);
        score += Math.min(15, shared.size() * 5);
        if (!wanted.getOrganizingClub().isBlank() && wanted.getOrganizingClub().equals(other.getOrganizingClub())) score += 10;
        long days = Math.abs(Duration.between(wanted.getStart(), other.getStart()).toDays());
        score += days == 0 ? 5 : days <= 3 ? 3 : 0;
        return Math.min(100, score);
    }

    /** Short reason shown next to a suggestion, e.g. "Same category and similar topic". */
    public static String why(Event wanted, Event other) {
        List<String> reasons = new java.util.ArrayList<>();
        if (wanted.getCategory().equalsIgnoreCase(other.getCategory())) reasons.add("same category");
        if (sameTopic(words(wanted.getName() + " " + wanted.getCategory()), words(other.getName() + " " + other.getCategory()))) reasons.add("similar topic");
        if (!wanted.getOrganizingClub().isBlank() && wanted.getOrganizingClub().equals(other.getOrganizingClub())) reasons.add("same club");
        if (reasons.isEmpty()) reasons.add("closest in time");
        String text = String.join(", ", reasons);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private void notifyBoard(String message) {
        if (board != null) board.post(message);
    }
}
