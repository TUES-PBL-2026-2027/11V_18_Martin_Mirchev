package bg.tues.volleyiq.exception;

/**
 * The operation is not allowed in the current state, for example starting a match that is already finalized.
 * Returned as {@code 409 Conflict}.
 */
public class InvalidStateException extends RuntimeException {

    public InvalidStateException(String message) {
        super(message);
    }
}
