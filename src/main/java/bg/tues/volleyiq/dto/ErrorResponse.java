package bg.tues.volleyiq.dto;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

import java.util.List;

/**
 * JSON body of every error response, whatever the cause.
 * {@code details} lists the invalid fields, for example {@code "name: Името на отбора е задължително."};
 * it is empty when the error is not about specific fields. No stack trace is ever included.
 */
public record ErrorResponse(int status, String error, String message, List<String> details) {

    public static ErrorResponse of(HttpStatusCode status, String message) {
        return of(status, message, List.of());
    }

    public static ErrorResponse of(HttpStatusCode status, String message, List<String> details) {
        HttpStatus known = HttpStatus.resolve(status.value());
        String error = known != null ? known.getReasonPhrase() : "Error";
        return new ErrorResponse(status.value(), error, message, details);
    }
}
