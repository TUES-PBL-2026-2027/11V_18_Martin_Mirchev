package bg.tues.volleyiq.command;

import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.service.ActionService;
import org.springframework.stereotype.Service;

/**
 * Runs the commands that change the match history: every record and every undo goes through here.
 * <p>
 * The invoker has no history of its own. The usual Command invoker keeps a stack of executed commands, but a stack
 * in memory is lost on restart. Here the stack is the actions table: on Undo the invoker asks the database which
 * active action was entered last and rebuilds the command that recorded it.
 */
@Service
public class CommandInvoker {

    private final ActionService actionService;

    public CommandInvoker(ActionService actionService) {
        this.actionService = actionService;
    }

    /** Records an action through a {@link RecordActionCommand}. The errors are those of {@link ActionService#record}. */
    public ActionResponse record(Long matchId, ActionRequest request) {
        RecordActionCommand command = new RecordActionCommand(actionService, matchId, request);
        command.execute();
        return command.getAction();
    }

    /**
     * Undoes the active action of the match that was entered last and returns it, now with {@code voidedAt}.
     * The errors are those of {@link ActionService#findActionToUndo} and {@link ActionService#voidAction}:
     * {@code 404} for a missing match, {@code 409} for an inactive match or an empty history.
     */
    public ActionResponse undoLast(Long matchId) {
        RecordActionCommand command =
                RecordActionCommand.restore(actionService, matchId, actionService.findActionToUndo(matchId));
        command.undo();
        return command.getAction();
    }
}
