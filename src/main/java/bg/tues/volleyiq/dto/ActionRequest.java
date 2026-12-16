package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.ActionType;
import bg.tues.volleyiq.model.Outcome;
import jakarta.validation.constraints.NotNull;

/**
 * JSON body of {@code POST /api/matches/{id}/actions}. Only the format is checked here. The rules that need
 * the match (it is active, the set and the player are from it, the result fits the type, a player or a team)
 * are checked in {@code ActionService}.
 *
 * @param matchPlayerId the player from the match roster; empty for an opponent error
 * @param teamId        the team that won the point; sent only for an opponent error
 * @param videoTimeMs   the moment in the video, in milliseconds from the start
 */
public record ActionRequest(
        @NotNull(message = "Геймът е задължителен.")
        Long setId,

        Long matchPlayerId,

        Long teamId,

        @NotNull(message = "Типът на действието е задължителен.")
        ActionType type,

        @NotNull(message = "Резултатът е задължителен.")
        Outcome outcome,

        @NotNull(message = "Времето във видеото е задължително.")
        Long videoTimeMs) {
}
