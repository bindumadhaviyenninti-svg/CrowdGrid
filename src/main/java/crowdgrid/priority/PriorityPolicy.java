package crowdgrid.priority;

import crowdgrid.model.Event;
import crowdgrid.model.Student;
import crowdgrid.model.WaitEntry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Ordered list of criteria that decides waiting-list rank for one event.
 *
 * Comparison is lexicographic:
 *   1. First criterion where scores differ decides the winner.
 *   2. If every criterion is equal (or only FCFS remains), the earlier booking order wins.
 *
 * Unit 1 + Unit 5: composition of polymorphic criteria + streams.
 */
public final class PriorityPolicy {

    private final List<PriorityCriterion> criteria;

    public PriorityPolicy(List<PriorityCriterion> criteria) {
        if (criteria == null || criteria.isEmpty()) {
            this.criteria = List.copyOf(BuiltInCriteria.defaultPolicy());
        } else {
            this.criteria = List.copyOf(criteria);
        }
    }

    public static PriorityPolicy of(PriorityCriterion... rules) {
        return new PriorityPolicy(List.of(rules));
    }

    public static PriorityPolicy defaultPolicy() {
        return new PriorityPolicy(BuiltInCriteria.defaultPolicy());
    }

    public List<PriorityCriterion> criteria() {
        return Collections.unmodifiableList(criteria);
    }

    public List<String> ids() {
        return criteria.stream().map(PriorityCriterion::id).collect(Collectors.toList());
    }

    /** Human summary for UI and report, e.g. "Club Member -> Year -> CGPA -> FCFS". */
    public String summary() {
        return criteria.stream()
                .map(PriorityCriterion::displayName)
                .collect(Collectors.joining(" -> "));
    }

    /**
     * Compare two wait-list entries under this policy.
     * Returns negative if a should be ranked before b (higher priority).
     */
    public int compare(WaitEntry a, WaitEntry b, Event event) {
        Student sa = a.getStudent();
        Student sb = b.getStudent();

        for (PriorityCriterion c : criteria) {
            if (c.id().equals("FCFS")) {
                // earlier order = better -> reverse natural Long order
                int byOrder = Long.compare(a.getOrder(), b.getOrder());
                if (byOrder != 0) return byOrder;
                continue;
            }
            double scoreA = c.score(sa, event);
            double scoreB = c.score(sb, event);
            int cmp = Double.compare(scoreB, scoreA); // higher score first
            if (cmp != 0) return cmp;
        }
        // absolute final tie-break: earlier request
        return Long.compare(a.getOrder(), b.getOrder());
    }

    /** Composite numeric score useful for display (not used for ranking when multi-criteria). */
    public double displayScore(Student s, Event e) {
        double total = 0;
        double weight = 1_000_000; // large base so first criterion dominates visually
        for (PriorityCriterion c : criteria) {
            if (c.id().equals("FCFS")) continue;
            total += c.score(s, e) * weight;
            weight /= 1000;
        }
        return total;
    }

    /** Short explanation of why this student ranks as they do. */
    public String explain(Student s, Event e) {
        List<String> parts = new ArrayList<>();
        for (PriorityCriterion c : criteria) {
            if (c.id().equals("FCFS")) continue;
            parts.add(c.reason(s, e));
        }
        return parts.isEmpty() ? "FCFS only" : String.join(" | ", parts);
    }

    @Override
    public String toString() {
        return summary();
    }
}
