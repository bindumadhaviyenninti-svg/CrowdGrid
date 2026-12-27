package crowdgrid.model;

import java.time.LocalDateTime;

/** Unit 1: interface. Anything with a time slot and limited seats can be booked. */
public interface Bookable {
    LocalDateTime getStart();
    LocalDateTime getEnd();
    boolean hasFreeSeat();

    /** Two slots overlap if each one starts before the other one ends. */
    default boolean overlaps(Bookable other) {
        return getStart().isBefore(other.getEnd()) && other.getStart().isBefore(getEnd());
    }
}
