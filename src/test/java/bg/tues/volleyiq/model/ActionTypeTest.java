package bg.tues.volleyiq.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static bg.tues.volleyiq.model.ActionType.ATTACK;
import static bg.tues.volleyiq.model.ActionType.BLOCK;
import static bg.tues.volleyiq.model.ActionType.COVER;
import static bg.tues.volleyiq.model.ActionType.DIG;
import static bg.tues.volleyiq.model.ActionType.DUMP;
import static bg.tues.volleyiq.model.ActionType.FAULT;
import static bg.tues.volleyiq.model.ActionType.OPPONENT_ERROR;
import static bg.tues.volleyiq.model.ActionType.RECEPTION;
import static bg.tues.volleyiq.model.ActionType.SERVE;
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
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Every pair of type and result: the pairs from table 11.2 are allowed, all others are rejected.
 * The table is written out here a second time on purpose, so a mistake in {@link ActionType} cannot hide.
 * Plain Java: no Spring and no database.
 */
class ActionTypeTest {

    /** Table 11.2 of the project description, in the same order. */
    private static final Map<ActionType, List<Outcome>> TABLE = Map.of(
            ATTACK, List.of(POINT, ERROR, BLOCKED, CONTINUED),
            SERVE, List.of(ACE, ERROR, OVERPASS, IN_PLAY),
            RECEPTION, List.of(PERFECT, GOOD, AVERAGE, POOR, ERROR),
            BLOCK, List.of(POINT, TOUCH, ERROR),
            DUMP, List.of(POINT),
            DIG, List.of(SUCCESS),
            COVER, List.of(SUCCESS),
            FAULT, List.of(NET, CARRY),
            OPPONENT_ERROR, List.of(POINT));

    @Test
    void tableCoversEveryType() {
        assertThat(TABLE).containsOnlyKeys(ActionType.values());
    }

    @ParameterizedTest(name = "{0} allows {1}")
    @MethodSource("allowedPairs")
    void allowsEveryPairFromTheTable(ActionType type, Outcome outcome) {
        assertThat(type.allows(outcome)).isTrue();
    }

    @ParameterizedTest(name = "{0} rejects {1}")
    @MethodSource("rejectedPairs")
    void rejectsEveryOtherPair(ActionType type, Outcome outcome) {
        assertThat(type.allows(outcome)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(ActionType.class)
    void rejectsMissingOutcome(ActionType type) {
        assertThat(type.allows(null)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(ActionType.class)
    void listsAllowedOutcomesInTableOrder(ActionType type) {
        assertThat(type.allowedOutcomes()).containsExactlyElementsOf(TABLE.get(type));
    }

    @Test
    void allowedOutcomesCannotBeChanged() {
        assertThatThrownBy(() -> ATTACK.allowedOutcomes().add(ACE))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(ATTACK.allows(ACE)).isFalse();
    }

    private static Stream<Arguments> allowedPairs() {
        return pairs(true);
    }

    private static Stream<Arguments> rejectedPairs() {
        return pairs(false);
    }

    /** Every type with every result, keeping only the pairs that are in the table, or only the ones that are not. */
    private static Stream<Arguments> pairs(boolean inTable) {
        return Arrays.stream(ActionType.values())
                .flatMap(type -> Arrays.stream(Outcome.values())
                        .filter(outcome -> TABLE.get(type).contains(outcome) == inTable)
                        .map(outcome -> Arguments.of(type, outcome)));
    }
}
