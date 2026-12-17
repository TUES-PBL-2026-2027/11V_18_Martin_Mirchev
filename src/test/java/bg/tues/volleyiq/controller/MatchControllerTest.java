package bg.tues.volleyiq.controller;

import bg.tues.volleyiq.dto.MatchDetailsResponse;
import bg.tues.volleyiq.dto.MatchPlayerResponse;
import bg.tues.volleyiq.dto.MatchSetResponse;
import bg.tues.volleyiq.dto.MatchSummaryResponse;
import bg.tues.volleyiq.dto.TeamResponse;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.MatchStatus;
import bg.tues.volleyiq.service.MatchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer only: HTTP, JSON and validation of the match endpoints, with a mocked service. */
@WebMvcTest(MatchController.class)
class MatchControllerTest {

    private static final String VALID_MATCH = """
            {
              "homeTeamId": 1,
              "awayTeamId": 2,
              "matchDate": "2026-12-12",
              "videoName": "final.mp4",
              "setCount": 3,
              "players": [{"playerId": 10, "jerseyNumber": 7}]
            }""";

    private static final TeamResponse SOFIA = new TeamResponse(1L, "Volley Sofia");
    private static final TeamResponse PLOVDIV = new TeamResponse(2L, "Volley Plovdiv");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MatchService matchService;

    @Test
    void listsMatches() throws Exception {
        when(matchService.findAll()).thenReturn(List.of(new MatchSummaryResponse(
                42L, SOFIA, PLOVDIV, LocalDate.of(2026, 12, 12), "final.mp4", MatchStatus.DRAFT)));

        mockMvc.perform(get("/api/matches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].homeTeam.name").value("Volley Sofia"))
                .andExpect(jsonPath("$[0].matchDate").value("2026-12-12"))
                .andExpect(jsonPath("$[0].status").value("DRAFT"));
    }

    @Test
    void createsMatchWith201() throws Exception {
        when(matchService.createMatch(any())).thenReturn(details());

        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON).content(VALID_MATCH))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.players[0].id").value(100))
                .andExpect(jsonPath("$.players[0].jerseyNumber").value(7))
                .andExpect(jsonPath("$.sets", hasSize(3)));
    }

    @Test
    void getsMatchWithRosterAndSets() throws Exception {
        when(matchService.getMatch(42L)).thenReturn(details());

        mockMvc.perform(get("/api/matches/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.awayTeam.id").value(2))
                .andExpect(jsonPath("$.players[0].name").value("Ivan Petrov"))
                .andExpect(jsonPath("$.sets[2].setNumber").value(3));
    }

    @Test
    void missingMatchIs404() throws Exception {
        when(matchService.getMatch(99L)).thenThrow(new NotFoundException("Мач", 99L));

        mockMvc.perform(get("/api/matches/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Мач с ID 99 не съществува."));
    }

    @Test
    void rejectsEmptyBodyWithEveryMissingField() throws Exception {
        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details", hasSize(5)))
                .andExpect(jsonPath("$.details", hasItem("homeTeamId: Домакинът е задължителен.")))
                .andExpect(jsonPath("$.details", hasItem("players: Съставът трябва да има поне един играч.")));

        verify(matchService, never()).createMatch(any());
    }

    @Test
    void rejectsTooManySets() throws Exception {
        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_MATCH.replace("\"setCount\": 3", "\"setCount\": 6")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("setCount: Мачът може да има най-много 5 гейма."));
    }

    @Test
    void rejectsInvalidJerseyNumber() throws Exception {
        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_MATCH.replace("\"jerseyNumber\": 7", "\"jerseyNumber\": 100")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]")
                        .value("players[0].jerseyNumber: Номерът на фланелката трябва да е между 1 и 99."));
    }

    @Test
    void rejectsFractionalJerseyNumberInsteadOfCuttingIt() throws Exception {
        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_MATCH.replace("\"jerseyNumber\": 7", "\"jerseyNumber\": 7.5")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Тялото на заявката не е валиден JSON или съдържа стойност от грешен тип."));

        verify(matchService, never()).createMatch(any());
    }

    @Test
    void rejectsInvalidDate() throws Exception {
        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_MATCH.replace("2026-12-12", "12.12.2026")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void brokenRuleFromServiceIs400() throws Exception {
        when(matchService.createMatch(any()))
                .thenThrow(new BusinessRuleException("Домакинът и гостът трябва да са различни отбори."));

        mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON).content(VALID_MATCH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Домакинът и гостът трябва да са различни отбори."));
    }

    @Test
    void nonNumericIdIs400() throws Exception {
        mockMvc.perform(get("/api/matches/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Невалидна стойност на параметъра 'id'."));
    }

    private static MatchDetailsResponse details() {
        return new MatchDetailsResponse(42L, SOFIA, PLOVDIV, LocalDate.of(2026, 12, 12), "final.mp4",
                MatchStatus.DRAFT,
                List.of(new MatchPlayerResponse(100L, 10L, "Ivan Petrov", 1L, 7)),
                List.of(new MatchSetResponse(1L, 1), new MatchSetResponse(2L, 2), new MatchSetResponse(3L, 3)));
    }
}
