package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.model.Match;
import bg.tues.volleyiq.model.MatchPlayer;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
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

import static bg.tues.volleyiq.DatabaseErrors.UNIQUE_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.sqlStateOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

/** The match roster and its uniqueness, against Testcontainers PostgreSQL. */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class MatchPlayerRepositoryTest {

    private static final String INSERT_ROSTER_ENTRY =
            "INSERT INTO match_players (match_id, player_id, team_id, jersey_number) VALUES (?, ?, ?, ?)";

    @Autowired
    private MatchPlayerRepository matchPlayerRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Team sofia;
    private Match match;
    private Player ivan;

    @BeforeEach
    void createMatchAndPlayer() {
        sofia = entityManager.persist(new Team("Volley Sofia"));
        Team plovdiv = entityManager.persist(new Team("Volley Plovdiv"));
        match = entityManager.persist(new Match(sofia, plovdiv, LocalDate.of(2026, 12, 12), null));
        ivan = entityManager.persist(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia));
        entityManager.flush();
    }

    @Test
    void keepsTeamAndJerseyNumberOfTheMatch() {
        Team newTeam = entityManager.persist(new Team("Volley Varna"));
        Player asen = entityManager.persist(new Player("Asen Dimitrov", PlayerPosition.LIBERO, newTeam));
        // Asen played this match for Sofia; he moved to Varna afterwards.
        matchPlayerRepository.save(new MatchPlayer(match, asen, sofia, 12));
        matchPlayerRepository.save(new MatchPlayer(match, ivan, sofia, 7));
        entityManager.flush();
        entityManager.clear();

        assertThat(matchPlayerRepository.findByMatchIdOrderByJerseyNumberAsc(match.getId()))
                .extracting(entry -> entry.getPlayer().getName(), entry -> entry.getTeam().getName(),
                        MatchPlayer::getJerseyNumber)
                .containsExactly(
                        tuple("Ivan Petrov", "Volley Sofia", 7),
                        tuple("Asen Dimitrov", "Volley Sofia", 12));
    }

    @Test
    void databaseRejectsSamePlayerTwiceInOneMatch() {
        jdbcTemplate.update(INSERT_ROSTER_ENTRY, match.getId(), ivan.getId(), sofia.getId(), 7);

        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_ROSTER_ENTRY, match.getId(), ivan.getId(), sofia.getId(), 8))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(UNIQUE_VIOLATION));
    }

    @Test
    void samePlayerCanPlayInAnotherMatch() {
        Match rematch = entityManager.persistAndFlush(
                new Match(sofia, match.getAwayTeam(), LocalDate.of(2026, 12, 19), null));
        jdbcTemplate.update(INSERT_ROSTER_ENTRY, match.getId(), ivan.getId(), sofia.getId(), 7);

        jdbcTemplate.update(INSERT_ROSTER_ENTRY, rematch.getId(), ivan.getId(), sofia.getId(), 7);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM match_players WHERE player_id = ?", Long.class, ivan.getId()))
                .isEqualTo(2);
    }
}
