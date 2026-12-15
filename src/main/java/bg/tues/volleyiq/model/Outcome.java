package bg.tues.volleyiq.model;

/**
 * The result of an action. Which results are allowed depends on the type: see {@link ActionType#allows(Outcome)}.
 * Stored by name, never by ordinal.
 */
public enum Outcome {
    /** The action won the point (attack, block, dump, opponent error). */
    POINT,
    /** The action lost the point (attack, serve, reception, block). */
    ERROR,
    /** The attack was stopped by the opponent's block. */
    BLOCKED,
    /** The attack was played back and the rally went on. */
    CONTINUED,
    /** The serve won the point directly. */
    ACE,
    /** After our serve, the opponent's reception went straight back over the net. */
    OVERPASS,
    /** The serve was received and the rally went on. */
    IN_PLAY,
    /** Reception {@code ++}: perfect pass to the setter. */
    PERFECT,
    /** Reception {@code +}: good pass. */
    GOOD,
    /** Reception {@code /}: playable pass. */
    AVERAGE,
    /** Reception {@code -}: poor pass. */
    POOR,
    /** The block touched the ball and the rally went on. */
    TOUCH,
    /** A dig or a cover that kept the ball in play. Only successful ones are recorded. */
    SUCCESS,
    /** The player touched the net outside a block. */
    NET,
    /** The ball was carried (held). */
    CARRY
}
