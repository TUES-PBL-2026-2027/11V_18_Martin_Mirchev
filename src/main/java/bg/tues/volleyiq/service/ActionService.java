package bg.tues.volleyiq.service;

import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.InvalidStateException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.Action;
import bg.tues.volleyiq.model.ActionType;
import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchPlayer;
import bg.tues.volleyiq.model.MatchSet;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.ActionRepository;
import bg.tues.volleyiq.repository.MatchPlayerRepository;
import bg.tues.volleyiq.repository.MatchRepository;
import bg.tues.volleyiq.repository.MatchSetRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Recording, listing and undoing the actions of a match. The checks here are the rules between tables
 * that foreign keys alone cannot guarantee: the set and the player must be from the same match as the action.
 */
@Service
@Transactional(readOnly = true)
public class ActionService {

    private final ActionRepository actionRepository;
    private final MatchRepository matchRepository;
    private final MatchSetRepository matchSetRepository;
    private final MatchPlayerRepository matchPlayerRepository;
    private final TeamRepository teamRepository;

    public ActionService(ActionRepository actionRepository, MatchRepository matchRepository,
                         MatchSetRepository matchSetRepository, MatchPlayerRepository matchPlayerRepository,
                         TeamRepository teamRepository) {
        this.actionRepository = actionRepository;
        this.matchRepository = matchRepository;
        this.matchSetRepository = matchSetRepository;
        this.matchPlayerRepository = matchPlayerRepository;
        this.teamRepository = teamRepository;
    }

    /**
     * The history of a match: its active (not undone) actions in the order they were entered.
     * It can be read in any state, also after the match is finalized.
     *
     * @throws NotFoundException if the match does not exist
     */
    public List<ActionResponse> findActive(Long matchId) {
        if (!matchRepository.existsById(matchId)) {
            throw new NotFoundException("Мач", matchId);
        }
        return actionRepository.findByMatchSetMatchIdAndVoidedAtIsNullOrderByIdAsc(matchId).stream()
                .map(ActionResponse::from)
                .toList();
    }

    /**
     * Records one action in an active match. The checks that need no database come first,
     * then the set, then the player, or the team for an opponent error.
     *
     * @throws NotFoundException     if the match, the set, the player or the team does not exist
     * @throws InvalidStateException if the match is not active
     * @throws BusinessRuleException if the video time is negative, the result does not fit the type,
     *                               the set or the player is from another match, or the player and team
     *                               do not fit the type
     */
    @Transactional
    public ActionResponse record(Long matchId, ActionRequest request) {
        Match match = findMatch(matchId);
        match.ensureActionsCanBeRecorded();
        if (request.videoTimeMs() < 0) {
            throw new BusinessRuleException("Времето във видеото не може да е отрицателно.");
        }
        if (!request.type().allows(request.outcome())) {
            throw new BusinessRuleException("Резултат %s не е допустим за действие %s."
                    .formatted(request.outcome(), request.type()));
        }
        MatchSet set = findSetOf(match, request.setId());
        Action action = request.type() == ActionType.OPPONENT_ERROR
                ? opponentError(match, set, request)
                : byPlayer(match, set, request);
        return ActionResponse.from(actionRepository.save(action));
    }

    /**
     * The action Undo would cancel: the active action of the match that was entered last.
     * "Last" is by order of entry (ID), not by video time, and it is read from the database every time,
     * so the answer is the same after a restart.
     *
     * @throws NotFoundException     if the match does not exist
     * @throws InvalidStateException if the match is not active, or it has no active action left
     */
    public ActionResponse findActionToUndo(Long matchId) {
        findMatch(matchId).ensureActionsCanBeUndone();
        return actionRepository.findFirstByMatchSetMatchIdAndVoidedAtIsNullOrderByIdDesc(matchId)
                .map(ActionResponse::from)
                .orElseThrow(() -> new InvalidStateException("Няма действие за отмяна."));
    }

    /**
     * Undoes exactly one action: it is marked with {@code voidedAt} and stays in the database.
     *
     * @throws NotFoundException     if the match or the action does not exist
     * @throws InvalidStateException if the match is not active, or the action is already undone
     * @throws BusinessRuleException if the action is from another match
     */
    @Transactional
    public ActionResponse voidAction(Long matchId, Long actionId) {
        findMatch(matchId).ensureActionsCanBeUndone();
        Action action = actionRepository.findById(actionId)
                .orElseThrow(() -> new NotFoundException("Действие", actionId));
        if (!action.getMatchSet().getMatch().getId().equals(matchId)) {
            throw new BusinessRuleException("Действие с ID %d не е от този мач.".formatted(actionId));
        }
        action.markVoided();
        return ActionResponse.from(action);
    }

    /** An opponent error has no player; it belongs to the team in the match that won the point. */
    private Action opponentError(Match match, MatchSet set, ActionRequest request) {
        if (request.matchPlayerId() != null) {
            throw new BusinessRuleException("Грешката на противника се записва без играч.");
        }
        if (request.teamId() == null) {
            throw new BusinessRuleException("При грешка на противника е нужен отборът, който печели точката.");
        }
        Team team = teamRepository.findById(request.teamId())
                .orElseThrow(() -> new NotFoundException("Отбор", request.teamId()));
        if (!match.involves(team)) {
            throw new BusinessRuleException("Отбор %s не играе в този мач.".formatted(team.getName()));
        }
        return Action.opponentError(set, team, request.videoTimeMs());
    }

    /** Every other action has a player from the roster of this match, and no team. */
    private Action byPlayer(Match match, MatchSet set, ActionRequest request) {
        if (request.teamId() != null) {
            throw new BusinessRuleException("Отбор се посочва само при грешка на противника.");
        }
        if (request.matchPlayerId() == null) {
            throw new BusinessRuleException("Действие %s трябва да има играч.".formatted(request.type()));
        }
        MatchPlayer player = matchPlayerRepository.findById(request.matchPlayerId())
                .orElseThrow(() -> new NotFoundException("Участник", request.matchPlayerId()));
        if (!player.getMatch().getId().equals(match.getId())) {
            throw new BusinessRuleException(
                    "Участник с ID %d не е от състава на този мач.".formatted(request.matchPlayerId()));
        }
        return Action.byPlayer(set, player, request.type(), request.outcome(), request.videoTimeMs());
    }

    private Match findMatch(Long matchId) {
        return matchRepository.findById(matchId).orElseThrow(() -> new NotFoundException("Мач", matchId));
    }

    private MatchSet findSetOf(Match match, Long setId) {
        MatchSet set = matchSetRepository.findById(setId).orElseThrow(() -> new NotFoundException("Гейм", setId));
        if (!set.getMatch().getId().equals(match.getId())) {
            throw new BusinessRuleException("Гейм с ID %d не е от този мач.".formatted(setId));
        }
        return set;
    }
}
