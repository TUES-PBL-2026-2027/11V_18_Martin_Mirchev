package bg.tues.volleyiq.command;

import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.InvalidStateException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.service.ActionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static bg.tues.volleyiq.model.ActionType.SERVE;
import static bg.tues.volleyiq.model.Outcome.ACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The invoker keeps no history in memory: on every Undo it asks {@link ActionService} (the database)
 * which action is last. The service is mocked here.
 */
@ExtendWith(MockitoExtension.class)
class CommandInvokerTest {

    private static final long MATCH_ID = 100;
    private static final Instant RECORDED = Instant.parse("2026-12-18T10:00:00Z");
    private static final Instant VOIDED = Instant.parse("2026-12-18T10:00:05Z");

    private final ActionRequest request = new ActionRequest(10L, 30L, null, SERVE, ACE, 5_000L);

    @Mock
    private ActionService actionService;

    @Test
    void recordSavesTheActionThroughACommand() {
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(501));

        ActionResponse response = new CommandInvoker(actionService).record(MATCH_ID, request);

        assertThat(response.id()).isEqualTo(501L);
        verify(actionService).record(MATCH_ID, request);
    }

    @Test
    void rejectedRecordReachesTheCaller() {
        BusinessRuleException rejection = new BusinessRuleException("Резултат POINT не е допустим за действие SERVE.");
        when(actionService.record(MATCH_ID, request)).thenThrow(rejection);

        assertThatThrownBy(() -> new CommandInvoker(actionService).record(MATCH_ID, request)).isSameAs(rejection);
    }

    @Test
    void undoVoidsTheActionTheDatabaseSaysIsLast() {
        when(actionService.findActionToUndo(MATCH_ID)).thenReturn(saved(502));
        when(actionService.voidAction(MATCH_ID, 502L)).thenReturn(voided(502));

        ActionResponse response = new CommandInvoker(actionService).undoLast(MATCH_ID);

        assertThat(response.id()).isEqualTo(502L);
        assertThat(response.voidedAt()).isEqualTo(VOIDED);
        verify(actionService).voidAction(MATCH_ID, 502L);
    }

    @Test
    void aNewInvokerThatRecordedNothingStillUndoes() {
        // As after a restart: this instance has never seen the action it undoes.
        when(actionService.findActionToUndo(MATCH_ID)).thenReturn(saved(502));
        when(actionService.voidAction(MATCH_ID, 502L)).thenReturn(voided(502));

        new CommandInvoker(actionService).undoLast(MATCH_ID);

        verify(actionService).voidAction(MATCH_ID, 502L);
        verify(actionService, never()).record(any(), any());
    }

    @Test
    void undoFollowsTheDatabaseNotWhatThisInvokerRecorded() {
        CommandInvoker invoker = new CommandInvoker(actionService);
        when(actionService.record(MATCH_ID, request)).thenReturn(saved(600));
        // Another tab entered action 601 after this invoker recorded 600: 601 is the last one.
        when(actionService.findActionToUndo(MATCH_ID)).thenReturn(saved(601));
        when(actionService.voidAction(MATCH_ID, 601L)).thenReturn(voided(601));
        invoker.record(MATCH_ID, request);

        invoker.undoLast(MATCH_ID);

        verify(actionService).voidAction(MATCH_ID, 601L);
        verify(actionService, never()).voidAction(MATCH_ID, 600L);
    }

    @Test
    void everyUndoAsksTheDatabaseAgain() {
        when(actionService.findActionToUndo(MATCH_ID)).thenReturn(saved(502), saved(501));
        when(actionService.voidAction(MATCH_ID, 502L)).thenReturn(voided(502));
        when(actionService.voidAction(MATCH_ID, 501L)).thenReturn(voided(501));
        CommandInvoker invoker = new CommandInvoker(actionService);

        invoker.undoLast(MATCH_ID);
        invoker.undoLast(MATCH_ID);

        InOrder order = inOrder(actionService);
        order.verify(actionService).findActionToUndo(MATCH_ID);
        order.verify(actionService).voidAction(MATCH_ID, 502L);
        order.verify(actionService).findActionToUndo(MATCH_ID);
        order.verify(actionService).voidAction(MATCH_ID, 501L);
        verify(actionService, times(2)).findActionToUndo(MATCH_ID);
    }

    @Test
    void emptyHistoryReachesTheCallerAndNothingIsVoided() {
        InvalidStateException nothingLeft = new InvalidStateException("Няма действие за отмяна.");
        when(actionService.findActionToUndo(MATCH_ID)).thenThrow(nothingLeft);

        assertThatThrownBy(() -> new CommandInvoker(actionService).undoLast(MATCH_ID)).isSameAs(nothingLeft);
        verify(actionService, never()).voidAction(any(), any());
    }

    @Test
    void missingMatchReachesTheCallerAndNothingIsVoided() {
        NotFoundException missing = new NotFoundException("Мач", 999L);
        when(actionService.findActionToUndo(999L)).thenThrow(missing);

        assertThatThrownBy(() -> new CommandInvoker(actionService).undoLast(999L)).isSameAs(missing);
        verify(actionService, never()).voidAction(any(), any());
    }

    @Test
    void rejectedVoidReachesTheCaller() {
        // The action found was undone by someone else in the meantime.
        InvalidStateException alreadyUndone = new InvalidStateException("Действие с ID 502 вече е отменено.");
        when(actionService.findActionToUndo(MATCH_ID)).thenReturn(saved(502));
        when(actionService.voidAction(MATCH_ID, 502L)).thenThrow(alreadyUndone);

        assertThatThrownBy(() -> new CommandInvoker(actionService).undoLast(MATCH_ID)).isSameAs(alreadyUndone);
    }

    private static ActionResponse saved(long id) {
        return new ActionResponse(id, 10L, 30L, null, SERVE, ACE, 5_000L, RECORDED, null);
    }

    private static ActionResponse voided(long id) {
        return new ActionResponse(id, 10L, 30L, null, SERVE, ACE, 5_000L, RECORDED, VOIDED);
    }
}
