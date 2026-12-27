package crowdgrid.exception;

/** Thrown when the student is already booked or already on the waiting list. */
public class DuplicateBookingException extends BookingException {
    public DuplicateBookingException(String message) { super(message); }
}
