package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.MatchSet;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * JSON body of {@code POST /api/matches}: the match, its roster and how many sets to create.
 * The format is checked here; the rules that need the database (the teams differ, the players exist
 * and belong to one of the two teams) are checked in {@code MatchService}.
 */
public record MatchRequest(
        @NotNull(message = "Домакинът е задължителен.")
        Long homeTeamId,

        @NotNull(message = "Гостът е задължителен.")
        Long awayTeamId,

        @NotNull(message = "Датата е задължителна.")
        LocalDate matchDate,

        @Size(max = 255, message = "Името на видеото трябва да е до {max} символа.")
        String videoName,

        @NotNull(message = "Броят геймове е задължителен.")
        @Min(value = 1, message = "Мачът трябва да има поне 1 гейм.")
        @Max(value = MatchSet.MAX_SETS_PER_MATCH, message = "Мачът може да има най-много {value} гейма.")
        Integer setCount,

        @NotEmpty(message = "Съставът трябва да има поне един играч.")
        List<@Valid @NotNull(message = "Празен запис в състава.") MatchPlayerRequest> players) {
}
