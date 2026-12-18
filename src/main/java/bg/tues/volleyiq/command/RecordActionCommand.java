package bg.tues.volleyiq.command;

import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.service.ActionService;

import java.util.Objects;

/**
 * Recording one action. {@link #execute()} saves it and keeps its ID; {@link #undo()} cancels exactly that action.
 * <p>
 * The rules stay in {@link ActionService}: the command only remembers which action it is about.
 * The life of a command is new, then executed, then undone. It never goes back: there is no Redo.
 */
public final class RecordActionCommand implements Command {

    private final ActionService actionService;
    private final Long matchId;
    /** What to record. Empty in a restored command, which was recorded before. */
    private final ActionRequest request;
    /** The saved action: empty until the command is executed. */
    private ActionResponse action;

    public RecordActionCommand(ActionService actionService, Long matchId, ActionRequest request) {
        this.actionService = Objects.requireNonNull(actionService, "actionService");
        this.matchId = Objects.requireNonNull(matchId, "matchId");
        this.request = request;
    }

    /**
     * A command that was executed earlier, possibly before a restart, rebuilt from the action it saved.
     * Only an active action can be restored: an undone one has nothing left to undo.
     */
    public static RecordActionCommand restore(ActionService actionService, Long matchId, ActionResponse savedAction) {
        Objects.requireNonNull(savedAction, "savedAction");
        if (savedAction.voidedAt() != null) {
            throw new IllegalArgumentException("Action " + savedAction.id() + " is already undone.");
        }
        RecordActionCommand command = new RecordActionCommand(actionService, matchId, null);
        command.action = savedAction;
        return command;
    }

    @Override
    public void execute() {
        if (action != null) {
            throw new IllegalStateException("The command is already executed.");
        }
        Objects.requireNonNull(request, "request");
        action = actionService.record(matchId, request);
    }

    @Override
    public void undo() {
        if (action == null) {
            throw new IllegalStateException("The command is not executed, so there is nothing to undo.");
        }
        if (action.voidedAt() != null) {
            throw new IllegalStateException("The command is already undone.");
        }
        action = actionService.voidAction(matchId, action.id());
    }

    /** The saved action as it is now: empty before {@link #execute()}, with {@code voidedAt} after {@link #undo()}. */
    public ActionResponse getAction() {
        return action;
    }
}
