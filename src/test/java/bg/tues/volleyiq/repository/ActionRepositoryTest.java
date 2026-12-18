package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.model.Action;
import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchPlayer;
import bg.tues.volleyiq.model.MatchSet;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.model.Team;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static bg.tues.volleyiq.DatabaseErrors.CHECK_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.sqlStateOf;
import static bg.tues.volleyiq.model.ActionType.ATTACK;
import static bg.tues.volleyiq.model.ActionType.OPPONENT_ERROR;
import static bg.tues.volleyiq.model.ActionType.RECEPTION;
import static bg.tues.volleyiq.model.ActionType.SERVE;
import static bg.tues.volleyiq.model.Outcome.ACE;
import static bg.tues.volleyiq.model.Outcome.BLOCKED;
import static bg.tues.volleyiq.model.Outcome.GOOD;
import static bg.tues.volleyiq.model.Outcome.POINT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

/**
 * Actions of a match: saving, entry order, undone actions, the action Undo cancels and the database checks,
 * against Testcontainers PostgreSQL.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class ActionRepositoryTest {

    private static final String INSERT_ACTION = "INSERT INTO actions"
            + " (set_id, match_player_id, team_id, type, outcome, video_time_ms, recorded_at)"
            + " VALUES (?, ?, ?, ?, ?, ?, now())";

    @Autowired
    private ActionRepository actionRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Team sofia;
    private Team plovdiv;
    private Player ivanPetrov;
    private Match match;
    private MatchSet firstSet;
    private MatchSet secondSet;
    private MatchPlayer ivan;
    private MatchPlayer asen;

    @BeforeEach
    void createMatchWithRoster() {
        sofia = entityManager.persist(new Team("Volley Sofia"));
        plovdiv = entityManager.persist(new Team("Volley Plovdiv"));
        ivanPetrov = entityManager.persist(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia));
        Player asenDimitrov = entityManager.persist(new Player("Asen Dimitrov", PlayerPosition.OUTSIDE_HITTER, sofia));
        match = entityManager.persist(new Match(sofia, plovdiv, LocalDate.of(2026, 12, 12), "final.mp4"));
        firstSet = entityManager.persist(new MatchSet(match, 1));
        secondSet = entityManager.persist(new MatchSet(match, 2));
        ivan = entityManager.persist(new MatchPlayer(match, ivanPetrov, sofia, 7));
        asen = entityManager.persist(new MatchPlayer(match, asenDimitrov, sofia, 10));
        entityManager.flush();
    }

    @Test
    void returnsActionsInEntryOrderNotVideoOrder() {
        Action serve = actionRepository.save(Action.byPlayer(firstSet, ivan, SERVE, ACE, 5_000));
        Action attack = actionRepository.save(Action.byPlayer(secondSet, asen, ATTACK, POINT, 1_000));
        // Entered last, but earlier in the video than the serve.
        Action reception = actionRepository.save(Action.byPlayer(firstSet, asen, RECEPTION, GOOD, 3_000));
        entityManager.flush();
        entityManager.clear();

        assertThat(activeActions())
                .extracting(Action::getId)
                .containsExactly(serve.getId(), attack.getId(), reception.getId());
    }

    @Test
    void keepsPlayerOrTeamTypeResultAndTimes() {
        actionRepository.save(Action.byPlayer(secondSet, asen, ATTACK, BLOCKED, 61_250));
        actionRepository.save(Action.opponentError(firstSet, plovdiv, 4_000));
        entityManager.flush();
        entityManager.clear();

        List<Action> actions = activeActions();

        assertThat(actions)
                .extracting(action -> action.getMatchSet().getSetNumber(), ActionRepositoryTest::playerName,
                        ActionRepositoryTest::teamName, Action::getType, Action::getOutcome, Action::getVideoTimeMs)
                .containsExactly(
                        tuple(2, "Asen Dimitrov", null, ATTACK, BLOCKED, 61_250L),
                        tuple(1, null, "Volley Plovdiv", OPPONENT_ERROR, POINT, 4_000L));
        assertThat(actions).allSatisfy(action -> {
            assertThat(action.getRecordedAt()).isNotNull();
            assertThat(action.getVoidedAt()).isNull();
        });
    }

    @Test
    void leavesOutUndoneActionsAndOtherMatches() {
        Action kept = actionRepository.save(Action.byPlayer(firstSet, ivan, SERVE, ACE, 1_000));
        Action undone = actionRepository.save(Action.byPlayer(firstSet, asen, ATTACK, POINT, 2_000));
        Match rematch = entityManager.persist(new Match(sofia, plovdiv, LocalDate.of(2026, 12, 19), null));
        MatchSet rematchSet = entityManager.persist(new MatchSet(rematch, 1));
        MatchPlayer ivanInRematch = entityManager.persist(new MatchPlayer(rematch, ivanPetrov, sofia, 7));
        Action otherMatch = actionRepository.save(Action.byPlayer(rematchSet, ivanInRematch, SERVE, ACE, 3_000));
        entityManager.flush();
        jdbcTemplate.update("UPDATE actions SET voided_at = now() WHERE id = ?", undone.getId());
        entityManager.clear();

        assertThat(activeActions()).extracting(Action::getId).containsExactly(kept.getId());
        assertThat(actionRepository.findByMatchSetMatchIdAndVoidedAtIsNullOrderByIdAsc(rematch.getId()))
                .extracting(Action::getId)
                .containsExactly(otherMatch.getId());
    }

    @Test
    void actionToUndoIsTheLastEnteredNotTheLatestInTheVideo() {
        actionRepository.save(Action.byPlayer(firstSet, ivan, SERVE, ACE, 5_000));
        // Entered last, but earlier in the video than the serve: this is the one Undo cancels.
        Action reception = actionRepository.save(Action.byPlayer(firstSet, asen, RECEPTION, GOOD, 3_000));
        entityManager.flush();
        entityManager.clear();

        assertThat(lastActive(match)).map(Action::getId).contains(reception.getId());
    }

    @Test
    void actionToUndoSkipsUndoneActionsAndOtherMatches() {
        Action kept = actionRepository.save(Action.byPlayer(firstSet, ivan, SERVE, ACE, 1_000));
        Action undone = actionRepository.save(Action.byPlayer(firstSet, asen, ATTACK, POINT, 2_000));
        Match rematch = entityManager.persist(new Match(sofia, plovdiv, LocalDate.of(2026, 12, 19), null));
        MatchSet rematchSet = entityManager.persist(new MatchSet(rematch, 1));
        MatchPlayer ivanInRematch = entityManager.persist(new MatchPlayer(rematch, ivanPetrov, sofia, 7));
        // The newest row of all, but in another match.
        Action otherMatch = actionRepository.save(Action.byPlayer(rematchSet, ivanInRematch, SERVE, ACE, 3_000));
        entityManager.flush();
        jdbcTemplate.update("UPDATE actions SET voided_at = now() WHERE id = ?", undone.getId());
        entityManager.clear();

        assertThat(lastActive(match)).map(Action::getId).contains(kept.getId());
        assertThat(lastActive(rematch)).map(Action::getId).contains(otherMatch.getId());
    }

    @Test
    void nothingToUndoWhenThereAreNoActiveActions() {
        Action undone = actionRepository.save(Action.byPlayer(firstSet, ivan, SERVE, ACE, 1_000));
        entityManager.flush();
        jdbcTemplate.update("UPDATE actions SET voided_at = now() WHERE id = ?", undone.getId());
        entityManager.clear();

        assertThat(lastActive(match)).isEmpty();
    }

    @Test
    void actionToUndoComesWithItsSetPlayerAndTeam() {
        actionRepository.save(Action.opponentError(secondSet, plovdiv, 4_000));
        entityManager.flush();
        entityManager.clear();

        Action action = lastActive(match).orElseThrow();
        entityManager.clear();

        // Read after the persistence context is closed: anything not fetched with the query would fail here.
        assertThat(action.getMatchSet().getSetNumber()).isEqualTo(2);
        assertThat(action.getTeam().getName()).isEqualTo("Volley Plovdiv");
        assertThat(action.getMatchPlayer()).isNull();
    }

    @Test
    void undoIsSavedAsTheMomentInVoidedAtAndTheRowStays() {
        Action action = actionRepository.save(Action.byPlayer(firstSet, ivan, SERVE, ACE, 1_000));
        entityManager.flush();
        entityManager.clear();

        actionRepository.findById(action.getId()).orElseThrow().markVoided();
        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT voided_at IS NOT NULL FROM actions WHERE id = ?", Boolean.class, action.getId()))
                .isTrue();
        assertThat(activeActions()).isEmpty();
        assertThat(lastActive(match)).isEmpty();
    }

    @Test
    void repeatedUndoWalksBackInEntryOrder() {
        Action serve = actionRepository.save(Action.byPlayer(firstSet, ivan, SERVE, ACE, 9_000));
        Action attack = actionRepository.save(Action.byPlayer(firstSet, asen, ATTACK, POINT, 1_000));
        Action reception = actionRepository.save(Action.byPlayer(firstSet, asen, RECEPTION, GOOD, 5_000));
        entityManager.flush();
        entityManager.clear();

        List<Long> undoneInOrder = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Action last = lastActive(match).orElseThrow();
            last.markVoided();
            entityManager.flush();
            entityManager.clear();
            undoneInOrder.add(last.getId());
        }

        assertThat(undoneInOrder).containsExactly(reception.getId(), attack.getId(), serve.getId());
        assertThat(lastActive(match)).isEmpty();
    }

    @Test
    void databaseRejectsNegativeVideoTime() {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_ACTION,
                firstSet.getId(), ivan.getId(), null, "SERVE", "ACE", -1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(CHECK_VIOLATION));
    }

    @Test
    void databaseAcceptsVideoTimeZero() {
        jdbcTemplate.update(INSERT_ACTION, firstSet.getId(), ivan.getId(), null, "SERVE", "ACE", 0);

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM actions WHERE video_time_ms = 0", Long.class))
                .isEqualTo(1);
    }

    @ParameterizedTest(name = "{0} with player: {1}, with team: {2}")
    @CsvSource({
            "ATTACK, false, false",
            "ATTACK, true, true",
            "ATTACK, false, true",
            "OPPONENT_ERROR, true, false",
            "OPPONENT_ERROR, false, false",
            "OPPONENT_ERROR, true, true"
    })
    void databaseRejectsWrongPlayerAndTeamCombination(String type, boolean withPlayer, boolean withTeam) {
        Long playerId = withPlayer ? ivan.getId() : null;
        Long teamId = withTeam ? sofia.getId() : null;

        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_ACTION,
                firstSet.getId(), playerId, teamId, type, "POINT", 1_000))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(CHECK_VIOLATION));
    }

    @Test
    void setAndPlayerColumnsAreIndexed() {
        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE tablename = 'actions'", String.class);

        assertThat(indexes).contains("actions_set_id_idx", "actions_match_player_id_idx");
    }

    private List<Action> activeActions() {
        return actionRepository.findByMatchSetMatchIdAndVoidedAtIsNullOrderByIdAsc(match.getId());
    }

    private Optional<Action> lastActive(Match ofMatch) {
        return actionRepository.findFirstByMatchSetMatchIdAndVoidedAtIsNullOrderByIdDesc(ofMatch.getId());
    }

    private static String playerName(Action action) {
        return action.getMatchPlayer() == null ? null : action.getMatchPlayer().getPlayer().getName();
    }

    private static String teamName(Action action) {
        return action.getTeam() == null ? null : action.getTeam().getName();
    }
}
