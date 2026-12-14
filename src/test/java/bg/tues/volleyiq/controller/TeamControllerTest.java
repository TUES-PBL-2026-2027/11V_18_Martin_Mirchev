package bg.tues.volleyiq.controller;

import bg.tues.volleyiq.dto.TeamRequest;
import bg.tues.volleyiq.dto.TeamResponse;
import bg.tues.volleyiq.service.TeamService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer only: the service is a mock, so these tests check HTTP, JSON and validation. */
@WebMvcTest(TeamController.class)
class TeamControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TeamService teamService;

    @Test
    void listsTeams() throws Exception {
        when(teamService.findAll()).thenReturn(List.of(new TeamResponse(1L, "Volley Plovdiv"),
                new TeamResponse(2L, "Volley Sofia")));

        mockMvc.perform(get("/api/teams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].name").value("Volley Sofia"));
    }

    @Test
    void createsTeam() throws Exception {
        when(teamService.create(new TeamRequest("Volley Sofia"))).thenReturn(new TeamResponse(7L, "Volley Sofia"));

        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Volley Sofia"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.name").value("Volley Sofia"));
    }

    @Test
    void rejectsBlankNameWithReadableError() throws Exception {
        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "   "}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Невалидни данни в заявката."))
                .andExpect(jsonPath("$.details[0]").value("name: Името на отбора е задължително."))
                .andExpect(jsonPath("$.trace").doesNotExist());

        verify(teamService, never()).create(any());
    }

    @Test
    void rejectsMissingName() throws Exception {
        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("name: Името на отбора е задължително."));
    }

    @Test
    void rejectsTooLongName() throws Exception {
        String longName = "A".repeat(101);

        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + longName + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("name: Името на отбора трябва да е до 100 символа."));
    }

    @Test
    void rejectsInvalidJsonWithReadableError() throws Exception {
        mockMvc.perform(post("/api/teams").contentType(MediaType.APPLICATION_JSON).content("{\"name\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message")
                        .value("Тялото на заявката не е валиден JSON или съдържа стойност от грешен тип."))
                .andExpect(jsonPath("$.details", hasSize(0)));
    }
}
