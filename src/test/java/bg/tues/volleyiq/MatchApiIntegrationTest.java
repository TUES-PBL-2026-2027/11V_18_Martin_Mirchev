package bg.tues.volleyiq;

import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.PlayerRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The match endpoints end to end: HTTP -> controller -> service -> PostgreSQL (Testcontainers). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MatchApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private PlayerRepository playerRepository;

    private Team sofia;
    private Team plovdiv;
    private Player ivan;
    private Player georgi;

    @BeforeEach
    void createTeamsAndPlayers() {
        sofia = teamRepository.save(new Team("Volley Sofia"));
        plovdiv = teamRepository.save(new Team("Volley Plovdiv"));
        ivan = playerRepository.save(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia));
        georgi = playerRepository.save(new Player("Georgi Ivanov", PlayerPosition.OPPOSITE, plovdiv));
    }

    @Test
    void createdMatchCanBeReadBackWithRosterAndSets() throws Exception {
        String created = mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content(matchJson(sofia.getId(), plovdiv.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        long matchId = JsonPath.<Number>read(created, "$.id").longValue();

        mockMvc.perform(get("/api/matches/" + matchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeTeam.name").value("Volley Sofia"))
                .andExpect(jsonPath("$.matchDate").value("2026-12-12"))
                .andExpect(jsonPath("$.players[*].name").value(contains("Georgi Ivanov", "Ivan Petrov")))
                .andExpect(jsonPath("$.players[*].jerseyNumber").value(contains(4, 7)))
                .andExpect(jsonPath("$.sets[*].setNumber").value(contains(1, 2, 3)));

        mockMvc.perform(get("/api/matches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(hasItem((int) matchId)));
    }

    @Test
    void sameTeamsAre400() throws Exception {
        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content(matchJson(sofia.getId(), sofia.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Домакинът и гостът трябва да са различни отбори."));
    }

    @Test
    void missingMatchIs404() throws Exception {
        mockMvc.perform(get("/api/matches/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Мач с ID 999999 не съществува."));
    }

    private String matchJson(long homeTeamId, long awayTeamId) {
        return """
                {
                  "homeTeamId": %d,
                  "awayTeamId": %d,
                  "matchDate": "2026-12-12",
                  "setCount": 3,
                  "players": [
                    {"playerId": %d, "jerseyNumber": 7},
                    {"playerId": %d, "jerseyNumber": 4}
                  ]
                }""".formatted(homeTeamId, awayTeamId, ivan.getId(), georgi.getId());
    }
}
