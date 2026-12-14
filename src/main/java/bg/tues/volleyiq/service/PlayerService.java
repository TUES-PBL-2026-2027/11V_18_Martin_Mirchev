package bg.tues.volleyiq.service;

import bg.tues.volleyiq.dto.PlayerRequest;
import bg.tues.volleyiq.dto.PlayerResponse;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.PlayerRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class PlayerService {

    private final PlayerRepository playerRepository;
    private final TeamRepository teamRepository;

    public PlayerService(PlayerRepository playerRepository, TeamRepository teamRepository) {
        this.playerRepository = playerRepository;
        this.teamRepository = teamRepository;
    }

    /**
     * All players, or only the players of one team when {@code teamId} is given.
     *
     * @throws NotFoundException if the team does not exist
     */
    public List<PlayerResponse> findAll(Long teamId) {
        List<Player> players;
        if (teamId == null) {
            players = playerRepository.findAllByOrderByNameAsc();
        } else {
            if (!teamRepository.existsById(teamId)) {
                throw new NotFoundException("Отбор", teamId);
            }
            players = playerRepository.findByTeamIdOrderByNameAsc(teamId);
        }
        return players.stream().map(PlayerResponse::from).toList();
    }

    /** @throws NotFoundException if the team does not exist */
    @Transactional
    public PlayerResponse create(PlayerRequest request) {
        Team team = teamRepository.findById(request.teamId())
                .orElseThrow(() -> new NotFoundException("Отбор", request.teamId()));
        Player player = playerRepository.save(new Player(request.name().strip(), request.position(), team));
        return PlayerResponse.from(player);
    }
}
