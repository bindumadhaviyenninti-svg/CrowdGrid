package crowdgrid.engine;

import crowdgrid.db.Db;
import crowdgrid.model.Event;
import crowdgrid.model.Student;
import crowdgrid.priority.BuiltInCriteria;
import crowdgrid.priority.PriorityPolicy;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Loads events, students and saved bookings from SQLite and rebuilds the engine state. */
public class AppData {
    public final List<Event> events;
    public final List<Student> students;
    public final Engine engine;

    private AppData(List<Event> events, List<Student> students, Engine engine) {
        this.events = events;
        this.students = students;
        this.engine = engine;
    }

    public static AppData load(Db db, NotificationBoard board) throws SQLException {
        db.ensureWaitlistDemoEvents();   // adds ≤5-seat events on older DBs
        List<Event> events = db.events();
        List<Student> students = db.students();
        db.seedDemoClubsOnce();
        Map<String, Set<String>> clubs = db.clubs();                       // clubs now come from SQLite
        for (Student s : students) s.setClubs(clubs.getOrDefault(s.getId(), Set.of()));
        applyDemoPolicies(events, students);
        Engine engine = new Engine(board);
        Map<Integer, Event> eventById = new HashMap<>();
        Map<String, Student> studentById = new HashMap<>();
        for (Event e : events) eventById.put(e.getId(), e);
        for (Student s : students) studentById.put(s.getId(), s);
        for (String[] b : db.bookings()) {
            Student s = studentById.get(b[0]);
            Event e = eventById.get(Integer.parseInt(b[1]));
            if (s == null || e == null) continue;
            if (b[2].equals("CONFIRMED")) {
                e.addBooked();
                s.getSchedule().add(e);
            } else {
                engine.restoreWait(s, e);
            }
        }
        return new AppData(events, students, engine);
    }

    private static void applyDemoPolicies(List<Event> events, List<Student> students) {
        Map<Integer, Event> byId = new HashMap<>();
        for (Event e : events) byId.put(e.getId(), e);

        meta(byId, 1, "GDG On Campus", "Seminar Hall A, Block C",
                "Hands-on session on training your first neural network with Python and TensorFlow.");
        meta(byId, 2, "Coding Club", "CSE Lab 2, Block B",
                "Three hours, six algorithmic problems, individual leaderboard with instant judging.");
        meta(byId, 3, "InfoSec Club", "CSE Lab 1, Block B",
                "Beginner-friendly CTF covering web exploitation, forensics and cryptography basics.");
        meta(byId, 4, "Coding Club", "AI Lab, Block D",
                "Model training, evaluation and deployment basics across three guided labs.");
        meta(byId, 5, "GDG On Campus", "Seminar Hall A, Block C",
                "Second run of the neural-network workshop for students who missed the first date.");
        meta(byId, 6, "IEEE Student Branch", "Innovation Lab, Incubation Centre",
                "Overnight build sprint with mentors, free meals and a prize pool.");
        meta(byId, 7, "Design Cell", "Design Studio, Block A",
                "Sketch, prototype and test a mobile flow in one morning with Figma mentors.");
        meta(byId, 8, "Placement Cell", "Career Services, Block A",
                "One-on-one resume feedback with alumni from product and consulting roles. Only 4 slots.");
        meta(byId, 9, "E-Cell", "Incubation Centre Boardroom",
                "Five teams pitch to mentors in 3-minute rounds. Only 5 seats, so it fills fast.");

        if (byId.containsKey(1) && !byId.get(1).hasPersistedPolicy()) byId.get(1).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.CLUB_MEMBER, BuiltInCriteria.SENIORITY, BuiltInCriteria.FCFS));
        if (byId.containsKey(5) && !byId.get(5).hasPersistedPolicy()) byId.get(5).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.CLUB_MEMBER, BuiltInCriteria.SENIORITY, BuiltInCriteria.FCFS));
        if (byId.containsKey(2) && !byId.get(2).hasPersistedPolicy()) byId.get(2).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.SENIORITY, BuiltInCriteria.FCFS));
        if (byId.containsKey(3) && !byId.get(3).hasPersistedPolicy()) byId.get(3).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.YEAR, BuiltInCriteria.CGPA, BuiltInCriteria.FCFS));
        if (byId.containsKey(6) && !byId.get(6).hasPersistedPolicy()) byId.get(6).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.CLUB_MEMBER, BuiltInCriteria.YEAR, BuiltInCriteria.CGPA, BuiltInCriteria.FCFS));
        if (byId.containsKey(7) && !byId.get(7).hasPersistedPolicy()) byId.get(7).setPriorityPolicy(PriorityPolicy.of(BuiltInCriteria.FCFS));
        if (byId.containsKey(4) && !byId.get(4).hasPersistedPolicy()) byId.get(4).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.SENIORITY, BuiltInCriteria.FCFS));
        // Small events: year → CGPA → FCFS so waitlist ranking is obvious in a live demo
        if (byId.containsKey(8) && !byId.get(8).hasPersistedPolicy()) byId.get(8).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.YEAR, BuiltInCriteria.CGPA, BuiltInCriteria.FCFS));
        if (byId.containsKey(9) && !byId.get(9).hasPersistedPolicy()) byId.get(9).setPriorityPolicy(PriorityPolicy.of(
                BuiltInCriteria.YEAR, BuiltInCriteria.CGPA, BuiltInCriteria.FCFS));

        Map<String, Student> sById = new HashMap<>();
        for (Student s : students) sById.put(s.getId(), s);


        if (sById.containsKey("S4")) sById.get("S4").setCustomPriority(95);
        if (sById.containsKey("S6")) sById.get("S6").setCustomPriority(88);
    }

    private static void meta(Map<Integer, Event> byId, int id, String club, String venue, String desc) {
        Event e = byId.get(id);
        if (e == null) return;
        e.setOrganizingClub(club);
        e.setVenue(venue);
        e.setDescription(desc);
    }

}
