package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.Action;
import bg.tues.volleyiq.model.ActionType;
import bg.tues.volleyiq.model.Outcome;

import java.time.Instant;

/**
 * An action as returned by the API. Exactly one of {@code matchPlayerId} and {@code teamId} is set:
 * the team only for an opponent error.
 */
public record ActionResponse(Long id, Long setId, Long matchPlayerId, Long teamId, ActionType type,
                             Outcome outcome, long videoTimeMs, Instant recordedAt, Instant voidedAt) {

    public static ActionResponse from(Action action) {
        return new ActionResponse(action.getId(), action.getMatchSet().getId(),
                action.getMatchPlayer() == null ? null : action.getMatchPlayer().getId(),
                action.getTeam() == null ? null : action.getTeam().getId(),
                action.getType(), action.getOutcome(), action.getVideoTimeMs(),
                action.getRecordedAt(), action.getVoidedAt());
    }
}
