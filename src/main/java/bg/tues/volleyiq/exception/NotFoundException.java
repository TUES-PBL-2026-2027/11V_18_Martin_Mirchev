package bg.tues.volleyiq.exception;

/** A requested or referenced record does not exist. Returned as {@code 404 Not Found}. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String entityName, Long id) {
        super("%s с ID %d не съществува.".formatted(entityName, id));
    }
}
