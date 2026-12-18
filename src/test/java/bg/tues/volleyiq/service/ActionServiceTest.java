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
import bg.tues.volleyiq.model.Outcome;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.ActionRepository;
import bg.tues.volleyiq.repository.MatchPlayerRepository;
import bg.tues.volleyiq.repository.MatchRepository;
import bg.tues.volleyiq.repository.MatchSetRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static bg.tues.volleyiq.TestEntities.withId;
import static bg.tues.volleyiq.model.ActionType.ATTACK;
import static bg.tues.volleyiq.model.ActionType.OPPONENT_ERROR;
import static bg.tues.volleyiq.model.ActionType.SERVE;
import static bg.tues.volleyiq.model.Outcome.ACE;
import static bg.tues.volleyiq.model.Outcome.POINT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The rules of recording an action (table 15.1), with mocked repositories: no Spring and no database.
 * Every rejection also checks that nothing was saved.
 */
@ExtendWith(MockitoExtension.class)
class ActionServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 12);
    private static final long MATCH_ID = 100;
    private static final long FIRST_SET_ID = 10;
    private static final long OTHER_MATCH_SET_ID = 20;
    private static final long IVAN_ID = 30;
    private static final long IVAN_IN_OTHER_MATCH_ID = 40;
    private static final long PLOVDIV_ID = 2;
    private static final long VARNA_ID = 3;
    private static final long MISSING_ID = 999;

    @Mock
    private ActionRepository actionRepository;
    @Mock
    private MatchRepository matchRepository;
    @Mock
    private MatchSetRepository matchSetRepository;
    @Mock
    private MatchPlayerRepository matchPlayerRepository;
    @Mock
    private TeamRepository teamRepository;

    @InjectMocks
    private ActionService actionService;

    private final Team sofia = withId(new Team("Volley Sofia"), 1);
    private final Team plovdiv = withId(new Team("Volley Plovdiv"), PLOVDIV_ID);
    private final Team varna = withId(new Team("Volley Varna"), VARNA_ID);
    private final Match match = withId(new Match(sofia, plovdiv, DATE, "final.mp4"), MATCH_ID);
    private final Match otherMatch = withId(new Match(sofia, varna, DATE, null), 200);
    private final MatchSet firstSet = withId(new MatchSet(match, 1), FIRST_SET_ID);
    private final MatchSet otherMatchSet = withId(new MatchSet(otherMatch, 1), OTHER_MATCH_SET_ID);
    private final Player ivanPetrov = withId(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia), 50);
    private final MatchPlayer ivan = withId(new MatchPlayer(match, ivanPetrov, sofia, 7), IVAN_ID);
    private final MatchPlayer ivanInOtherMatch =
            withId(new MatchPlayer(otherMatch, ivanPetrov, sofia, 7), IVAN_IN_OTHER_MATCH_ID);

    @BeforeEach
    void activeMatchWithSetsRosterAndTeams() {
        match.startAnalysis();
        otherMatch.startAnalysis();
        // lenient: each test reaches only some of these lookups. An ID that is not stubbed here does not exist.
        lenient().when(matchRepository.findById(MATCH_ID)).thenReturn(Optional.of(match));
        lenient().when(matchSetRepository.findById(FIRST_SET_ID)).thenReturn(Optional.of(firstSet));
        lenient().when(matchSetRepository.findById(OTHER_MATCH_SET_ID)).thenReturn(Optional.of(otherMatchSet));
        lenient().when(matchPlayerRepository.findById(IVAN_ID)).thenReturn(Optional.of(ivan));
        lenient().when(matchPlayerRepository.findById(IVAN_IN_OTHER_MATCH_ID))
                .thenReturn(Optional.of(ivanInOtherMatch));
        lenient().when(teamRepository.findById(PLOVDIV_ID)).thenReturn(Optional.of(plovdiv));
        lenient().when(teamRepository.findById(VARNA_ID)).thenReturn(Optional.of(varna));
        lenient().when(actionRepository.save(any())).then(invocation -> withId(invocation.getArgument(0), 500));
    }

    @Test
    void recordsActionOfAPlayer() {
        ActionResponse response = actionService.record(MATCH_ID,
                request(FIRST_SET_ID, IVAN_ID, null, ATTACK, POINT, 872_000));

        Action saved = savedAction();
        assertThat(saved.getMatchSet()).isSameAs(firstSet);
        assertThat(saved.getMatchPlayer()).isSameAs(ivan);
        assertThat(saved.getTeam()).isNull();
        assertThat(response).isEqualTo(new ActionResponse(500L, FIRST_SET_ID, IVAN_ID, null, ATTACK, POINT,
                872_000, saved.getRecordedAt(), null));
        assertThat(response.recordedAt()).isNotNull();
    }

    @Test
    void recordsOpponentErrorForTheTeamThatWonThePoint() {
        ActionResponse response = actionService.record(MATCH_ID,
                request(FIRST_SET_ID, null, PLOVDIV_ID, OPPONENT_ERROR, POINT, 4_000));

        Action saved = savedAction();
        assertThat(saved.getMatchPlayer()).isNull();
        assertThat(saved.getTeam()).isSameAs(plovdiv);
        assertThat(response.matchPlayerId()).isNull();
        assertThat(response.teamId()).isEqualTo(PLOVDIV_ID);
        assertThat(response.type()).isEqualTo(OPPONENT_ERROR);
        assertThat(response.outcome()).isEqualTo(POINT);
    }

    @Test
    void acceptsVideoTimeZero() {
        ActionResponse response = actionService.record(MATCH_ID, request(FIRST_SET_ID, IVAN_ID, null, SERVE, ACE, 0));

        assertThat(response.videoTimeMs()).isZero();
    }

    @Test
    void rejectsMissingMatch() {
        assertThatThrownBy(() -> actionService.record(MISSING_ID,
                request(FIRST_SET_ID, IVAN_ID, null, ATTACK, POINT, 1_000)))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Мач с ID 999 не съществува.");
        verify(actionRepository, never()).save(any());
    }

    @Test
    void rejectsDraftMatch() {
        Match draft = withId(new Match(sofia, plovdiv, DATE, null), 300);
        when(matchRepository.findById(300L)).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> actionService.record(300L, request(FIRST_SET_ID, IVAN_ID, null, ATTACK, POINT, 1_000)))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Действия се записват само в мач в състояние ACTIVE, а мачът е DRAFT.");
        verify(actionRepository, never()).save(any());
    }

    @Test
    void rejectsFinalizedMatch() {
        match.finalizeAnalysis();

        assertRejected(request(FIRST_SET_ID, IVAN_ID, null, ATTACK, POINT, 1_000), InvalidStateException.class,
                "Действия се записват само в мач в състояние ACTIVE, а мачът е FINALIZED.");
    }

    @Test
    void rejectsNegativeVideoTime() {
        assertRejected(request(FIRST_SET_ID, IVAN_ID, null, ATTACK, POINT, -1), BusinessRuleException.class,
                "Времето във видеото не може да е отрицателно.");
    }

    @Test
    void rejectsResultThatDoesNotFitTheType() {
        assertRejected(request(FIRST_SET_ID, IVAN_ID, null, ATTACK, ACE, 1_000), BusinessRuleException.class,
                "Резултат ACE не е допустим за действие ATTACK.");
    }

    @Test
    void rejectsMissingSet() {
        assertRejected(request(MISSING_ID, IVAN_ID, null, ATTACK, POINT, 1_000), NotFoundException.class,
                "Гейм с ID 999 не съществува.");
    }

    @Test
    void rejectsSetOfAnotherMatch() {
        assertRejected(request(OTHER_MATCH_SET_ID, IVAN_ID, null, ATTACK, POINT, 1_000), BusinessRuleException.class,
                "Гейм с ID 20 не е от този мач.");
    }

    @Test
    void rejectsMissingPlayer() {
        assertRejected(request(FIRST_SET_ID, MISSING_ID, null, ATTACK, POINT, 1_000), NotFoundException.class,
                "Участник с ID 999 не съществува.");
    }

    @Test
    void rejectsPlayerOfAnotherMatch() {
        assertRejected(request(FIRST_SET_ID, IVAN_IN_OTHER_MATCH_ID, null, ATTACK, POINT, 1_000),
                BusinessRuleException.class, "Участник с ID 40 не е от състава на този мач.");
    }

    @Test
    void rejectsActionWithoutPlayer() {
        assertRejected(request(FIRST_SET_ID, null, null, ATTACK, POINT, 1_000), BusinessRuleException.class,
                "Действие ATTACK трябва да има играч.");
    }

    @Test
    void rejectsTeamOnActionOfAPlayer() {
        assertRejected(request(FIRST_SET_ID, IVAN_ID, PLOVDIV_ID, ATTACK, POINT, 1_000), BusinessRuleException.class,
                "Отбор се посочва само при грешка на противника.");
    }

    @Test
    void rejectsOpponentErrorWithPlayer() {
        assertRejected(request(FIRST_SET_ID, IVAN_ID, null, OPPONENT_ERROR, POINT, 1_000), BusinessRuleException.class,
                "Грешката на противника се записва без играч.");
    }

    @Test
    void rejectsOpponentErrorWithoutTeam() {
        assertRejected(request(FIRST_SET_ID, null, null, OPPONENT_ERROR, POINT, 1_000), BusinessRuleException.class,
                "При грешка на противника е нужен отборът, който печели точката.");
    }

    @Test
    void rejectsOpponentErrorForTeamNotInTheMatch() {
        assertRejected(request(FIRST_SET_ID, null, VARNA_ID, OPPONENT_ERROR, POINT, 1_000), BusinessRuleException.class,
                "Отбор Volley Varna не играе в този мач.");
    }

    @Test
    void rejectsOpponentErrorForMissingTeam() {
        assertRejected(request(FIRST_SET_ID, null, MISSING_ID, OPPONENT_ERROR, POINT, 1_000), NotFoundException.class,
                "Отбор с ID 999 не съществува.");
    }

    @Test
    void historyListsActiveActionsAsTheRepositoryOrdersThem() {
        Action serve = withId(Action.byPlayer(firstSet, ivan, SERVE, ACE, 5_000), 501);
        Action opponentError = withId(Action.opponentError(firstSet, plovdiv, 1_000), 502);
        when(matchRepository.existsById(MATCH_ID)).thenReturn(true);
        when(actionRepository.findByMatchSetMatchIdAndVoidedAtIsNullOrderByIdAsc(MATCH_ID))
                .thenReturn(List.of(serve, opponentError));

        assertThat(actionService.findActive(MATCH_ID))
                .extracting(ActionResponse::id, ActionResponse::matchPlayerId, ActionResponse::teamId,
                        ActionResponse::type, ActionResponse::videoTimeMs)
                .containsExactly(
                        tuple(501L, IVAN_ID, null, SERVE, 5_000L),
                        tuple(502L, null, PLOVDIV_ID, OPPONENT_ERROR, 1_000L));
    }

    @Test
    void historyOfFinalizedMatchCanStillBeRead() {
        match.finalizeAnalysis();
        when(matchRepository.existsById(MATCH_ID)).thenReturn(true);
        when(actionRepository.findByMatchSetMatchIdAndVoidedAtIsNullOrderByIdAsc(MATCH_ID)).thenReturn(List.of());

        assertThat(actionService.findActive(MATCH_ID)).isEmpty();
    }

    @Test
    void historyOfMissingMatchIs404() {
        assertThatThrownBy(() -> actionService.findActive(MISSING_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Мач с ID 999 не съществува.");
        verify(actionRepository, never()).findByMatchSetMatchIdAndVoidedAtIsNullOrderByIdAsc(any());
    }

    // Undo (task 4.1)

    @Test
    void actionToUndoIsTheLastEnteredActiveOne() {
        Action lastEntered = withId(Action.byPlayer(firstSet, ivan, SERVE, ACE, 1_000), 502);
        when(actionRepository.findFirstByMatchSetMatchIdAndVoidedAtIsNullOrderByIdDesc(MATCH_ID))
                .thenReturn(Optional.of(lastEntered));

        assertThat(actionService.findActionToUndo(MATCH_ID).id()).isEqualTo(502L);
    }

    @Test
    void nothingToUndoIs409() {
        when(actionRepository.findFirstByMatchSetMatchIdAndVoidedAtIsNullOrderByIdDesc(MATCH_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> actionService.findActionToUndo(MATCH_ID))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Няма действие за отмяна.");
    }

    @Test
    void undoInFinalizedMatchIs409AndTheHistoryIsNotEvenRead() {
        match.finalizeAnalysis();

        assertThatThrownBy(() -> actionService.findActionToUndo(MATCH_ID))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Отмяна е възможна само в мач в състояние ACTIVE, а мачът е FINALIZED.");
        verify(actionRepository, never()).findFirstByMatchSetMatchIdAndVoidedAtIsNullOrderByIdDesc(any());
    }

    @Test
    void undoInMissingMatchIs404() {
        assertThatThrownBy(() -> actionService.findActionToUndo(MISSING_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Мач с ID 999 не съществува.");
    }

    @Test
    void voidActionMarksExactlyThatAction() {
        Action action = withId(Action.byPlayer(firstSet, ivan, ATTACK, POINT, 1_000), 501);
        when(actionRepository.findById(501L)).thenReturn(Optional.of(action));

        ActionResponse response = actionService.voidAction(MATCH_ID, 501L);

        assertThat(action.isVoided()).isTrue();
        assertThat(response.id()).isEqualTo(501L);
        assertThat(response.voidedAt()).isEqualTo(action.getVoidedAt());
        verify(actionRepository, never()).delete(any());
    }

    @Test
    void voidActionInFinalizedMatchIs409AndTheActionStaysActive() {
        Action action = withId(Action.byPlayer(firstSet, ivan, ATTACK, POINT, 1_000), 501);
        lenient().when(actionRepository.findById(501L)).thenReturn(Optional.of(action));
        match.finalizeAnalysis();

        assertThatThrownBy(() -> actionService.voidAction(MATCH_ID, 501L))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Отмяна е възможна само в мач в състояние ACTIVE, а мачът е FINALIZED.");
        assertThat(action.isVoided()).isFalse();
    }

    @Test
    void voidActionOfAnotherMatchIs400AndTheActionStaysActive() {
        Action action = withId(Action.byPlayer(otherMatchSet, ivanInOtherMatch, ATTACK, POINT, 1_000), 503);
        when(actionRepository.findById(503L)).thenReturn(Optional.of(action));

        assertThatThrownBy(() -> actionService.voidAction(MATCH_ID, 503L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Действие с ID 503 не е от този мач.");
        assertThat(action.isVoided()).isFalse();
    }

    @Test
    void voidActionTwiceIs409() {
        Action action = withId(Action.byPlayer(firstSet, ivan, ATTACK, POINT, 1_000), 501);
        when(actionRepository.findById(501L)).thenReturn(Optional.of(action));
        actionService.voidAction(MATCH_ID, 501L);

        assertThatThrownBy(() -> actionService.voidAction(MATCH_ID, 501L))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Действие с ID 501 вече е отменено.");
    }

    @Test
    void voidMissingActionIs404() {
        assertThatThrownBy(() -> actionService.voidAction(MATCH_ID, MISSING_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Действие с ID 999 не съществува.");
    }

    @Test
    void voidActionInMissingMatchIs404() {
        assertThatThrownBy(() -> actionService.voidAction(MISSING_ID, 501L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Мач с ID 999 не съществува.");
        verify(actionRepository, never()).findById(any());
    }

    private void assertRejected(ActionRequest request, Class<? extends RuntimeException> errorType, String message) {
        assertThatThrownBy(() -> actionService.record(MATCH_ID, request))
                .isInstanceOf(errorType)
                .hasMessage(message);
        verify(actionRepository, never()).save(any());
    }

    private Action savedAction() {
        ArgumentCaptor<Action> captor = ArgumentCaptor.forClass(Action.class);
        verify(actionRepository).save(captor.capture());
        return captor.getValue();
    }

    private static ActionRequest request(Long setId, Long matchPlayerId, Long teamId, ActionType type,
                                         Outcome outcome, long videoTimeMs) {
        return new ActionRequest(setId, matchPlayerId, teamId, type, outcome, videoTimeMs);
    }
}
