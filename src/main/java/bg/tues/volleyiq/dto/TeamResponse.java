package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.Team;

/** A team as returned by the API. */
public record TeamResponse(Long id, String name) {

    public static TeamResponse from(Team team) {
        return new TeamResponse(team.getId(), team.getName());
    }
}
