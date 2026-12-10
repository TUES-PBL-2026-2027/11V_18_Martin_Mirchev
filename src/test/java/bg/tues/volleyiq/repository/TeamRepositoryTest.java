package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.model.Team;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JPA mapping and table constraints, against a Testcontainers PostgreSQL (requires Docker).
 * Each test runs in a transaction that is rolled back afterwards.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class TeamRepositoryTest {

    /** PostgreSQL error codes. */
    private static final String NOT_NULL_VIOLATION = "23502";
    private static final String CHECK_VIOLATION = "23514";

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void savesAndReadsTeam() {
        Long id = teamRepository.saveAndFlush(new Team("Volley Sofia")).getId();
        // Forget the cached entity so the next read really goes to the database.
        entityManager.clear();

        assertThat(teamRepository.findById(id))
                .get()
                .extracting(Team::getName)
                .isEqualTo("Volley Sofia");
    }

    // The two tests below insert with plain SQL, so that only the database can reject the row.

    @Test
    void databaseRejectsMissingName() {
        assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO teams (name) VALUES (NULL)"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(NOT_NULL_VIOLATION));
    }

    @Test
    void databaseRejectsBlankName() {
        assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO teams (name) VALUES ('   ')"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(CHECK_VIOLATION));
    }

    private static String sqlStateOf(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlError) {
                return sqlError.getSQLState();
            }
        }
        return null;
    }
}
