package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.Player;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** The lists load each player's team in the same query, because the API returns the team name too. */
public interface PlayerRepository extends JpaRepository<Player, Long> {

    @EntityGraph(attributePaths = "team")
    List<Player> findByTeamIdOrderByNameAsc(Long teamId);

    @EntityGraph(attributePaths = "team")
    List<Player> findAllByOrderByNameAsc();
}
