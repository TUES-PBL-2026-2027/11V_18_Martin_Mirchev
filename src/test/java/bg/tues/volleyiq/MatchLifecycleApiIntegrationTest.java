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
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every allowed and every rejected status transition, and adding sets, over HTTP against PostgreSQL.
 * Each test creates its own match with 3 sets.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MatchLifecycleApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private PlayerRepository playerRepository;

    private long matchId;

    @BeforeEach
    void createDraftMatch() throws Exception {
        Team sofia = teamRepository.save(new Team("Volley Sofia"));
        Team plovdiv = teamRepository.save(new Team("Volley Plovdiv"));
        Player ivan = playerRepository.save(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia));
        String created = mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"homeTeamId": %d, "awayTeamId": %d, "matchDate": "2026-12-12", "setCount": 3,
                                 "players": [{"playerId": %d, "jerseyNumber": 7}]}"""
                                .formatted(sofia.getId(), plovdiv.getId(), ivan.getId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        matchId = JsonPath.<Number>read(created, "$.id").longValue();
    }

    // Allowed transitions

    @Test
    void draftCanBeStartedAndTheStatusIsSaved() throws Exception {
        perform("start").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/matches/" + matchId)).andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void activeCanBeFinalizedAndTheStatusIsSaved() throws Exception {
        perform("start");

        perform("finalize").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FINALIZED"));

        mockMvc.perform(get("/api/matches/" + matchId)).andExpect(jsonPath("$.status").value("FINALIZED"));
    }

    // Rejected transitions

    @Test
    void draftCannotBeFinalized() throws Exception {
        perform("finalize")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Само мач в състояние ACTIVE може да бъде приключен, а мачът е DRAFT."));
    }

    @Test
    void activeCannotBeStartedAgain() throws Exception {
        perform("start");

        perform("start").andExpect(status().isConflict());
    }

    @Test
    void finalizedCannotBeStartedOrFinalizedAgain() throws Exception {
        perform("start");
        perform("finalize");

        perform("start").andExpect(status().isConflict());
        perform("finalize").andExpect(status().isConflict());
        mockMvc.perform(get("/api/matches/" + matchId)).andExpect(jsonPath("$.status").value("FINALIZED"));
    }

    // Sets

    @Test
    void addsNextSetToDraftMatch() throws Exception {
        perform("sets").andExpect(status().isCreated()).andExpect(jsonPath("$.setNumber").value(4));

        mockMvc.perform(get("/api/matches/" + matchId))
                .andExpect(jsonPath("$.sets[*].setNumber").value(contains(1, 2, 3, 4)));
    }

    @Test
    void addsSetToActiveMatch() throws Exception {
        perform("start");

        perform("sets").andExpect(status().isCreated()).andExpect(jsonPath("$.setNumber").value(4));
    }

    @Test
    void cannotAddSetToFinalizedMatch() throws Exception {
        perform("start");
        perform("finalize");

        perform("sets")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Мачът е приключен и не може да се добавят геймове."));
    }

    @Test
    void cannotAddSixthSet() throws Exception {
        perform("sets");
        perform("sets");

        perform("sets")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Мачът вече има 5 гейма."));
    }

    @Test
    void missingMatchIs404ForEveryOperation() throws Exception {
        for (String operation : new String[] {"sets", "start", "finalize"}) {
            mockMvc.perform(post("/api/matches/999999/" + operation))
                    .andExpect(status().isNotFound());
        }
    }

    /** {@code POST /api/matches/{matchId}/{operation}}, for example {@code start}. */
    private ResultActions perform(String operation) throws Exception {
        return mockMvc.perform(post("/api/matches/" + matchId + "/" + operation));
    }
}
