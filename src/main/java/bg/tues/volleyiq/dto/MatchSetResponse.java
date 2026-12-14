package bg.tues.volleyiq.dto;

import bg.tues.volleyiq.model.MatchSet;

/** A set as returned by the API. */
public record MatchSetResponse(Long id, int setNumber) {

    public static MatchSetResponse from(MatchSet set) {
        return new MatchSetResponse(set.getId(), set.getSetNumber());
    }
}
