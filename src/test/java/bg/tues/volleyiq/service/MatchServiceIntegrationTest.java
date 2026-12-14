package bg.tues.volleyiq.service;

import bg.tues.volleyiq.TestcontainersConfiguration;
import bg.tues.volleyiq.dto.MatchDetailsResponse;
import bg.tues.volleyiq.dto.MatchPlayerRequest;
import bg.tues.volleyiq.dto.MatchRequest;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.PlayerRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The transaction of {@link MatchService#createMatch} against Testcontainers PostgreSQL.
 * The test itself is not transactional, so the service really commits or rolls back.
 * <p>
 * In the failing cases the first roster entry is valid: by the time the second one fails,
 * the match and the first entry have already been inserted. Only a rollback removes them.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MatchServiceIntegrationTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 12);

    @Autowired
    private MatchService matchService;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Team sofia;
    private Team plovdiv;
    private Player ivan;
    private Player georgi;
    private Player dimitar;

    @BeforeEach
    void createTeamsAndPlayers() {
        sofia = teamRepository.save(new Team("Volley Sofia"));
        plovdiv = teamRepository.save(new Team("Volley Plovdiv"));
        Team varna = teamRepository.save(new Team("Volley Varna"));
        ivan = playerRepository.save(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia));
        georgi = playerRepository.save(new Player("Georgi Ivanov", PlayerPosition.OPPOSITE, plovdiv));
        dimitar = playerRepository.save(new Player("Dimitar Kolev", null, varna));
    }

    @Test
    void savesMatchRosterAndSetsTogether() {
        List<Long> before = rowCounts();

        MatchDetailsResponse match = matchService.createMatch(new MatchRequest(sofia.getId(), plovdiv.getId(), DATE,
                "final.mp4", 3, List.of(entry(ivan, 7), entry(georgi, 4))));

        assertThat(match.id()).isNotNull();
        assertThat(rowCounts()).containsExactly(before.get(0) + 1, before.get(1) + 2, before.get(2) + 3);
    }

    @Test
    void playerFromAnotherTeamLeavesNothingInTheDatabase() {
        List<Long> before = rowCounts();
        MatchRequest request = new MatchRequest(sofia.getId(), plovdiv.getId(), DATE, "final.mp4", 3,
                List.of(entry(ivan, 7), entry(dimitar, 9)));

        assertThatThrownBy(() -> matchService.createMatch(request)).isInstanceOf(BusinessRuleException.class);

        assertThat(rowCounts()).isEqualTo(before);
    }

    @Test
    void missingPlayerLeavesNothingInTheDatabase() {
        List<Long> before = rowCounts();
        MatchRequest request = new MatchRequest(sofia.getId(), plovdiv.getId(), DATE, "final.mp4", 3,
                List.of(entry(ivan, 7), new MatchPlayerRequest(-1L, 9)));

        assertThatThrownBy(() -> matchService.createMatch(request)).isInstanceOf(NotFoundException.class);

        assertThat(rowCounts()).isEqualTo(before);
    }

    /** Rows in matches, match_players and match_sets. */
    private List<Long> rowCounts() {
        return jdbcTemplate.queryForObject("""
                        SELECT (SELECT count(*) FROM matches),
                               (SELECT count(*) FROM match_players),
                               (SELECT count(*) FROM match_sets)""",
                (row, rowNumber) -> List.of(row.getLong(1), row.getLong(2), row.getLong(3)));
    }

    private static MatchPlayerRequest entry(Player player, int jerseyNumber) {
        return new MatchPlayerRequest(player.getId(), jerseyNumber);
    }
}
