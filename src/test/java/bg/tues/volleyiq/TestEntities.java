package bg.tues.volleyiq;

import org.springframework.test.util.ReflectionTestUtils;

/**
 * Unit tests without a database need entities that already have an ID.
 * The entities have no setter for it (only the database assigns IDs), so this sets the field directly.
 */
public final class TestEntities {

    private TestEntities() {
    }

    public static <T> T withId(T entity, long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
