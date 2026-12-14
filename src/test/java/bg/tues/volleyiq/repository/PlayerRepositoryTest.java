package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.model.Team;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static bg.tues.volleyiq.DatabaseErrors.CHECK_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.FOREIGN_KEY_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.NOT_NULL_VIOLATION;
import static bg.tues.volleyiq.DatabaseErrors.sqlStateOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Player mapping, the team relation and the table constraints, against Testcontainers PostgreSQL. */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
class PlayerRepositoryTest {

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void savesPlayerWithTeamAndPosition() {
        Team team = entityManager.persist(new Team("Volley Sofia"));
        Long id = playerRepository.saveAndFlush(new Player("Ivan Petrov", PlayerPosition.SETTER, team)).getId();
        entityManager.clear();

        Player saved = playerRepository.findById(id).orElseThrow();
        assertThat(saved.getName()).isEqualTo("Ivan Petrov");
        assertThat(saved.getPosition()).isEqualTo(PlayerPosition.SETTER);
        assertThat(saved.getTeam().getId()).isEqualTo(team.getId());
    }

    @Test
    void positionIsOptional() {
        Team team = entityManager.persist(new Team("Volley Sofia"));
        Long id = playerRepository.saveAndFlush(new Player("Ivan Petrov", null, team)).getId();
        entityManager.clear();

        assertThat(playerRepository.findById(id)).get().extracting(Player::getPosition).isNull();
    }

    @Test
    void findsPlayersOfOneTeamSortedByName() {
        Team sofia = entityManager.persist(new Team("Volley Sofia"));
        Team plovdiv = entityManager.persist(new Team("Volley Plovdiv"));
        playerRepository.save(new Player("Petar Georgiev", PlayerPosition.LIBERO, sofia));
        playerRepository.save(new Player("Georgi Ivanov", PlayerPosition.OPPOSITE, plovdiv));
        playerRepository.save(new Player("Asen Dimitrov", PlayerPosition.MIDDLE_BLOCKER, sofia));
        entityManager.flush();
        entityManager.clear();

        assertThat(playerRepository.findByTeamIdOrderByNameAsc(sofia.getId()))
                .extracting(Player::getName)
                .containsExactly("Asen Dimitrov", "Petar Georgiev");
    }

    // The tests below insert with plain SQL, so that only the database can reject the row.

    @Test
    void databaseRejectsPlayerWithoutTeam() {
        assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO players (name, team_id) VALUES ('Ivan', NULL)"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(NOT_NULL_VIOLATION));
    }

    @Test
    void databaseRejectsMissingTeam() {
        assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO players (name, team_id) VALUES ('Ivan', -1)"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(FOREIGN_KEY_VIOLATION));
    }

    @Test
    void databaseRejectsBlankName() {
        Team team = entityManager.persistFlushFind(new Team("Volley Sofia"));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO players (name, team_id) VALUES ('  ', ?)", team.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(error -> assertThat(sqlStateOf(error)).isEqualTo(CHECK_VIOLATION));
    }
}
