package bg.tues.volleyiq.command;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.dto.MatchDetailsResponse;
import bg.tues.volleyiq.dto.MatchPlayerRequest;
import bg.tues.volleyiq.dto.MatchRequest;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.InvalidStateException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.ActionType;
import bg.tues.volleyiq.model.Outcome;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.PlayerRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import bg.tues.volleyiq.service.ActionService;
import bg.tues.volleyiq.service.MatchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static bg.tues.volleyiq.model.ActionType.ATTACK;
import static bg.tues.volleyiq.model.ActionType.RECEPTION;
import static bg.tues.volleyiq.model.ActionType.SERVE;
import static bg.tues.volleyiq.model.Outcome.ACE;
import static bg.tues.volleyiq.model.Outcome.GOOD;
import static bg.tues.volleyiq.model.Outcome.POINT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Undo from the invoker down to PostgreSQL. The test itself is not transactional,
 * so every record and every undo is really committed, and the result is read back from the table.
 * Each test works in its own new match.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CommandInvokerIntegrationTest {

    @Autowired
    private CommandInvoker invoker;

    @Autowired
    private ActionService actionService;

    @Autowired
    private MatchService matchService;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Team sofia;
    private Team plovdiv;
    private Player ivan;
    private Player georgi;

    @BeforeEach
    void createTeamsAndPlayers() {
        sofia = teamRepository.save(new Team("Volley Sofia"));
        plovdiv = teamRepository.save(new Team("Volley Plovdiv"));
        ivan = playerRepository.save(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia));
        georgi = playerRepository.save(new Player("Georgi Ivanov", PlayerPosition.OPPOSITE, plovdiv));
    }

    @Test
    void undoWalksBackInEntryOrderNotVideoOrder() {
        MatchDetailsResponse match = activeMatch();
        long serve = record(match, SERVE, ACE, 9_000).id();
        long attack = record(match, ATTACK, POINT, 1_000).id();
        long reception = record(match, RECEPTION, GOOD, 5_000).id();

        List<Long> undone = List.of(
                invoker.undoLast(match.id()).id(),
                invoker.undoLast(match.id()).id(),
                invoker.undoLast(match.id()).id());

        assertThat(undone).containsExactly(reception, attack, serve);
        assertThatThrownBy(() -> invoker.undoLast(match.id()))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Няма действие за отмяна.");
        assertThat(actionService.findActive(match.id())).isEmpty();
        // Nothing was deleted: all three rows are still there, each with the moment it was undone.
        assertThat(rowCount(match)).isEqualTo(3);
        assertThat(voidedRowCount(match)).isEqualTo(3);
    }

    @Test
    void undoneActionLeavesTheHistoryButStaysInTheDatabase() {
        MatchDetailsResponse match = activeMatch();
        ActionResponse kept = record(match, SERVE, ACE, 1_000);
        ActionResponse mistake = record(match, ATTACK, POINT, 2_000);

        ActionResponse undone = invoker.undoLast(match.id());

        assertThat(undone.id()).isEqualTo(mistake.id());
        assertThat(undone.voidedAt()).isNotNull();
        assertThat(actionService.findActive(match.id())).extracting(ActionResponse::id).containsExactly(kept.id());
        assertThat(isVoidedInTable(mistake.id())).isTrue();
        assertThat(isVoidedInTable(kept.id())).isFalse();
        assertThat(rowCount(match)).isEqualTo(2);
    }

    @Test
    void aNewInvokerUndoesWhatWasRecordedBefore() {
        MatchDetailsResponse match = activeMatch();
        record(match, SERVE, ACE, 1_000);
        ActionResponse last = record(match, ATTACK, POINT, 2_000);

        // A new instance has an empty memory, as the application has after a restart.
        ActionResponse undone = new CommandInvoker(actionService).undoLast(match.id());

        assertThat(undone.id()).isEqualTo(last.id());
        assertThat(isVoidedInTable(last.id())).isTrue();
    }

    @Test
    void recordAndUndoCanTakeTurns() {
        MatchDetailsResponse match = activeMatch();
        ActionResponse first = record(match, SERVE, ACE, 1_000);
        invoker.undoLast(match.id());
        ActionResponse second = record(match, ATTACK, POINT, 2_000);
        ActionResponse third = record(match, RECEPTION, GOOD, 3_000);

        assertThat(invoker.undoLast(match.id()).id()).isEqualTo(third.id());
        assertThat(actionService.findActive(match.id())).extracting(ActionResponse::id).containsExactly(second.id());
        assertThat(isVoidedInTable(first.id())).isTrue();
    }

    @Test
    void undoTouchesOnlyItsOwnMatch() {
        MatchDetailsResponse match = activeMatch();
        MatchDetailsResponse otherMatch = activeMatch();
        ActionResponse ours = record(match, SERVE, ACE, 1_000);
        // The newest row of all, but in the other match.
        ActionResponse theirs = record(otherMatch, ATTACK, POINT, 2_000);

        assertThat(invoker.undoLast(match.id()).id()).isEqualTo(ours.id());
        assertThat(isVoidedInTable(theirs.id())).isFalse();
        assertThat(actionService.findActive(otherMatch.id())).extracting(ActionResponse::id).containsExactly(theirs.id());
    }

    @Test
    void undoInFinalizedMatchIs409AndTheActionStaysActive() {
        MatchDetailsResponse match = activeMatch();
        ActionResponse action = record(match, SERVE, ACE, 1_000);
        matchService.finalizeAnalysis(match.id());

        assertThatThrownBy(() -> invoker.undoLast(match.id()))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Отмяна е възможна само в мач в състояние ACTIVE, а мачът е FINALIZED.");
        assertThat(isVoidedInTable(action.id())).isFalse();
    }

    @Test
    void undoInDraftMatchIs409() {
        MatchDetailsResponse draft = newMatch();

        assertThatThrownBy(() -> invoker.undoLast(draft.id()))
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Отмяна е възможна само в мач в състояние ACTIVE, а мачът е DRAFT.");
    }

    @Test
    void undoInMissingMatchIs404() {
        assertThatThrownBy(() -> invoker.undoLast(Long.MAX_VALUE))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Мач с ID %d не съществува.".formatted(Long.MAX_VALUE));
    }

    @Test
    void rejectedRecordThroughTheInvokerLeavesNoRow() {
        MatchDetailsResponse match = activeMatch();
        ActionRequest notAllowed = new ActionRequest(match.sets().getFirst().id(), rosterIdOf(match, ivan),
                null, SERVE, POINT, 1_000L);

        assertThatThrownBy(() -> invoker.record(match.id(), notAllowed))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Резултат POINT не е допустим за действие SERVE.");
        assertThat(rowCount(match)).isZero();
    }

    private MatchDetailsResponse newMatch() {
        return matchService.createMatch(new MatchRequest(sofia.getId(), plovdiv.getId(), LocalDate.of(2026, 12, 18),
                "final.mp4", 2, List.of(new MatchPlayerRequest(ivan.getId(), 7),
                new MatchPlayerRequest(georgi.getId(), 4))));
    }

    private MatchDetailsResponse activeMatch() {
        return matchService.startAnalysis(newMatch().id());
    }

    /** An action of Ivan Petrov in the first set. */
    private ActionResponse record(MatchDetailsResponse match, ActionType type, Outcome outcome, long videoTimeMs) {
        return invoker.record(match.id(), new ActionRequest(match.sets().getFirst().id(), rosterIdOf(match, ivan),
                null, type, outcome, videoTimeMs));
    }

    private static Long rosterIdOf(MatchDetailsResponse match, Player player) {
        return match.players().stream()
                .filter(entry -> entry.playerId().equals(player.getId()))
                .findFirst()
                .orElseThrow()
                .id();
    }

    private long rowCount(MatchDetailsResponse match) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*) FROM actions a JOIN match_sets s ON s.id = a.set_id WHERE s.match_id = ?""",
                Long.class, match.id());
    }

    private long voidedRowCount(MatchDetailsResponse match) {
        return jdbcTemplate.queryForObject("""
                SELECT count(*) FROM actions a JOIN match_sets s ON s.id = a.set_id
                WHERE s.match_id = ? AND a.voided_at IS NOT NULL""", Long.class, match.id());
    }

    private boolean isVoidedInTable(long actionId) {
        return jdbcTemplate.queryForObject(
                "SELECT voided_at IS NOT NULL FROM actions WHERE id = ?", Boolean.class, actionId);
    }
}
