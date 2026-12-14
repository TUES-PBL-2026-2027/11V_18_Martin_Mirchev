package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.Match;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchRepository extends JpaRepository<Match, Long> {
}
