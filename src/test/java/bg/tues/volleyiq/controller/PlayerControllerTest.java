package bg.tues.volleyiq.controller;

import bg.tues.volleyiq.dto.PlayerRequest;
import bg.tues.volleyiq.dto.PlayerResponse;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.service.PlayerService;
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

/** Web layer only: HTTP, JSON and validation, with a mocked service. */
@WebMvcTest(PlayerController.class)
class PlayerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PlayerService playerService;

    @Test
    void passesTheTeamFilterToTheService() throws Exception {
        when(playerService.findAll(3L)).thenReturn(List.of(
                new PlayerResponse(1L, "Ivan Petrov", PlayerPosition.SETTER, 3L, "Volley Sofia")));

        mockMvc.perform(get("/api/players").param("teamId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].position").value("SETTER"))
                .andExpect(jsonPath("$[0].teamName").value("Volley Sofia"));
    }

    @Test
    void createsPlayer() throws Exception {
        PlayerRequest request = new PlayerRequest("Ivan Petrov", 3L, PlayerPosition.LIBERO);
        when(playerService.create(request))
                .thenReturn(new PlayerResponse(9L, "Ivan Petrov", PlayerPosition.LIBERO, 3L, "Volley Sofia"));

        mockMvc.perform(post("/api/players").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Ivan Petrov", "teamId": 3, "position": "LIBERO"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.teamId").value(3));
    }

    @Test
    void rejectsMissingNameAndTeam() throws Exception {
        mockMvc.perform(post("/api/players").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details", hasSize(2)))
                .andExpect(jsonPath("$.details[0]").value("name: Името на играча е задължително."))
                .andExpect(jsonPath("$.details[1]").value("teamId: Отборът е задължителен."));

        verify(playerService, never()).create(any());
    }

    @Test
    void rejectsUnknownPosition() throws Exception {
        mockMvc.perform(post("/api/players").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Ivan Petrov", "teamId": 3, "position": "GOALKEEPER"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsTeamIdThatIsNotANumber() throws Exception {
        mockMvc.perform(get("/api/players").param("teamId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Невалидна стойност на параметъра 'teamId'."));
    }

    @Test
    void missingTeamIs404() throws Exception {
        when(playerService.findAll(99L)).thenThrow(new NotFoundException("Отбор", 99L));

        mockMvc.perform(get("/api/players").param("teamId", "99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Отбор с ID 99 не съществува."));
    }
}
