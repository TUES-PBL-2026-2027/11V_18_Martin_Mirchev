package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchSet;
import bg.tues.volleyiq.model.Team;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;

import static bg.tues.volleyiq.DatabaseErrors.CHECK_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.UNIQUE_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.sqlStateOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sets of a match: order, unique number per match and positive number, against Testcontainers PostgreSQL. */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class MatchSetRepositoryTest {

    private static final String INSERT_SET = "INSERT INTO match_sets (match_id, set_number) VALUES (?, ?)";

    @Autowired
    private MatchSetRepository matchSetRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Match match;

    @BeforeEach
    void createMatch() {
        Team sofia = entityManager.persist(new Team("Volley Sofia"));
        Team plovdiv = entityManager.persist(new Team("Volley Plovdiv"));
        match = entityManager.persistAndFlush(new Match(sofia, plovdiv, LocalDate.of(2026, 12, 12), null));
    }

    @Test
    void findsSetsOfAMatchInOrder() {
        matchSetRepository.save(new MatchSet(match, 2));
        matchSetRepository.save(new MatchSet(match, 1));
        entityManager.flush();
        entityManager.clear();

        assertThat(matchSetRepository.findByMatchIdOrderBySetNumberAsc(match.getId()))
                .extracting(MatchSet::getSetNumber)
                .containsExactly(1, 2);
    }

    @Test
    void databaseRejectsSameSetNumberTwiceInOneMatch() {
        jdbcTemplate.update(INSERT_SET, match.getId(), 1);

        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_SET, match.getId(), 1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(UNIQUE_VIOLATION));
    }

    @Test
    void sameSetNumberIsAllowedInAnotherMatch() {
        Match other = entityManager.persistAndFlush(
                new Match(match.getHomeTeam(), match.getAwayTeam(), LocalDate.of(2026, 12, 19), null));
        jdbcTemplate.update(INSERT_SET, match.getId(), 1);

        jdbcTemplate.update(INSERT_SET, other.getId(), 1);

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM match_sets WHERE set_number = 1 AND match_id IN (?, ?)",
                Long.class, match.getId(), other.getId())).isEqualTo(2);
    }

    @Test
    void databaseRejectsSetNumberZero() {
        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_SET, match.getId(), 0))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(CHECK_VIOLATION));
    }
}
