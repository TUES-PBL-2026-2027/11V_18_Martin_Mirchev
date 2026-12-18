package bg.tues.volleyiq.model;

import bg.tues.volleyiq.exception.InvalidStateException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static bg.tues.volleyiq.TestEntities.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The two shapes of an action and marking it as undone. Plain Java: no Spring and no database. */
class ActionTest {

    private final Team sofia = withId(new Team("Volley Sofia"), 1);
    private final Team plovdiv = withId(new Team("Volley Plovdiv"), 2);
    private final Match match = new Match(sofia, plovdiv, LocalDate.of(2026, 12, 18), null);
    private final MatchSet set = new MatchSet(match, 1);
    private final MatchPlayer ivan =
            new MatchPlayer(match, new Player("Ivan Petrov", PlayerPosition.SETTER, sofia), sofia, 7);

    @Test
    void actionOfAPlayerHasThePlayerAndNoTeam() {
        Instant before = Instant.now();

        Action action = Action.byPlayer(set, ivan, ActionType.ATTACK, Outcome.BLOCKED, 61_250);

        assertThat(action.getMatchSet()).isSameAs(set);
        assertThat(action.getMatchPlayer()).isSameAs(ivan);
        assertThat(action.getTeam()).isNull();
        assertThat(action.getType()).isEqualTo(ActionType.ATTACK);
        assertThat(action.getOutcome()).isEqualTo(Outcome.BLOCKED);
        assertThat(action.getVideoTimeMs()).isEqualTo(61_250);
        assertThat(action.getRecordedAt()).isBetween(before, Instant.now());
    }

    @Test
    void opponentErrorHasTheTeamNoPlayerAndAlwaysAPoint() {
        Action action = Action.opponentError(set, plovdiv, 4_000);

        assertThat(action.getMatchPlayer()).isNull();
        assertThat(action.getTeam()).isSameAs(plovdiv);
        assertThat(action.getType()).isEqualTo(ActionType.OPPONENT_ERROR);
        assertThat(action.getOutcome()).isEqualTo(Outcome.POINT);
    }

    @Test
    void newActionIsActive() {
        Action action = Action.byPlayer(set, ivan, ActionType.SERVE, Outcome.ACE, 1_000);

        assertThat(action.isVoided()).isFalse();
        assertThat(action.getVoidedAt()).isNull();
    }

    @Test
    void markVoidedRecordsTheMomentOfTheUndo() {
        Action action = Action.byPlayer(set, ivan, ActionType.SERVE, Outcome.ACE, 1_000);
        Instant before = Instant.now();

        action.markVoided();

        assertThat(action.isVoided()).isTrue();
        assertThat(action.getVoidedAt()).isBetween(before, Instant.now());
    }

    @Test
    void anActionCannotBeUndoneTwice() {
        Action action = withId(Action.byPlayer(set, ivan, ActionType.SERVE, Outcome.ACE, 1_000), 5);
        action.markVoided();
        Instant firstUndo = action.getVoidedAt();

        assertThatThrownBy(action::markVoided)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Действие с ID 5 вече е отменено.");
        assertThat(action.getVoidedAt()).isEqualTo(firstUndo);
    }
}
