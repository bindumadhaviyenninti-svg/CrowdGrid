package crowdgrid.exception;

/** Thrown when a student's profile details are not valid (for example CGPA above 10). */
public class InvalidProfileException extends Exception {
    public InvalidProfileException(String message) { super(message); }
}
