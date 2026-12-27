package crowdgrid.exception;

/** Thrown when the student already has an overlapping event. */
public class SessionClashException extends BookingException {
    public SessionClashException(String message) { super(message); }
}
