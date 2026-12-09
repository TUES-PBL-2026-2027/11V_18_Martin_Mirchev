package bg.tues.volleyiq.dto;

/** JSON body returned by {@code GET /api/health}. */
public record HealthResponse(String status) {
}
