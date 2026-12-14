package bg.tues.volleyiq.exception;

import bg.tues.volleyiq.dto.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * Turns every exception into the same JSON body ({@link ErrorResponse}) with the right HTTP status.
 * <ul>
 *     <li>Our domain exceptions: {@code 404}, {@code 400} and {@code 409}.</li>
 *     <li>Spring MVC exceptions (invalid JSON, failed {@code @Valid}, unknown URL, ...) are handled by
 *     {@link ResponseEntityExceptionHandler}, which picks the status; here only the body is replaced.</li>
 *     <li>Anything else is a bug: {@code 500} with a generic message, and the details go only to the log.</li>
 * </ul>
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException error) {
        return respond(HttpStatus.NOT_FOUND, error.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ErrorResponse> handleBusinessRule(BusinessRuleException error) {
        return respond(HttpStatus.BAD_REQUEST, error.getMessage());
    }

    @ExceptionHandler(InvalidStateException.class)
    public ResponseEntity<ErrorResponse> handleInvalidState(InvalidStateException error) {
        return respond(HttpStatus.CONFLICT, error.getMessage());
    }

    /** A database constraint rejected the change, for example two requests adding the same set at once. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException error) {
        log.warn("Database constraint violated: {}", error.getMostSpecificCause().getMessage());
        return respond(HttpStatus.CONFLICT, "Данните противоречат на записаното в базата.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception error) {
        log.error("Unexpected error", error);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "Неочаквана грешка в сървъра.");
    }

    /** Called by {@link ResponseEntityExceptionHandler} for the Spring MVC exceptions, after it chose the status. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception error, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("Request failed", error);
        }
        ErrorResponse response = switch (error) {
            case MethodArgumentNotValidException invalid ->
                    ErrorResponse.of(status, "Невалидни данни в заявката.", fieldErrors(invalid));
            case HttpMessageNotReadableException _ ->
                    ErrorResponse.of(status, "Тялото на заявката не е валиден JSON или съдържа стойност от грешен тип.");
            case TypeMismatchException mismatch ->
                    ErrorResponse.of(status, "Невалидна стойност на параметъра '%s'.".formatted(mismatch.getPropertyName()));
            case MissingServletRequestParameterException missing ->
                    ErrorResponse.of(status, "Липсва параметърът '%s'.".formatted(missing.getParameterName()));
            case NoResourceFoundException _ -> ErrorResponse.of(status, "Адресът не съществува.");
            case HttpRequestMethodNotSupportedException _ ->
                    ErrorResponse.of(status, "Методът не се поддържа за този адрес.");
            default -> ErrorResponse.of(status, status.is5xxServerError()
                    ? "Неочаквана грешка в сървъра."
                    : "Заявката не може да бъде обработена.");
        };
        return ResponseEntity.status(status).headers(headers).body(response);
    }

    private static List<String> fieldErrors(MethodArgumentNotValidException error) {
        return error.getBindingResult().getFieldErrors().stream()
                .map(ApiExceptionHandler::describe)
                .sorted()
                .toList();
    }

    private static String describe(FieldError error) {
        return error.getField() + ": " + error.getDefaultMessage();
    }

    private static ResponseEntity<ErrorResponse> respond(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ErrorResponse.of(status, message));
    }
}
