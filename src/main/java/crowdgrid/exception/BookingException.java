package crowdgrid.exception;

/** Base class of all booking problems (Unit 2: custom checked exception hierarchy). */
public class BookingException extends Exception {
    public BookingException(String message) { super(message); }
}
