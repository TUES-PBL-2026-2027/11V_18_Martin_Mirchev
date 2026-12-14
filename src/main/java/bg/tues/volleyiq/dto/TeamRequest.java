package bg.tues.volleyiq.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** JSON body of {@code POST /api/teams}. */
public record TeamRequest(
        @NotBlank(message = "Името на отбора е задължително.")
        @Size(max = 100, message = "Името на отбора трябва да е до {max} символа.")
        String name) {
}
