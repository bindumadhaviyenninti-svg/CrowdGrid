package crowdgrid.priority;

import crowdgrid.model.Event;
import crowdgrid.model.Student;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Factory of the built-in ranking rules organisers can pick from.
 * Unit 1: polymorphism - all criteria share the same interface.
 */
public final class BuiltInCriteria {

    private BuiltInCriteria() { }

    public static final PriorityCriterion YEAR = new PriorityCriterion() {
        @Override public String id() { return "YEAR"; }
        @Override public String displayName() { return "Academic Year"; }
        @Override public String description() { return "Higher year students are promoted first."; }
        @Override public double score(Student s, Event e) { return s.getYear(); }
        @Override public String reason(Student s, Event e) { return "Year " + s.getYear(); }
    };

    public static final PriorityCriterion CGPA = new PriorityCriterion() {
        @Override public String id() { return "CGPA"; }
        @Override public String displayName() { return "CGPA"; }
        @Override public String description() { return "Higher CGPA breaks ties within the same year."; }
        @Override public double score(Student s, Event e) { return s.getCgpa(); }
        @Override public String reason(Student s, Event e) { return "CGPA " + s.getCgpa(); }
    };

    /** Classic formula kept for backward compatibility and demos. */
    public static final PriorityCriterion SENIORITY = new PriorityCriterion() {
        @Override public String id() { return "SENIORITY"; }
        @Override public String displayName() { return "Year x 10 + CGPA"; }
        @Override public String description() { return "Legacy score: yearx10 + CGPA (higher year always wins)."; }
        @Override public double score(Student s, Event e) { return s.getYear() * 10.0 + s.getCgpa(); }
        @Override public String reason(Student s, Event e) {
            return String.format("Year %d | CGPA %.1f -> %.1f", s.getYear(), s.getCgpa(), score(s, e));
        }
    };

    /**
     * Club members of the event's organising club jump to the front.
     * Non-members score 0; members score 1. Combine with YEAR/CGPA after this.
     */
    public static final PriorityCriterion CLUB_MEMBER = new PriorityCriterion() {
        @Override public String id() { return "CLUB_MEMBER"; }
        @Override public String displayName() { return "Club Member First"; }
        @Override public String description() {
            return "Students who belong to the organising club are ranked above everyone else.";
        }
        @Override public double score(Student s, Event e) {
            String club = e.getOrganizingClub();
            if (club == null || club.isBlank()) return 0;
            return s.isMemberOf(club) ? 1.0 : 0.0;
        }
        @Override public String reason(Student s, Event e) {
            return score(s, e) > 0 ? "Club member (" + e.getOrganizingClub() + ")" : "Non-member";
        }
    };

    /**
     * First-come-first-served. Uses the booking order stored on WaitEntry,
     * so this criterion alone is inverted (earlier = better) by the policy engine.
     * Score is 0 here; the policy uses the order field when FCFS is active.
     */
    public static final PriorityCriterion FCFS = new PriorityCriterion() {
        @Override public String id() { return "FCFS"; }
        @Override public String displayName() { return "First Come First Served"; }
        @Override public String description() { return "Earlier booking request wins (no academic preference)."; }
        @Override public double score(Student s, Event e) { return 0; } // handled specially
        @Override public String reason(Student s, Event e) { return "Booking time order"; }
    };

    /** Custom numeric score that organisers can set on a student (e.g. contribution points). */
    public static final PriorityCriterion CUSTOM = new PriorityCriterion() {
        @Override public String id() { return "CUSTOM"; }
        @Override public String displayName() { return "Custom Score"; }
        @Override public String description() {
            return "Uses the custom priority points assigned to the student by organisers.";
        }
        @Override public double score(Student s, Event e) { return s.getCustomPriority(); }
        @Override public String reason(Student s, Event e) {
            return "Custom points: " + s.getCustomPriority();
        }
    };

    private static final Map<String, PriorityCriterion> BY_ID = Arrays.stream(all())
            .collect(Collectors.toMap(PriorityCriterion::id, Function.identity()));

    public static PriorityCriterion[] all() {
        return new PriorityCriterion[]{ YEAR, CGPA, SENIORITY, CLUB_MEMBER, FCFS, CUSTOM };
    }

    public static PriorityCriterion byId(String id) {
        PriorityCriterion c = BY_ID.get(id);
        if (c == null) throw new IllegalArgumentException("Unknown priority criterion: " + id);
        return c;
    }

    public static List<PriorityCriterion> defaultPolicy() {
        // Matches the original behaviour the team already documented
        return List.of(SENIORITY, FCFS);
    }
}
