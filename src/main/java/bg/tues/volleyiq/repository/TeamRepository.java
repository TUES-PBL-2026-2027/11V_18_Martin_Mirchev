package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.Team;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<Team, Long> {
}
