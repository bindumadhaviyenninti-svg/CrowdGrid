package crowdgrid.priority;

import crowdgrid.model.Event;
import crowdgrid.model.Student;

/**
 * One ranking rule that can be applied to a waiting list.
 * Higher score = higher priority (promoted earlier).
 *
 * Unit 1: interface + polymorphism - each criterion implements score() differently.
 */
public interface PriorityCriterion {

    /** Short stable id used in the database and UI. */
    String id();

    /** Human-readable name shown to organisers. */
    String displayName();

    /** One-line explanation for the report / UI tooltip. */
    String description();

    /**
     * Score for this student on this event under this criterion.
     * Must be deterministic and side-effect free.
     */
    double score(Student student, Event event);

    /** Optional short reason shown next to a rank (e.g. "Club member", "Year 4"). */
    default String reason(Student student, Event event) {
        return displayName();
    }
}
