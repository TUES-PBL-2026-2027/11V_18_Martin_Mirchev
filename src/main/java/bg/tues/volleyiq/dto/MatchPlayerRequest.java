package bg.tues.volleyiq.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** One roster entry in {@code POST /api/matches}: which player, with which jersey number. */
public record MatchPlayerRequest(
        @NotNull(message = "Играчът е задължителен.")
        Long playerId,

        @NotNull(message = "Номерът на фланелката е задължителен.")
        @Min(value = 1, message = "Номерът на фланелката трябва да е между 1 и 99.")
        @Max(value = 99, message = "Номерът на фланелката трябва да е между 1 и 99.")
        Integer jerseyNumber) {
}
