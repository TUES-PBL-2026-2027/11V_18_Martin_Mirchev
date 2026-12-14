package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchPlayer;
import bg.tues.volleyiq.model.MatchSet;
import bg.tues.volleyiq.model.MatchStatus;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/** A match with its roster (sorted by jersey number) and its sets (sorted by number). */
public record MatchDetailsResponse(
        Long id,
        TeamResponse homeTeam,
        TeamResponse awayTeam,
        LocalDate matchDate,
        String videoName,
        MatchStatus status,
        List<MatchPlayerResponse> players,
        List<MatchSetResponse> sets) {

    public static MatchDetailsResponse from(Match match, List<MatchPlayer> roster, List<MatchSet> sets) {
        return new MatchDetailsResponse(
                match.getId(),
                TeamResponse.from(match.getHomeTeam()),
                TeamResponse.from(match.getAwayTeam()),
                match.getMatchDate(),
                match.getVideoName(),
                match.getStatus(),
                roster.stream()
                        .sorted(Comparator.comparingInt(MatchPlayer::getJerseyNumber))
                        .map(MatchPlayerResponse::from)
                        .toList(),
                sets.stream()
                        .sorted(Comparator.comparingInt(MatchSet::getSetNumber))
                        .map(MatchSetResponse::from)
                        .toList());
    }
}
