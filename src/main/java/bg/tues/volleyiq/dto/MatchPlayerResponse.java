package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.MatchPlayer;

/**
 * A roster entry as returned by the API. {@code id} is the match player ID that actions refer to;
 * {@code playerId} is the player in general.
 */
public record MatchPlayerResponse(Long id, Long playerId, String name, Long teamId, int jerseyNumber) {

    public static MatchPlayerResponse from(MatchPlayer entry) {
        return new MatchPlayerResponse(entry.getId(), entry.getPlayer().getId(), entry.getPlayer().getName(),
                entry.getTeam().getId(), entry.getJerseyNumber());
    }
}
