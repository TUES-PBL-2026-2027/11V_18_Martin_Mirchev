package bg.tues.volleyiq.model;

import bg.tues.volleyiq.exception.InvalidStateException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Every allowed and every rejected status transition. Plain Java: no Spring and no database. */
class MatchTest {

    @Test
    void newMatchIsDraft() {
        assertThat(newMatch().getStatus()).isEqualTo(MatchStatus.DRAFT);
    }

    @Test
    void draftCanBeStarted() {
        Match match = newMatch();

        match.startAnalysis();

        assertThat(match.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    }

    @Test
    void activeCanBeFinalized() {
        Match match = activeMatch();

        match.finalizeAnalysis();

        assertThat(match.getStatus()).isEqualTo(MatchStatus.FINALIZED);
    }

    @Test
    void draftCannotBeFinalized() {
        Match match = newMatch();

        assertThatThrownBy(match::finalizeAnalysis)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Само мач в състояние ACTIVE може да бъде приключен, а мачът е DRAFT.");
        assertThat(match.getStatus()).isEqualTo(MatchStatus.DRAFT);
    }

    @Test
    void activeCannotBeStartedAgain() {
        Match match = activeMatch();

        assertThatThrownBy(match::startAnalysis)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Анализът може да започне само на мач в състояние DRAFT, а мачът е ACTIVE.");
        assertThat(match.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    }

    @Test
    void finalizedCannotBeStarted() {
        Match match = finalizedMatch();

        assertThatThrownBy(match::startAnalysis).isInstanceOf(InvalidStateException.class);
        assertThat(match.getStatus()).isEqualTo(MatchStatus.FINALIZED);
    }

    @Test
    void finalizedCannotBeFinalizedAgain() {
        Match match = finalizedMatch();

        assertThatThrownBy(match::finalizeAnalysis).isInstanceOf(InvalidStateException.class);
        assertThat(match.getStatus()).isEqualTo(MatchStatus.FINALIZED);
    }

    @Test
    void setsCanBeAddedToDraftAndActiveMatch() {
        newMatch().ensureSetsCanBeAdded();
        activeMatch().ensureSetsCanBeAdded();
    }

    @Test
    void setsCannotBeAddedToFinalizedMatch() {
        assertThatThrownBy(finalizedMatch()::ensureSetsCanBeAdded)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Мачът е приключен и не може да се добавят геймове.");
    }

    @Test
    void actionsCanBeRecordedInActiveMatch() {
        activeMatch().ensureActionsCanBeRecorded();
    }

    @Test
    void actionsCannotBeRecordedInDraftMatch() {
        assertThatThrownBy(newMatch()::ensureActionsCanBeRecorded)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Действия се записват само в мач в състояние ACTIVE, а мачът е DRAFT.");
    }

    @Test
    void actionsCannotBeRecordedInFinalizedMatch() {
        assertThatThrownBy(finalizedMatch()::ensureActionsCanBeRecorded)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Действия се записват само в мач в състояние ACTIVE, а мачът е FINALIZED.");
    }

    @Test
    void actionsCanBeUndoneInActiveMatch() {
        activeMatch().ensureActionsCanBeUndone();
    }

    @Test
    void actionsCannotBeUndoneInDraftMatch() {
        assertThatThrownBy(newMatch()::ensureActionsCanBeUndone)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Отмяна е възможна само в мач в състояние ACTIVE, а мачът е DRAFT.");
    }

    @Test
    void actionsCannotBeUndoneInFinalizedMatch() {
        assertThatThrownBy(finalizedMatch()::ensureActionsCanBeUndone)
                .isInstanceOf(InvalidStateException.class)
                .hasMessage("Отмяна е възможна само в мач в състояние ACTIVE, а мачът е FINALIZED.");
    }

    private static Match newMatch() {
        return new Match(new Team("Volley Sofia"), new Team("Volley Plovdiv"), LocalDate.of(2026, 12, 12), null);
    }

    private static Match activeMatch() {
        Match match = newMatch();
        match.startAnalysis();
        return match;
    }

    private static Match finalizedMatch() {
        Match match = activeMatch();
        match.finalizeAnalysis();
        return match;
    }
}
