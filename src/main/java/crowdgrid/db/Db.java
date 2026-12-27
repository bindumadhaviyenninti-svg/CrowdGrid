package crowdgrid.db;

import crowdgrid.model.Event;
import crowdgrid.model.Student;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Unit 4: SQLite through JDBC with Create, Read, Update and Delete (prepared statements). */
public class Db {
    private final Connection conn;

    public Db(String file) throws SQLException {
        conn = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS events(id INTEGER PRIMARY KEY, name TEXT, category TEXT, "
                    + "start_time TEXT, end_time TEXT, capacity INTEGER)");
            st.execute("CREATE TABLE IF NOT EXISTS students(id TEXT PRIMARY KEY, name TEXT, year INTEGER, cgpa REAL, branch TEXT DEFAULT 'CSE')");
            try {                                                // older database file without the branch column
                st.execute("ALTER TABLE students ADD COLUMN branch TEXT DEFAULT 'CSE'");
            } catch (SQLException alreadyThere) {
                // column exists already: nothing to do
            }
            try {
                st.execute("ALTER TABLE students ADD COLUMN email TEXT DEFAULT ''");
            } catch (SQLException alreadyThere) { }
            try {
                st.execute("ALTER TABLE students ADD COLUMN phone TEXT DEFAULT ''");
            } catch (SQLException alreadyThere) { }
            st.execute("CREATE TABLE IF NOT EXISTS student_clubs(student_id TEXT, club TEXT, PRIMARY KEY(student_id, club))");
            st.execute("CREATE TABLE IF NOT EXISTS bookings(student_id TEXT, event_id INTEGER, status TEXT, "
                    + "PRIMARY KEY(student_id, event_id))");
            try { st.execute("ALTER TABLE events ADD COLUMN created_by TEXT NOT NULL DEFAULT 'SYSTEM'"); }
            catch (SQLException alreadyThere) { }
            try { st.execute("ALTER TABLE events ADD COLUMN priority_policy TEXT DEFAULT ''"); }
            catch (SQLException alreadyThere) { }
            try { st.execute("ALTER TABLE events ADD COLUMN organizing_club TEXT DEFAULT ''"); } catch (SQLException ignored) { }
            try { st.execute("ALTER TABLE events ADD COLUMN venue TEXT DEFAULT ''"); } catch (SQLException ignored) { }
            try { st.execute("ALTER TABLE events ADD COLUMN description TEXT DEFAULT ''"); } catch (SQLException ignored) { }
        }
    }

    /** True only the first time this key is seen; afterwards false (so a fix is applied exactly once). */
    private boolean firstTime(String key) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement("INSERT OR IGNORE INTO meta(key, value) VALUES(?, '1')")) {
            p.setString(1, key);
            return p.executeUpdate() == 1;
        }
    }

    public void close() {
        try { conn.close(); } catch (SQLException ignored) { }
    }

    public boolean isEmpty() throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet r = st.executeQuery("SELECT COUNT(*) FROM events")) {
            r.next();
            return r.getInt(1) == 0;
        }
    }

    // ---------- CREATE ----------
    public void addEvent(Event e) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement("INSERT INTO events(id,name,category,start_time,end_time,capacity,created_by,priority_policy,organizing_club,venue,description) VALUES(?,?,?,?,?,?,?,?,?,?,?)")) {
            p.setInt(1, e.getId());
            p.setString(2, e.getName());
            p.setString(3, e.getCategory());
            p.setString(4, e.getStart().toString());
            p.setString(5, e.getEnd().toString());
            p.setInt(6, e.getCapacity());
            p.setString(7, e.getCreatedBy());
            p.setString(8, String.join(",", e.getPriorityPolicy().ids()));
            p.setString(9, e.getOrganizingClub());
            p.setString(10, e.getVenue());
            p.setString(11, e.getDescription());
            p.executeUpdate();
        }
    }

    public void addStudent(Student s) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement(
                "INSERT INTO students(id, name, year, cgpa, branch, email, phone) VALUES(?,?,?,?,?,?,?)")) {
            p.setString(1, s.getId());
            p.setString(2, s.getName());
            p.setInt(3, s.getYear());
            p.setDouble(4, s.getCgpa());
            p.setString(5, s.getBranch());
            p.setString(6, s.getEmail());
            p.setString(7, s.getPhone());
            p.executeUpdate();
        }
    }

    public void saveBooking(String studentId, int eventId, String status) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement("INSERT OR REPLACE INTO bookings VALUES(?,?,?)")) {
            p.setString(1, studentId);
            p.setInt(2, eventId);
            p.setString(3, status);
            p.executeUpdate();
        }
    }

    // ---------- READ ----------
    public List<Event> events() throws SQLException {
        // One-time fixes for older demo databases. They run ONCE (tracked in the meta table), never on every start,
        // so a name or capacity changed later by the user is never overwritten.
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT)");
            // Do not infer organiser ownership from event IDs. Older databases can contain
            // events created by multiple organisers, so unknown ownership must remain SYSTEM.
            // New events created in the organiser console are explicitly tagged ABIR_SEN.
            if (firstTime("fix_demo_capacity_v1")) {
                st.executeUpdate("UPDATE events SET capacity = 120 WHERE id = 6 AND capacity < 20");
                st.executeUpdate("UPDATE events SET capacity = 35 WHERE id = 7 AND capacity < 10");
            }
            if (firstTime("fix_demo_names_v1")) {
                st.executeUpdate("UPDATE students SET name = 'Aarav Sharma' WHERE id = 'S1' AND (name LIKE 'Abir%' OR name = 'Abir Sen')");
                st.executeUpdate("UPDATE students SET name = 'Kabir Anand' WHERE id = 'S9' AND name = 'Abir'");
            }
        } catch (SQLException ignored) { }

        List<Event> list = new ArrayList<>();
        try (Statement st = conn.createStatement(); ResultSet r = st.executeQuery("SELECT * FROM events ORDER BY start_time, id")) {
            while (r.next()) {
                Event event = new Event(r.getInt("id"), r.getString("name"), r.getString("category"),
                        LocalDateTime.parse(r.getString("start_time")), LocalDateTime.parse(r.getString("end_time")),
                        r.getInt("capacity"));
                try { event.setCreatedBy(r.getString("created_by")); } catch (SQLException ignored) { }
                try { event.setOrganizingClub(r.getString("organizing_club")); } catch (SQLException ignored) { }
                try { event.setVenue(r.getString("venue")); } catch (SQLException ignored) { }
                try { event.setDescription(r.getString("description")); } catch (SQLException ignored) { }
                try {
                    String ids = r.getString("priority_policy");
                    if (ids != null && !ids.isBlank()) {
                        List<crowdgrid.priority.PriorityCriterion> criteria = new ArrayList<>();
                        for (String id : ids.split(",")) criteria.add(crowdgrid.priority.BuiltInCriteria.byId(id));
                        event.setPriorityPolicy(criteria);
                        event.setPersistedPolicy(true);
                    }
                } catch (SQLException ignored) { }
                list.add(event);
            }
        }
        return list;
    }

    public List<Student> students() throws SQLException {
        List<Student> list = new ArrayList<>();
        try (Statement st = conn.createStatement(); ResultSet r = st.executeQuery("SELECT * FROM students ORDER BY id")) {
            while (r.next()) {
                Student s = new Student(r.getString("id"), r.getString("name"), r.getInt("year"),
                        r.getDouble("cgpa"), r.getString("branch"));
                try {
                    String em = r.getString("email");
                    if (em != null) s.setEmail(em);
                } catch (SQLException ignored) { }
                try {
                    String ph = r.getString("phone");
                    if (ph != null) s.setPhone(ph);
                } catch (SQLException ignored) { }
                list.add(s);
            }
        }
        return list;
    }

    /** Each row is {studentId, eventId, status}, oldest first. */
    public List<String[]> bookings() throws SQLException {
        List<String[]> list = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet r = st.executeQuery("SELECT student_id, event_id, status FROM bookings ORDER BY rowid")) {
            while (r.next()) {
                list.add(new String[]{r.getString(1), String.valueOf(r.getInt(2)), r.getString(3)});
            }
        }
        return list;
    }

    /** Club memberships of every student: studentId -> set of club names. */
    public Map<String, Set<String>> clubs() throws SQLException {
        Map<String, Set<String>> map = new HashMap<>();
        try (Statement st = conn.createStatement(); ResultSet r = st.executeQuery("SELECT student_id, club FROM student_clubs")) {
            while (r.next()) map.computeIfAbsent(r.getString(1), k -> new HashSet<>()).add(r.getString(2));
        }
        return map;
    }

    /** Puts the demo club memberships in the database one time only (tracked with SQLite's user_version). */
    public void seedDemoClubsOnce() throws SQLException {
        int version;
        try (Statement st = conn.createStatement(); ResultSet r = st.executeQuery("PRAGMA user_version")) {
            r.next();
            version = r.getInt(1);
        }
        if (version >= 1) return;
        String[][] demo = {{"S1", "Coding Club"}, {"S1", "GDG On Campus"}, {"S2", "Design Cell"}, {"S4", "GDG On Campus"},
                {"S4", "IEEE Student Branch"}, {"S5", "IEEE Student Branch"}, {"S6", "IEEE Student Branch"},
                {"S6", "InfoSec Club"}, {"S7", "Coding Club"}, {"S9", "GDG On Campus"}, {"S9", "IEEE Student Branch"}};
        try (PreparedStatement p = conn.prepareStatement("INSERT OR IGNORE INTO student_clubs VALUES(?,?)")) {
            for (String[] d : demo) {
                p.setString(1, d[0]);
                p.setString(2, d[1]);
                p.executeUpdate();
            }
        }
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA user_version = 1");
        }
    }

    // ---------- UPDATE ----------
    public void updateEventDetails(Event event) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement(
                "UPDATE events SET name=?, category=?, start_time=?, end_time=?, organizing_club=?, venue=?, description=? WHERE id=? AND created_by='ABIR_SEN'")) {
            p.setString(1, event.getName());
            p.setString(2, event.getCategory());
            p.setString(3, event.getStart().toString());
            p.setString(4, event.getEnd().toString());
            p.setString(5, event.getOrganizingClub());
            p.setString(6, event.getVenue());
            p.setString(7, event.getDescription());
            p.setInt(8, event.getId());
            if (p.executeUpdate() != 1) throw new SQLException("Event not found or not owned by this organiser.");
        }
    }

    public void deleteEvent(int eventId) throws SQLException {
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement p = conn.prepareStatement("DELETE FROM bookings WHERE event_id=?")) {
                p.setInt(1, eventId); p.executeUpdate();
            }
            try (PreparedStatement p = conn.prepareStatement("DELETE FROM events WHERE id=? AND created_by='ABIR_SEN'")) {
                p.setInt(1, eventId);
                if (p.executeUpdate() != 1) throw new SQLException("Event not found or not owned by this organiser.");
            }
            conn.commit();
        } catch (SQLException ex) {
            conn.rollback(); throw ex;
        } finally { conn.setAutoCommit(true); }
    }

    public void updateEventPolicy(Event event) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement(
                "UPDATE events SET created_by=?, priority_policy=? WHERE id=?")) {
            p.setString(1, event.getCreatedBy());
            p.setString(2, String.join(",", event.getPriorityPolicy().ids()));
            p.setInt(3, event.getId());
            p.executeUpdate();
        }
    }

    /** Saves the student's name, year, CGPA, branch, email, phone and clubs together (all or nothing). */
    public void updateProfile(Student s) throws SQLException {
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement p = conn.prepareStatement(
                    "UPDATE students SET name=?, year=?, cgpa=?, branch=?, email=?, phone=? WHERE id=?")) {
                p.setString(1, s.getName());
                p.setInt(2, s.getYear());
                p.setDouble(3, s.getCgpa());
                p.setString(4, s.getBranch());
                p.setString(5, s.getEmail());
                p.setString(6, s.getPhone());
                p.setString(7, s.getId());
                p.executeUpdate();
            }
            try (PreparedStatement p = conn.prepareStatement("DELETE FROM student_clubs WHERE student_id=?")) {
                p.setString(1, s.getId());
                p.executeUpdate();
            }
            try (PreparedStatement p = conn.prepareStatement("INSERT INTO student_clubs VALUES(?,?)")) {
                for (String club : s.getClubs()) {
                    p.setString(1, s.getId());
                    p.setString(2, club);
                    p.executeUpdate();
                }
            }
            conn.commit();
        } catch (SQLException ex) {
            conn.rollback();
            throw ex;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    public void setStatus(String studentId, int eventId, String status) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement(
                "UPDATE bookings SET status=? WHERE student_id=? AND event_id=?")) {
            p.setString(1, status);
            p.setString(2, studentId);
            p.setInt(3, eventId);
            p.executeUpdate();
        }
    }

    // ---------- DELETE ----------
    public void deleteBooking(String studentId, int eventId) throws SQLException {
        try (PreparedStatement p = conn.prepareStatement("DELETE FROM bookings WHERE student_id=? AND event_id=?")) {
            p.setString(1, studentId);
            p.setInt(2, eventId);
            p.executeUpdate();
        }
    }

    public void clearBookings() throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.executeUpdate("DELETE FROM bookings");
        }
    }

    /**
     * Demo data: realistic campus capacities, plus a couple of tiny-capacity events
     * (≤5 seats) so waiting-list behaviour is easy to show live.
     * Clubs + priority policies are attached in memory after load (see AppData.applyDemoPolicies).
     */
    public void seedDemoData() throws SQLException {
        Object[][] ev = {
            {1, "AI & ML Workshop", "Workshop", t(18, 11, 0), t(18, 15, 0), 120},
            {2, "CodeSprint 4.0", "Coding", t(18, 14, 0), t(18, 17, 0), 90},
            {3, "Cyber Siege CTF", "Security", t(19, 10, 0), t(19, 13, 0), 45},
            {4, "Machine Learning Bootcamp", "Workshop", t(20, 14, 0), t(20, 17, 0), 70},
            {5, "AI & ML Workshop (Repeat)", "Workshop", t(21, 10, 0), t(21, 14, 0), 120},
            {6, "HackNova 24h Hackathon", "Hackathon", t(21, 9, 0), t(22, 9, 0), 120},
            {7, "Design Thinking Lab", "Workshop", t(19, 15, 0), t(19, 17, 0), 35},
            // Tiny capacity — ideal for waitlist live demo
            {8, "Resume Review with Alumni", "Seminar", t(20, 16, 0), t(20, 17, 30), 4},
            {9, "Startup Pitch Micro-Session", "Hackathon", t(22, 14, 0), t(22, 16, 0), 5}};
        for (Object[] x : ev) {
            addEvent(new Event((int) x[0], (String) x[1], (String) x[2], (LocalDateTime) x[3], (LocalDateTime) x[4], (int) x[5]));
        }
        Object[][] st = {{"S1", "Aarav Sharma", 3, 8.7, "CSE"}, {"S2", "Asha Patel", 2, 9.0, "ECE"},
                         {"S3", "Bhanu Reddy", 1, 8.0, "CSE"},
                         {"S4", "Charu Nair", 3, 9.6, "AI & ML"}, {"S5", "Deepak Rao", 4, 8.6, "EEE"},
                         {"S6", "Esha Menon", 4, 9.4, "CSE"},
                         {"S7", "Farah Khan", 2, 9.1, "ECE"}, {"S8", "Gopi Krish", 1, 7.8, "Mechanical"},
                         {"S9", "Kabir Anand", 4, 9.2, "CSE"}};
        for (Object[] x : st) {
            addStudent(new Student((String) x[0], (String) x[1], (int) x[2], (double) x[3], (String) x[4]));
        }
    }

    /** Inserts the small waitlist-demo events if this DB was seeded before they existed. */
    public void ensureWaitlistDemoEvents() throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet r = st.executeQuery("SELECT COUNT(*) FROM events WHERE id IN (8, 9)")) {
            r.next();
            if (r.getInt(1) >= 2) return;
        }
        Object[][] extra = {
            {8, "Resume Review with Alumni", "Seminar", t(20, 16, 0), t(20, 17, 30), 4},
            {9, "Startup Pitch Micro-Session", "Hackathon", t(22, 14, 0), t(22, 16, 0), 5}};
        for (Object[] x : extra) {
            try {
                addEvent(new Event((int) x[0], (String) x[1], (String) x[2],
                        (LocalDateTime) x[3], (LocalDateTime) x[4], (int) x[5]));
            } catch (SQLException alreadyThere) {
                // id already present
            }
        }
    }

    private static LocalDateTime t(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 11, day, hour, minute);
    }
}
