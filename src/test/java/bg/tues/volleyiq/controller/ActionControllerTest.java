package bg.tues.volleyiq.controller;

import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.InvalidStateException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.service.ActionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.List;

import static bg.tues.volleyiq.model.ActionType.ATTACK;
import static bg.tues.volleyiq.model.ActionType.OPPONENT_ERROR;
import static bg.tues.volleyiq.model.Outcome.POINT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer only: HTTP, JSON and validation of the action endpoints, with a mocked service. */
@WebMvcTest(ActionController.class)
class ActionControllerTest {

    private static final String URL = "/api/matches/42/actions";
    private static final String UNREADABLE = "Тялото на заявката не е валиден JSON или съдържа стойност от грешен тип.";
    private static final String ATTACK_JSON = """
            {"setId": 12, "matchPlayerId": 37, "type": "ATTACK", "outcome": "POINT", "videoTimeMs": 872000}""";
    private static final Instant RECORDED_AT = Instant.parse("2026-12-17T10:15:30Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ActionService actionService;

    // Recording

    @Test
    void recordsActionWith201AndPassesTheBodyToTheService() throws Exception {
        when(actionService.record(eq(42L), any()))
                .thenReturn(new ActionResponse(104L, 12L, 37L, null, ATTACK, POINT, 872_000, RECORDED_AT, null));

        postAction(ATTACK_JSON)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(104))
                .andExpect(jsonPath("$.setId").value(12))
                .andExpect(jsonPath("$.matchPlayerId").value(37))
                .andExpect(jsonPath("$.teamId").value(nullValue()))
                .andExpect(jsonPath("$.type").value("ATTACK"))
                .andExpect(jsonPath("$.outcome").value("POINT"))
                .andExpect(jsonPath("$.videoTimeMs").value(872_000))
                .andExpect(jsonPath("$.recordedAt").value("2026-12-17T10:15:30Z"))
                .andExpect(jsonPath("$.voidedAt").value(nullValue()));

        assertThat(recordedRequest()).isEqualTo(new ActionRequest(12L, 37L, null, ATTACK, POINT, 872_000L));
    }

    @Test
    void passesTheTeamOfAnOpponentError() throws Exception {
        when(actionService.record(eq(42L), any()))
                .thenReturn(new ActionResponse(105L, 12L, null, 2L, OPPONENT_ERROR, POINT, 4_000, RECORDED_AT, null));

        postAction("""
                {"setId": 12, "teamId": 2, "type": "OPPONENT_ERROR", "outcome": "POINT", "videoTimeMs": 4000}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.matchPlayerId").value(nullValue()))
                .andExpect(jsonPath("$.teamId").value(2));

        assertThat(recordedRequest()).isEqualTo(new ActionRequest(12L, null, 2L, OPPONENT_ERROR, POINT, 4_000L));
    }

    @Test
    void videoTimeBeyondIntRangeIsKept() throws Exception {
        when(actionService.record(eq(42L), any()))
                .thenReturn(new ActionResponse(106L, 12L, 37L, null, ATTACK, POINT, 3_000_000_000L, RECORDED_AT, null));

        postAction(ATTACK_JSON.replace("872000", "3000000000"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.videoTimeMs").value(3_000_000_000L));

        assertThat(recordedRequest().videoTimeMs()).isEqualTo(3_000_000_000L);
    }

    // History

    @Test
    void listsHistoryInTheOrderTheServiceReturnsIt() throws Exception {
        when(actionService.findActive(42L)).thenReturn(List.of(
                new ActionResponse(1L, 12L, 37L, null, ATTACK, POINT, 30_000, RECORDED_AT, null),
                new ActionResponse(2L, 12L, null, 2L, OPPONENT_ERROR, POINT, 10_000, RECORDED_AT, null)));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].id").value(contains(1, 2)))
                .andExpect(jsonPath("$[*].videoTimeMs").value(contains(30_000, 10_000)))
                .andExpect(jsonPath("$[1].teamId").value(2));
    }

    @Test
    void emptyHistoryIsAnEmptyArray() throws Exception {
        when(actionService.findActive(42L)).thenReturn(List.of());

        mockMvc.perform(get(URL)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void historyOfMissingMatchIs404() throws Exception {
        when(actionService.findActive(42L)).thenThrow(new NotFoundException("Мач", 42L));

        mockMvc.perform(get(URL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Мач с ID 42 не съществува."));
    }

    // Format checks: none of these reach the service

    @Test
    void rejectsEmptyBodyWithEveryMissingField() throws Exception {
        postAction("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Невалидни данни в заявката."))
                .andExpect(jsonPath("$.details").value(contains(
                        "outcome: Резултатът е задължителен.",
                        "setId: Геймът е задължителен.",
                        "type: Типът на действието е задължителен.",
                        "videoTimeMs: Времето във видеото е задължително.")));

        verify(actionService, never()).record(anyLong(), any());
    }

    @Test
    void rejectsExplicitNulls() throws Exception {
        postAction("""
                {"setId": null, "type": null, "outcome": null, "videoTimeMs": null}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details", hasSize(4)));

        verify(actionService, never()).record(anyLong(), any());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "\"type\": \"JUMP\"",
            "\"type\": \"attack\"",
            "\"outcome\": \"WIN\"",
            "\"videoTimeMs\": \"abc\"",
            "\"videoTimeMs\": 99999999999999999999",
            // A fraction is not cut off silently (spring.jackson.deserialization.accept-float-as-int: false).
            "\"videoTimeMs\": 872000.7",
            "\"setId\": 12.9",
            "\"setId\": [12]"
    })
    void rejectsValueOfTheWrongKind(String field) throws Exception {
        String name = field.substring(0, field.indexOf(':'));
        String json = ATTACK_JSON.replaceFirst(name + ": [^,}]+", java.util.regex.Matcher.quoteReplacement(field));
        assertThat(json).contains(field);

        postAction(json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(UNREADABLE))
                .andExpect(jsonPath("$.details", hasSize(0)));

        verify(actionService, never()).record(anyLong(), any());
    }

    @Test
    void rejectsBrokenJson() throws Exception {
        postAction("{\"setId\": 12, \"type\": ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(UNREADABLE));
    }

    @Test
    void rejectsMissingBody() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(UNREADABLE));
    }

    @Test
    void rejectsBodyThatIsNotJson() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.TEXT_PLAIN).content(ATTACK_JSON))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415));

        verify(actionService, never()).record(anyLong(), any());
    }

    @Test
    void nonNumericMatchIdIs400() throws Exception {
        mockMvc.perform(get("/api/matches/abc/actions"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Невалидна стойност на параметъра 'matchId'."));
        mockMvc.perform(post("/api/matches/abc/actions").contentType(MediaType.APPLICATION_JSON).content(ATTACK_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Невалидна стойност на параметъра 'matchId'."));
    }

    @Test
    void deleteIsNotAllowed() throws Exception {
        mockMvc.perform(delete(URL))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value("Методът не се поддържа за този адрес."));
    }

    // Errors from the service keep their status

    @Test
    void missingRecordFromServiceIs404() throws Exception {
        when(actionService.record(eq(42L), any())).thenThrow(new NotFoundException("Гейм", 12L));

        postAction(ATTACK_JSON)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Гейм с ID 12 не съществува."));
    }

    @Test
    void brokenRuleFromServiceIs400() throws Exception {
        when(actionService.record(eq(42L), any()))
                .thenThrow(new BusinessRuleException("Резултат ACE не е допустим за действие ATTACK."));

        postAction(ATTACK_JSON)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Резултат ACE не е допустим за действие ATTACK."))
                .andExpect(jsonPath("$.details", hasSize(0)));
    }

    @Test
    void wrongStateFromServiceIs409() throws Exception {
        when(actionService.record(eq(42L), any())).thenThrow(new InvalidStateException(
                "Действия се записват само в мач в състояние ACTIVE, а мачът е FINALIZED."));

        postAction(ATTACK_JSON)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Действия се записват само в мач в състояние ACTIVE, а мачът е FINALIZED."));
    }

    private ResultActions postAction(String json) throws Exception {
        return mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ActionRequest recordedRequest() {
        ArgumentCaptor<ActionRequest> captor = ArgumentCaptor.forClass(ActionRequest.class);
        verify(actionService).record(eq(42L), captor.capture());
        return captor.getValue();
    }
}
