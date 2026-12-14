package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;

/** A player as returned by the API, with the current team. */
public record PlayerResponse(Long id, String name, PlayerPosition position, Long teamId, String teamName) {

    public static PlayerResponse from(Player player) {
        return new PlayerResponse(player.getId(), player.getName(), player.getPosition(),
                player.getTeam().getId(), player.getTeam().getName());
    }
}
