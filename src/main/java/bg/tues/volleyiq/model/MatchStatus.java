package bg.tues.volleyiq.model;

/**
 * Lifecycle of a match analysis: {@code DRAFT -> ACTIVE -> FINALIZED}, never backwards.
 * The transitions are methods of {@link Match}.
 */
public enum MatchStatus {
    /** Being set up: roster and sets. */
    DRAFT,
    /** Being analysed: actions can be recorded and undone. */
    ACTIVE,
    /** Analysis finished: read only. */
    FINALIZED
}
