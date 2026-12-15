package bg.tues.volleyiq.model;

import java.util.List;

import static bg.tues.volleyiq.model.Outcome.ACE;
import static bg.tues.volleyiq.model.Outcome.AVERAGE;
import static bg.tues.volleyiq.model.Outcome.BLOCKED;
import static bg.tues.volleyiq.model.Outcome.CARRY;
import static bg.tues.volleyiq.model.Outcome.CONTINUED;
import static bg.tues.volleyiq.model.Outcome.ERROR;
import static bg.tues.volleyiq.model.Outcome.GOOD;
import static bg.tues.volleyiq.model.Outcome.IN_PLAY;
import static bg.tues.volleyiq.model.Outcome.NET;
import static bg.tues.volleyiq.model.Outcome.OVERPASS;
import static bg.tues.volleyiq.model.Outcome.PERFECT;
import static bg.tues.volleyiq.model.Outcome.POINT;
import static bg.tues.volleyiq.model.Outcome.POOR;
import static bg.tues.volleyiq.model.Outcome.SUCCESS;
import static bg.tues.volleyiq.model.Outcome.TOUCH;

/**
 * The type of an action, together with the results it allows (section 11.2 of the project description).
 * Every column of the Excel sheet the analyst used before maps to one type and one result.
 * Stored by name, never by ordinal.
 */
public enum ActionType {
    ATTACK(POINT, ERROR, BLOCKED, CONTINUED),
    /** Every serve is recorded, also the ones that stay in play, so the ace percentage has a denominator. */
    SERVE(ACE, ERROR, OVERPASS, IN_PLAY),
    RECEPTION(PERFECT, GOOD, AVERAGE, POOR, ERROR),
    /** {@code ERROR} is a net touch during the block, or an attack off the blocker's hands that wins the point. */
    BLOCK(POINT, TOUCH, ERROR),
    /** A setter's dump. Only the ones that win the point are recorded. */
    DUMP(POINT),
    DIG(SUCCESS),
    COVER(SUCCESS),
    /** A technical fault outside a block. */
    FAULT(NET, CARRY),
    /** The only action without a player: it is recorded for the team that won the point. */
    OPPONENT_ERROR(POINT);

    private final List<Outcome> allowedOutcomes;

    ActionType(Outcome... allowedOutcomes) {
        this.allowedOutcomes = List.of(allowedOutcomes);
    }

    /** The allowed results in the order of the table, from best to worst where there is one. Cannot be changed. */
    public List<Outcome> allowedOutcomes() {
        return allowedOutcomes;
    }

    /** Whether an action of this type can have the given result. A missing result is never allowed. */
    public boolean allows(Outcome outcome) {
        return outcome != null && allowedOutcomes.contains(outcome);
    }
}
