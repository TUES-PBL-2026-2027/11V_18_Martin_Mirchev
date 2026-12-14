package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.PlayerPosition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** JSON body of {@code POST /api/players}. The position is optional. */
public record PlayerRequest(
        @NotBlank(message = "Името на играча е задължително.")
        @Size(max = 100, message = "Името на играча трябва да е до {max} символа.")
        String name,

        @NotNull(message = "Отборът е задължителен.")
        Long teamId,

        PlayerPosition position) {
}
