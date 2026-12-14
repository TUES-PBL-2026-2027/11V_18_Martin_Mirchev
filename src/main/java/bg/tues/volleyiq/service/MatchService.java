package bg.tues.volleyiq.service;

import bg.tues.volleyiq.dto.MatchDetailsResponse;
import bg.tues.volleyiq.dto.MatchPlayerRequest;
import bg.tues.volleyiq.dto.MatchRequest;
import bg.tues.volleyiq.dto.MatchSetResponse;
import bg.tues.volleyiq.dto.MatchSummaryResponse;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.InvalidStateException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchPlayer;
import bg.tues.volleyiq.model.MatchSet;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.MatchPlayerRepository;
import bg.tues.volleyiq.repository.MatchRepository;
import bg.tues.volleyiq.repository.MatchSetRepository;
import bg.tues.volleyiq.repository.PlayerRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Matches: creation with roster and sets, and later their sets and status. */
@Service
@Transactional(readOnly = true)
public class MatchService {

    private final MatchRepository matchRepository;
    private final MatchPlayerRepository matchPlayerRepository;
    private final MatchSetRepository matchSetRepository;
    private final TeamRepository teamRepository;
    private final PlayerRepository playerRepository;

    public MatchService(MatchRepository matchRepository, MatchPlayerRepository matchPlayerRepository,
                        MatchSetRepository matchSetRepository, TeamRepository teamRepository,
                        PlayerRepository playerRepository) {
        this.matchRepository = matchRepository;
        this.matchPlayerRepository = matchPlayerRepository;
        this.matchSetRepository = matchSetRepository;
        this.teamRepository = teamRepository;
        this.playerRepository = playerRepository;
    }

    /** All matches, newest first. */
    public List<MatchSummaryResponse> findAll() {
        return matchRepository.findAllByOrderByMatchDateDescIdDesc().stream()
                .map(MatchSummaryResponse::from)
                .toList();
    }

    /** @throws NotFoundException if the match does not exist */
    public MatchDetailsResponse getMatch(Long matchId) {
        return toDetails(findMatch(matchId));
    }

    /**
     * Creates the match, its roster and its sets in one transaction. If any roster entry is invalid,
     * the exception rolls the whole transaction back, so nothing of the match stays in the database.
     *
     * @throws BusinessRuleException if the teams are the same, a player is not from one of the two teams,
     *                               or a player or a jersey number in one team is repeated
     * @throws NotFoundException     if a team or a player does not exist
     */
    @Transactional
    public MatchDetailsResponse createMatch(MatchRequest request) {
        if (request.homeTeamId().equals(request.awayTeamId())) {
            throw new BusinessRuleException("Домакинът и гостът трябва да са различни отбори.");
        }
        Team homeTeam = findTeam(request.homeTeamId());
        Team awayTeam = findTeam(request.awayTeamId());
        Match match = matchRepository.save(
                new Match(homeTeam, awayTeam, request.matchDate(), blankToNull(request.videoName())));

        List<MatchPlayer> roster = addRoster(match, request.players());
        List<MatchSet> sets = new ArrayList<>();
        for (int setNumber = 1; setNumber <= request.setCount(); setNumber++) {
            sets.add(matchSetRepository.save(new MatchSet(match, setNumber)));
        }
        return MatchDetailsResponse.from(match, roster, sets);
    }

    /**
     * Adds the next set. Sets are never deleted, so the next number is the current count + 1.
     *
     * @throws NotFoundException     if the match does not exist
     * @throws InvalidStateException if the match is finalized or already has the maximum number of sets
     */
    @Transactional
    public MatchSetResponse addSet(Long matchId) {
        Match match = findMatch(matchId);
        match.ensureSetsCanBeAdded();
        long setCount = matchSetRepository.countByMatchId(matchId);
        if (setCount >= MatchSet.MAX_SETS_PER_MATCH) {
            throw new InvalidStateException("Мачът вече има %d гейма.".formatted(setCount));
        }
        MatchSet set = matchSetRepository.save(new MatchSet(match, (int) setCount + 1));
        return MatchSetResponse.from(set);
    }

    /**
     * {@code DRAFT -> ACTIVE}. The new status is saved when the transaction commits (JPA dirty checking).
     *
     * @throws InvalidStateException if the match is not a draft
     */
    @Transactional
    public MatchDetailsResponse startAnalysis(Long matchId) {
        Match match = findMatch(matchId);
        match.startAnalysis();
        return toDetails(match);
    }

    /**
     * {@code ACTIVE -> FINALIZED}.
     *
     * @throws InvalidStateException if the match is not active
     */
    @Transactional
    public MatchDetailsResponse finalizeAnalysis(Long matchId) {
        Match match = findMatch(matchId);
        match.finalizeAnalysis();
        return toDetails(match);
    }

    /** Each player keeps the team they play for now, and must play for one of the two teams. */
    private List<MatchPlayer> addRoster(Match match, List<MatchPlayerRequest> entries) {
        List<MatchPlayer> roster = new ArrayList<>();
        Set<Long> playerIds = new HashSet<>();
        Set<String> jerseysPerTeam = new HashSet<>();
        for (MatchPlayerRequest entry : entries) {
            Player player = playerRepository.findById(entry.playerId())
                    .orElseThrow(() -> new NotFoundException("Играч", entry.playerId()));
            Team team = player.getTeam();
            if (!playerIds.add(player.getId())) {
                throw new BusinessRuleException(
                        "Играчът %s е в състава повече от веднъж.".formatted(player.getName()));
            }
            if (!match.involves(team)) {
                throw new BusinessRuleException(
                        "Играчът %s не е от отборите в мача.".formatted(player.getName()));
            }
            if (!jerseysPerTeam.add(team.getId() + "#" + entry.jerseyNumber())) {
                throw new BusinessRuleException(
                        "Номер %d се повтаря в отбор %s.".formatted(entry.jerseyNumber(), team.getName()));
            }
            roster.add(matchPlayerRepository.save(new MatchPlayer(match, player, team, entry.jerseyNumber())));
        }
        return roster;
    }

    private MatchDetailsResponse toDetails(Match match) {
        return MatchDetailsResponse.from(match,
                matchPlayerRepository.findByMatchIdOrderByJerseyNumberAsc(match.getId()),
                matchSetRepository.findByMatchIdOrderBySetNumberAsc(match.getId()));
    }

    private Match findMatch(Long id) {
        return matchRepository.findById(id).orElseThrow(() -> new NotFoundException("Мач", id));
    }

    private Team findTeam(Long id) {
        return teamRepository.findById(id).orElseThrow(() -> new NotFoundException("Отбор", id));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
