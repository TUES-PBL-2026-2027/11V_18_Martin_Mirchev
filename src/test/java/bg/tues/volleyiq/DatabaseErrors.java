package bg.tues.volleyiq;

import java.sql.SQLException;

/**
 * PostgreSQL error codes (SQLSTATE) and a helper to read them from an exception chain.
 * Tests check the code, so they prove which constraint rejected a row.
 */
public final class DatabaseErrors {

    public static final String NOT_NULL_VIOLATION = "23502";
    public static final String FOREIGN_KEY_VIOLATION = "23503";
    public static final String UNIQUE_VIOLATION = "23505";
    public static final String CHECK_VIOLATION = "23514";

    private DatabaseErrors() {
    }

    /** The SQLSTATE of the first {@link SQLException} in the cause chain, or {@code null} if there is none. */
    public static String sqlStateOf(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlError) {
                return sqlError.getSQLState();
            }
        }
        return null;
    }
}
