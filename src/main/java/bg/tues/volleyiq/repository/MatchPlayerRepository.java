package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.MatchPlayer;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MatchPlayerRepository extends JpaRepository<MatchPlayer, Long> {

    /** The roster of a match, with each player and team loaded in the same query. */
    @EntityGraph(attributePaths = {"player", "team"})
    List<MatchPlayer> findByMatchIdOrderByJerseyNumberAsc(Long matchId);
}
