package bg.tues.volleyiq.command;

/**
 * An operation on the match history that can be taken back (the Command pattern).
 * <p>
 * {@link CommandInvoker} runs the commands. It keeps no list of them in memory: the history is in PostgreSQL,
 * so a command can be rebuilt from its saved record and undone even after a restart.
 */
public interface Command {

    void execute();

    void undo();
}
