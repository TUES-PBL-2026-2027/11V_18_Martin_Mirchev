package bg.tues.volleyiq.exception;

/**
 * The request is well formed, but breaks a domain rule, for example a match between a team and itself.
 * Returned as {@code 400 Bad Request}.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
