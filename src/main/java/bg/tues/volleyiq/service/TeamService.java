package bg.tues.volleyiq.service;

import bg.tues.volleyiq.dto.TeamRequest;
import bg.tues.volleyiq.dto.TeamResponse;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.TeamRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TeamService {

    private final TeamRepository teamRepository;

    public TeamService(TeamRepository teamRepository) {
        this.teamRepository = teamRepository;
    }

    public List<TeamResponse> findAll() {
        return teamRepository.findAll(Sort.by("name")).stream()
                .map(TeamResponse::from)
                .toList();
    }

    @Transactional
    public TeamResponse create(TeamRequest request) {
        Team team = teamRepository.save(new Team(request.name().strip()));
        return TeamResponse.from(team);
    }
}
