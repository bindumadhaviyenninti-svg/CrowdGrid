package crowdgrid.model;

import crowdgrid.priority.PriorityCriterion;
import crowdgrid.priority.PriorityPolicy;

import java.time.LocalDateTime;
import java.util.List;

/**
 * An event with limited seats, organising club, venue, description
 * and a configurable priority policy for its waiting list.
 */
public class Event implements Bookable {
    private final int id;
    private String name;
    private String category;
    private LocalDateTime start;
    private LocalDateTime end;
    private int capacity;
    private int booked = 0;
    private final WaitingList<WaitEntry> waitlist = new WaitingList<>();

    private String organizingClub = "";
    private String venue = "";
    private String description = "";
    private PriorityPolicy priorityPolicy = PriorityPolicy.defaultPolicy();
    private String createdBy = "SYSTEM";
    private boolean persistedPolicy = false;

    public Event(int id, String name, String category, LocalDateTime start, LocalDateTime end, int capacity) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.start = start;
        this.end = end;
        this.capacity = capacity;
    }

    public int getId() { return id; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String value) { this.createdBy = value == null ? "SYSTEM" : value.trim(); }
    public boolean hasPersistedPolicy() { return persistedPolicy; }
    public void setPersistedPolicy(boolean value) { this.persistedPolicy = value; }
    public String getName() { return name; }
    public void setName(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Event name cannot be blank.");
        this.name = value.trim();
    }
    public String getCategory() { return category; }
    public void setCategory(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Event category cannot be blank.");
        this.category = value.trim();
    }
    public int getCapacity() { return capacity; }
    public void setCapacity(int value) {
        if (value < booked || value < 1) throw new IllegalArgumentException("Capacity cannot be less than the number of confirmed bookings.");
        this.capacity = value;
    }
    public int getBooked() { return booked; }
    public WaitingList<WaitEntry> getWaitlist() { return waitlist; }

    public String getOrganizingClub() { return organizingClub; }
    public void setOrganizingClub(String club) {
        this.organizingClub = club == null ? "" : club.trim();
    }

    public void setTimes(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || !end.isAfter(start)) throw new IllegalArgumentException("End time must be after start time.");
        this.start = start; this.end = end;
    }

    public String getVenue() { return venue; }
    public void setVenue(String v) { this.venue = v == null ? "" : v.trim(); }

    public String getDescription() { return description; }
    public void setDescription(String d) { this.description = d == null ? "" : d.trim(); }

    public PriorityPolicy getPriorityPolicy() { return priorityPolicy; }
    public void setPriorityPolicy(PriorityPolicy policy) {
        this.priorityPolicy = policy != null ? policy : PriorityPolicy.defaultPolicy();
    }
    public void setPriorityPolicy(List<PriorityCriterion> criteria) {
        this.priorityPolicy = new PriorityPolicy(criteria);
    }

    public int seatsLeft() { return Math.max(0, capacity - booked); }
    public double fillRatio() { return capacity == 0 ? 0 : (double) booked / capacity; }

    public void addBooked() { booked++; }
    public void removeBooked() { booked--; }

    @Override public LocalDateTime getStart() { return start; }
    @Override public LocalDateTime getEnd() { return end; }
    @Override public boolean hasFreeSeat() { return booked < capacity; }

    @Override public String toString() {
        return name + " [" + start.toString().replace('T', ' ') + " to " + end.toString().replace('T', ' ') + "]";
    }
}
