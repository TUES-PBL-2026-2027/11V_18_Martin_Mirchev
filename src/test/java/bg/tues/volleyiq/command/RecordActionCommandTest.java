package bg.tues.volleyiq.command;

import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.InvalidStateException;
import bg.tues.volleyiq.service.ActionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static bg.tues.volleyiq.model.ActionType.ATTACK;
import static bg.tues.volleyiq.model.Outcome.POINT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The life of one command: new, executed, undone. The rules themselves are in the mocked {@link ActionService}. */
@ExtendWith(MockitoExtension.class)
class RecordActionCommandTest {

    private static final long MATCH_ID = 100;
    private static final Instant RECORDED = Instant.parse("2026-12-18T10:00:00Z");
    private static final Instant VOIDED = Instant.parse("2026-12-18T10:00:05Z");

    private final ActionRequest request = new ActionRequest(10L, 30L, null, ATTACK, POINT, 61_250L);

    @Mock
    private ActionService actionService;

    @Test
    void executeRecordsThroughTheServiceAndKeepsTheSavedAction() {
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(501));
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);

        command.execute();

        assertThat(command.getAction().id()).isEqualTo(501L);
        verify(actionService).record(MATCH_ID, request);
    }

    @Test
    void newCommandHasNoActionAndHasNotTouchedTheService() {
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);

        assertThat(command.getAction()).isNull();
        verifyNoInteractions(actionService);
    }

    @Test
    void undoCancelsExactlyTheActionThisCommandRecorded() {
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(501));
        when(actionService.voidAction(MATCH_ID, 501L)).thenReturn(voided(501));
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);
        command.execute();

        command.undo();

        verify(actionService).voidAction(MATCH_ID, 501L);
        assertThat(command.getAction().voidedAt()).isEqualTo(VOIDED);
    }

    @Test
    void undoBeforeExecuteIsRejectedAndTheServiceIsNotCalled() {
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);

        assertThatThrownBy(command::undo)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The command is not executed, so there is nothing to undo.");
        verifyNoInteractions(actionService);
    }

    @Test
    void executeTwiceIsRejectedAndRecordsOnlyOnce() {
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(501));
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);
        command.execute();

        assertThatThrownBy(command::execute)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The command is already executed.");
        verify(actionService, times(1)).record(any(), any());
    }

    @Test
    void undoTwiceIsRejectedAndVoidsOnlyOnce() {
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(501));
        when(actionService.voidAction(MATCH_ID, 501L)).thenReturn(voided(501));
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);
        command.execute();
        command.undo();

        assertThatThrownBy(command::undo)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The command is already undone.");
        verify(actionService, times(1)).voidAction(any(), any());
    }

    @Test
    void executeAfterUndoIsRejected() {
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(501));
        when(actionService.voidAction(MATCH_ID, 501L)).thenReturn(voided(501));
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);
        command.execute();
        command.undo();

        // No Redo: an undone command stays undone.
        assertThatThrownBy(command::execute).isInstanceOf(IllegalStateException.class);
        verify(actionService, times(1)).record(any(), any());
    }

    @Test
    void rejectedRecordLeavesTheCommandNotExecuted() {
        BusinessRuleException rejection = new BusinessRuleException("Резултат POINT не е допустим за действие SERVE.");
        when(actionService.record(MATCH_ID, request)).thenThrow(rejection);
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);

        assertThatThrownBy(command::execute).isSameAs(rejection);
        assertThat(command.getAction()).isNull();
        assertThatThrownBy(command::undo).isInstanceOf(IllegalStateException.class);
        verify(actionService, never()).voidAction(any(), anyLong());
    }

    @Test
    void rejectedUndoLeavesTheActionActive() {
        InvalidStateException rejection =
                new InvalidStateException("Отмяна е възможна само в мач в състояние ACTIVE, а мачът е FINALIZED.");
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(501));
        when(actionService.voidAction(MATCH_ID, 501L)).thenThrow(rejection);
        RecordActionCommand command = new RecordActionCommand(actionService, MATCH_ID, request);
        command.execute();

        assertThatThrownBy(command::undo).isSameAs(rejection);
        assertThat(command.getAction().id()).isEqualTo(501L);
        assertThat(command.getAction().voidedAt()).isNull();
    }

    @Test
    void restoredCommandUndoesTheSavedActionWithoutRecordingAgain() {
        when(actionService.voidAction(MATCH_ID, 777L)).thenReturn(voided(777));
        RecordActionCommand command = RecordActionCommand.restore(actionService, MATCH_ID, saved(777));

        command.undo();

        verify(actionService).voidAction(MATCH_ID, 777L);
        verify(actionService, never()).record(any(), any());
        assertThat(command.getAction().voidedAt()).isEqualTo(VOIDED);
    }

    @Test
    void restoredCommandCannotBeExecutedAgain() {
        RecordActionCommand command = RecordActionCommand.restore(actionService, MATCH_ID, saved(777));

        assertThatThrownBy(command::execute)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The command is already executed.");
        verifyNoInteractions(actionService);
    }

    @Test
    void anUndoneActionCannotBeRestored() {
        assertThatThrownBy(() -> RecordActionCommand.restore(actionService, MATCH_ID, voided(777)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Action 777 is already undone.");
    }

    @Test
    void restoreNeedsTheSavedAction() {
        assertThatThrownBy(() -> RecordActionCommand.restore(actionService, MATCH_ID, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void commandNeedsTheServiceAndTheMatch() {
        assertThatThrownBy(() -> new RecordActionCommand(null, MATCH_ID, request))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RecordActionCommand(actionService, null, request))
                .isInstanceOf(NullPointerException.class);
    }

    private static ActionResponse saved(long id) {
        return new ActionResponse(id, 10L, 30L, null, ATTACK, POINT, 61_250L, RECORDED, null);
    }

    private static ActionResponse voided(long id) {
        return new ActionResponse(id, 10L, 30L, null, ATTACK, POINT, 61_250L, RECORDED, VOIDED);
    }
}
