package bg.tues.volleyiq;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Stage 1 end to end: HTTP -> controller -> service -> repository -> PostgreSQL (Testcontainers).
 * The data is committed, so each test creates its own teams and only looks at those.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TeamPlayerApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void filtersPlayersByTeam() throws Exception {
        long sofia = createTeam("Sofia " + System.nanoTime());
        long plovdiv = createTeam("Plovdiv " + System.nanoTime());
        createPlayer("Petar Georgiev", sofia);
        createPlayer("Georgi Ivanov", plovdiv);
        createPlayer("Asen Dimitrov", sofia);

        mockMvc.perform(get("/api/players").param("teamId", String.valueOf(sofia)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name").value(contains("Asen Dimitrov", "Petar Georgiev")));
    }

    @Test
    void creatingPlayerForMissingTeamIs404() throws Exception {
        mockMvc.perform(post("/api/players").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Ivan Petrov", "teamId": 999999}"""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Отбор с ID 999999 не съществува."));
    }

    @Test
    void filteringByMissingTeamIs404() throws Exception {
        mockMvc.perform(get("/api/players").param("teamId", "999999"))
                .andExpect(status().isNotFound());
    }

    private long createTeam(String name) throws Exception {
        String body = mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(body, "$.id").longValue();
    }

    private void createPlayer(String name, long teamId) throws Exception {
        mockMvc.perform(post("/api/players").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + name + "\", \"teamId\": " + teamId + "}"))
                .andExpect(status().isCreated());
    }
}
