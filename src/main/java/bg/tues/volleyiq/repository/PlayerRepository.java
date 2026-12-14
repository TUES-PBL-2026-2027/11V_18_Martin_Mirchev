package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.Player;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    List<Player> findByTeamIdOrderByNameAsc(Long teamId);

    List<Player> findAllByOrderByNameAsc();
}
