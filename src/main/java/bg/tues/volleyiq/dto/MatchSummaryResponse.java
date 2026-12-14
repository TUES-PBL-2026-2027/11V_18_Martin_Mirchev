package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchStatus;

import java.time.LocalDate;

/** A match in the list of matches, without roster and sets. */
public record MatchSummaryResponse(
        Long id,
        TeamResponse homeTeam,
        TeamResponse awayTeam,
        LocalDate matchDate,
        String videoName,
        MatchStatus status) {

    public static MatchSummaryResponse from(Match match) {
        return new MatchSummaryResponse(match.getId(), TeamResponse.from(match.getHomeTeam()),
                TeamResponse.from(match.getAwayTeam()), match.getMatchDate(), match.getVideoName(), match.getStatus());
    }
}
