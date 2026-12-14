package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.MatchSet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MatchSetRepository extends JpaRepository<MatchSet, Long> {

    List<MatchSet> findByMatchIdOrderBySetNumberAsc(Long matchId);

    long countByMatchId(Long matchId);
}
