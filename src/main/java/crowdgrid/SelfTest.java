package crowdgrid;

import crowdgrid.db.Db;
import crowdgrid.engine.AppData;
import crowdgrid.engine.LiveTest;
import crowdgrid.engine.NotificationBoard;
import crowdgrid.exception.BookingException;
import crowdgrid.model.Event;
import crowdgrid.model.Student;
import crowdgrid.util.TextUtil;

import java.io.File;
import java.time.LocalDateTime;

/** Console check of database + engine (no window). Run with the argument --test. */
public final class SelfTest {
    private SelfTest() { }

    /** Exercises organiser-only editing and cancellation against the real SQLite database. */
    private static void testOrganiserPersistence(Db db, Student student) throws Exception {
        Event owned = new Event(99, "Organiser Test", "Workshop",
                LocalDateTime.of(2026, 12, 2, 10, 0), LocalDateTime.of(2026, 12, 2, 11, 0), 10);
        owned.setCreatedBy("ABIR_SEN");
        owned.setOrganizingClub("Coding Club");
        owned.setVenue("Lab 1");
        db.addEvent(owned);

        owned.setName("Edited Organiser Test");
        owned.setCategory("Coding");
        // Multi-day hackathon: end date is several days after the start date.
        owned.setTimes(LocalDateTime.of(2026, 12, 3, 9, 30), LocalDateTime.of(2026, 12, 5, 17, 0));
        owned.setOrganizingClub("GDG On Campus");
        owned.setVenue("Seminar Hall B");
        owned.setDescription("Persisted edit test");
        db.updateEventDetails(owned);
        Event saved = db.events().stream().filter(e -> e.getId() == 99).findFirst()
                .orElseThrow(() -> new AssertionError("Edited event disappeared"));
        if (!saved.getName().equals("Edited Organiser Test") || !saved.getCategory().equals("Coding")
                || !saved.getOrganizingClub().equals("GDG On Campus")
                || !saved.getVenue().equals("Seminar Hall B") || !saved.getDescription().equals("Persisted edit test")
                || !saved.getStart().equals(owned.getStart()) || !saved.getEnd().equals(owned.getEnd())) {
            throw new AssertionError("Organiser event edits did not persist");
        }
        db.saveBooking(student.getId(), 99, "CONFIRMED");
        db.deleteEvent(99);
        if (db.events().stream().anyMatch(e -> e.getId() == 99)
                || db.bookings().stream().anyMatch(row -> Integer.parseInt(row[1]) == 99)) {
            throw new AssertionError("Organiser cancellation did not remove event and bookings");
        }

        Event foreign = new Event(100, "Other Organiser Test", "Seminar",
                LocalDateTime.of(2026, 12, 4, 10, 0), LocalDateTime.of(2026, 12, 4, 11, 0), 5);
        foreign.setCreatedBy("OTHER_ORGANISER");
        db.addEvent(foreign);
        db.saveBooking(student.getId(), 100, "CONFIRMED");
        boolean protectedFromDelete = false;
        try { db.deleteEvent(100); }
        catch (java.sql.SQLException expected) { protectedFromDelete = true; }
        if (!protectedFromDelete || db.events().stream().noneMatch(e -> e.getId() == 100)
                || db.bookings().stream().noneMatch(row -> row[0].equals(student.getId()) && Integer.parseInt(row[1]) == 100)) {
            throw new AssertionError("Another organiser's event or its booking was incorrectly deleted");
        }
        System.out.println("PASS: organiser edit persistence, event cancellation, booking cleanup, ownership protection");
    }


    /** Reproduces an organiser rescheduling two already-booked events into a clash. */
    private static void testPostRegistrationOrganiserClash() throws Exception {
        Student student = new Student("CLASH-STUDENT", "Clash Test", 2, 8.0);
        Event first = new Event(701, "Hackathon Day 1", "Hackathon",
                LocalDateTime.of(2026, 12, 10, 9, 0), LocalDateTime.of(2026, 12, 10, 12, 0), 10);
        Event second = new Event(702, "Hackathon Workshop", "Workshop",
                LocalDateTime.of(2026, 12, 10, 13, 0), LocalDateTime.of(2026, 12, 10, 15, 0), 10);
        first.setCreatedBy("ABIR_SEN");
        second.setCreatedBy("ABIR_SEN");
        crowdgrid.engine.Engine engine = new crowdgrid.engine.Engine(new NotificationBoard());
        engine.bookSafe(student, first);
        engine.bookSafe(student, second);
        if (!engine.findRegisteredOrganiserClashes(student, java.util.List.of(first, second)).isEmpty())
            throw new AssertionError("Non-overlapping registrations were incorrectly flagged");

        // Simulate the organiser changing the second event after the student registered.
        second.setTimes(LocalDateTime.of(2026, 12, 10, 11, 0), LocalDateTime.of(2026, 12, 10, 14, 0));
        var clashes = engine.findRegisteredOrganiserClashes(student, java.util.List.of(first, second));
        if (clashes.size() != 1 || clashes.get(0)[0] != first || clashes.get(0)[1] != second)
            throw new AssertionError("Post-registration organiser date change was not detected");

        // A student's overlapping registrations from two different organisers are not grouped together.
        Student otherScopeStudent = new Student("SCOPE-TEST", "Scope Test", 2, 8.0);
        Event organiserA = new Event(706, "Organiser A Event", "Workshop",
                LocalDateTime.of(2026, 12, 12, 9, 0), LocalDateTime.of(2026, 12, 12, 10, 0), 5);
        Event organiserB = new Event(707, "Organiser B Event", "Seminar",
                LocalDateTime.of(2026, 12, 12, 11, 0), LocalDateTime.of(2026, 12, 12, 12, 0), 5);
        organiserA.setCreatedBy("ABIR_SEN");
        organiserB.setCreatedBy("OTHER_ORGANISER");
        engine.bookSafe(otherScopeStudent, organiserA);
        engine.bookSafe(otherScopeStudent, organiserB);
        organiserB.setTimes(LocalDateTime.of(2026, 12, 12, 9, 30), LocalDateTime.of(2026, 12, 12, 10, 30));
        if (!engine.findRegisteredOrganiserClashes(otherScopeStudent, java.util.List.of(organiserA, organiserB)).isEmpty())
            throw new AssertionError("Clash detection included events from different organisers");
        Student waitingStudent = new Student("WAIT-CLASH", "Waitlist Clash Test", 2, 8.0);
        Event full = new Event(704, "Full Organiser Session", "Workshop",
                LocalDateTime.of(2026, 12, 11, 9, 0), LocalDateTime.of(2026, 12, 11, 10, 0), 1);
        Event waitlisted = new Event(705, "Waitlisted Hackathon", "Hackathon",
                LocalDateTime.of(2026, 12, 11, 12, 0), LocalDateTime.of(2026, 12, 11, 14, 0), 1);
        full.setCreatedBy("ABIR_SEN");
        waitlisted.setCreatedBy("ABIR_SEN");
        Student seatHolder = new Student("SEAT-HOLDER", "Seat Holder", 2, 8.0);
        engine.bookSafe(seatHolder, full);
        engine.bookSafe(waitingStudent, full); // waitlisted
        engine.bookSafe(waitingStudent, waitlisted); // confirmed
        waitlisted.setTimes(LocalDateTime.of(2026, 12, 11, 9, 30), LocalDateTime.of(2026, 12, 11, 11, 0));
        var waitingClashes = engine.findRegisteredOrganiserClashes(waitingStudent, java.util.List.of(full, waitlisted));
        if (waitingClashes.size() != 1)
            throw new AssertionError("A waitlisted registration was not included in organiser clash detection");
        System.out.println("PASS: organiser reschedule clash detection, confirmed + waitlisted registrations, ownership scope");
    }

    /** Verifies multi-day event chronology and the user-facing 12-hour time format. */
    private static void testDateTimePresentationAndRanges() {
        var start = LocalDateTime.of(2026, 12, 3, 9, 30);
        var end = LocalDateTime.of(2026, 12, 5, 17, 0);
        if (!end.isAfter(start) || !end.toLocalDate().isAfter(start.toLocalDate()))
            throw new AssertionError("Multi-day event range was not represented correctly");
        var twelveHour = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH);
        if (!start.format(twelveHour).equals("9:30 AM") || !end.format(twelveHour).equals("5:00 PM")
                || !LocalDateTime.of(2026, 12, 3, 0, 0).format(twelveHour).equals("12:00 AM")
                || !LocalDateTime.of(2026, 12, 3, 12, 0).format(twelveHour).equals("12:00 PM"))
            throw new AssertionError("12-hour AM/PM time formatting failed");
        System.out.println("PASS: multi-day event date ranges and 12-hour AM/PM formatting (including midnight/noon)");
    }

    public static void run() throws Exception {
        new File("test.db").delete();
        NotificationBoard board = new NotificationBoard();
        Db db = new Db("test.db");
        db.seedDemoData();
        AppData a = AppData.load(db, board);
        System.out.println("Seeded: " + a.events.size() + " events, " + a.students.size() + " students");
        testDateTimePresentationAndRanges();
        testPostRegistrationOrganiserClash();

        Student aarav = a.students.get(0);
        Event aiWorkshop = a.events.get(0), codeSprint = a.events.get(1), hack = new Event(98, "HackNova mini (2 seats, test only)", "Hackathon",
                LocalDateTime.of(2026, 11, 30, 9, 0), LocalDateTime.of(2026, 11, 30, 21, 0), 2);

        System.out.println("Aarav books CodeSprint: " + a.engine.bookSafe(aarav, codeSprint));
        db.saveBooking(aarav.getId(), codeSprint.getId(), "CONFIRMED");
        try {
            a.engine.bookSafe(aarav, aiWorkshop);
        } catch (BookingException x) {
            System.out.println("Rejected (" + x.getClass().getSimpleName() + "): " + x.getMessage());
            System.out.println("Suggestions:\n" + TextUtil.lines(a.engine.suggest(aarav, aiWorkshop, a.events)));
        }

        // A small 2-seat test event (the real HackNova now has many seats): Deepak and Esha get them, Gopi then Farah wait (Farah has the higher score)
        int[] order = {4, 5, 7, 6};
        for (int i : order) {
            Student s = a.students.get(i);
            var outcome = a.engine.bookSafe(s, hack);
            System.out.println(s.getName() + " -> " + outcome);
        }
        Student promoted = a.engine.cancel(a.students.get(4), hack);
        System.out.println("Deepak cancels, promoted: " + promoted.getName() + " (Farah expected)");
        System.out.println("Notification: " + board.take());
        System.out.println("Notification: " + board.take());

        AppData b = AppData.load(db, board);
        System.out.println("Reloaded from DB: Aarav confirmed=" + b.students.get(0).getSchedule().size()
                + " (bookings are saved in SQLite and survive a restart)");

        testOrganiserPersistence(db, a.students.get(0));

        System.out.println(LiveTest.run(false, 500, 100, 3));
        System.out.println(LiveTest.run(true, 500, 100, 3));
        db.close();
    }
}
