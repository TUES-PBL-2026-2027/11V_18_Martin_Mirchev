package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.Match;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MatchRepository extends JpaRepository<Match, Long> {

    /** Newest first, with both teams loaded in the same query. */
    @EntityGraph(attributePaths = {"homeTeam", "awayTeam"})
    List<Match> findAllByOrderByMatchDateDescIdDesc();
}
