package bg.tues.volleyiq.service;

import bg.tues.volleyiq.dto.TeamRequest;
import bg.tues.volleyiq.dto.TeamResponse;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.TeamRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TeamServiceTest {

    @Mock
    private TeamRepository teamRepository;

    @InjectMocks
    private TeamService teamService;

    @Test
    void storesTheNameWithoutSurroundingSpaces() {
        when(teamRepository.save(any(Team.class))).thenAnswer(call -> call.getArgument(0));

        TeamResponse created = teamService.create(new TeamRequest("  Volley Sofia "));

        assertThat(created.name()).isEqualTo("Volley Sofia");
    }
}
