package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchStatus;
import bg.tues.volleyiq.model.Team;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;

import static bg.tues.volleyiq.DatabaseErrors.CHECK_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.sqlStateOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Match mapping and the "home team is not the away team" constraint, against Testcontainers PostgreSQL. */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class MatchRepositoryTest {

    @Autowired
    private MatchRepository matchRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void savesAndReadsMatch() {
        Team home = entityManager.persist(new Team("Volley Sofia"));
        Team away = entityManager.persist(new Team("Volley Plovdiv"));
        Match match = new Match(home, away, LocalDate.of(2026, 12, 12), "final.mp4");
        match.startAnalysis();
        Long id = matchRepository.saveAndFlush(match).getId();
        entityManager.clear();

        Match saved = matchRepository.findById(id).orElseThrow();
        assertThat(saved.getHomeTeam().getId()).isEqualTo(home.getId());
        assertThat(saved.getAwayTeam().getId()).isEqualTo(away.getId());
        assertThat(saved.getMatchDate()).isEqualTo(LocalDate.of(2026, 12, 12));
        assertThat(saved.getVideoName()).isEqualTo("final.mp4");
        assertThat(saved.getStatus()).isEqualTo(MatchStatus.ACTIVE);
    }

    @Test
    void databaseRejectsTeamPlayingItself() {
        Team team = entityManager.persistFlushFind(new Team("Volley Sofia"));

        // Plain SQL, so that only the database can reject the row.
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO matches (home_team_id, away_team_id, match_date, status)
                VALUES (?, ?, DATE '2026-12-12', 'DRAFT')""", team.getId(), team.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(CHECK_VIOLATION));
    }

    @Test
    void databaseRejectsUnknownStatus() {
        Team home = entityManager.persist(new Team("Volley Sofia"));
        Team away = entityManager.persistFlushFind(new Team("Volley Plovdiv"));

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO matches (home_team_id, away_team_id, match_date, status)
                VALUES (?, ?, DATE '2026-12-12', 'PAUSED')""", home.getId(), away.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(CHECK_VIOLATION));
    }
}
