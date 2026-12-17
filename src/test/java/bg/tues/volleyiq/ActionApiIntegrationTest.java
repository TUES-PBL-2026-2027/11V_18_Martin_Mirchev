package bg.tues.volleyiq;

import bg.tues.volleyiq.model.ActionType;
import bg.tues.volleyiq.model.Outcome;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The action endpoints end to end: HTTP -> controller -> service -> PostgreSQL (Testcontainers).
 * Each test builds its own active match through the API. The database is shared by all tests and is not
 * rolled back, so every check against it is limited to the match of the test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ActionApiIntegrationTest {

    private static final String UNREADABLE = "Тялото на заявката не е валиден JSON или съдържа стойност от грешен тип.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Team sofia;
    private Team plovdiv;
    private Team varna;
    private Player ivanPetrov;
    private TestMatch match;

    @BeforeEach
    void createActiveMatch() throws Exception {
        sofia = teamRepository.save(new Team("Volley Sofia"));
        plovdiv = teamRepository.save(new Team("Volley Plovdiv"));
        varna = teamRepository.save(new Team("Volley Varna"));
        ivanPetrov = playerRepository.save(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia));
        Player georgiIvanov = playerRepository.save(new Player("Georgi Ivanov", PlayerPosition.OPPOSITE, plovdiv));
        match = createMatch(sofia, plovdiv, ivanPetrov, georgiIvanov);
        start(match.id);
    }

    // Recording and reading back

    @Test
    void recordsActionOfAPlayerAndSavesEveryField() throws Exception {
        Instant before = Instant.now();

        String created = record(match.id, action(match.firstSetId, match.ivanId, null, "ATTACK", "POINT", 872_000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.setId").value(match.firstSetId))
                .andExpect(jsonPath("$.matchPlayerId").value(match.ivanId))
                .andExpect(jsonPath("$.teamId").value(nullValue()))
                .andExpect(jsonPath("$.type").value("ATTACK"))
                .andExpect(jsonPath("$.outcome").value("POINT"))
                .andExpect(jsonPath("$.videoTimeMs").value(872_000))
                .andExpect(jsonPath("$.recordedAt").value(matchesPattern("\\d{4}-\\d{2}-\\d{2}T[\\d:.]+Z")))
                .andExpect(jsonPath("$.voidedAt").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM actions WHERE id = ?", idOf(created));
        assertThat(row.get("set_id")).isEqualTo(match.firstSetId);
        assertThat(row.get("match_player_id")).isEqualTo(match.ivanId);
        assertThat(row.get("team_id")).isNull();
        assertThat(row.get("type")).isEqualTo("ATTACK");
        assertThat(row.get("outcome")).isEqualTo("POINT");
        assertThat(row.get("video_time_ms")).isEqualTo(872_000L);
        assertThat(row.get("voided_at")).isNull();
        Instant recordedAt = ((Timestamp) row.get("recorded_at")).toInstant();
        assertThat(recordedAt).isBetween(before.minusSeconds(1), Instant.now().plusSeconds(1));
        assertThat(Instant.parse(JsonPath.read(created, "$.recordedAt")))
                .isCloseTo(recordedAt, within(Duration.ofMillis(1)));
    }

    @Test
    void recordsOpponentErrorForTheTeamThatWonThePoint() throws Exception {
        String created = record(match.id, action(match.secondSetId, null, plovdiv.getId(), "OPPONENT_ERROR", "POINT", 4_000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.matchPlayerId").value(nullValue()))
                .andExpect(jsonPath("$.teamId").value(plovdiv.getId()))
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM actions WHERE id = ?", idOf(created));
        assertThat(row.get("match_player_id")).isNull();
        assertThat(row.get("team_id")).isEqualTo(plovdiv.getId());
        assertThat(row.get("set_id")).isEqualTo(match.secondSetId);
    }

    @Test
    void historyIsInEntryOrderNotVideoOrder() throws Exception {
        long first = recordAndGetId(match.id, action(match.firstSetId, match.ivanId, null, "SERVE", "ACE", 30_000));
        long second = recordAndGetId(match.id, action(match.secondSetId, match.georgiId, null, "ATTACK", "ERROR", 10_000));
        long third = recordAndGetId(match.id, action(match.firstSetId, null, sofia.getId(), "OPPONENT_ERROR", "POINT", 20_000));

        mockMvc.perform(get(actionsUrl(match.id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains((int) first, (int) second, (int) third)))
                .andExpect(jsonPath("$[*].videoTimeMs").value(contains(30_000, 10_000, 20_000)))
                .andExpect(jsonPath("$[*].type").value(contains("SERVE", "ATTACK", "OPPONENT_ERROR")));
    }

    @Test
    void historyOfANewMatchIsEmpty() throws Exception {
        mockMvc.perform(get(actionsUrl(match.id))).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void eachMatchHasItsOwnHistory() throws Exception {
        TestMatch rematch = createMatch(sofia, plovdiv, ivanPetrov, null);
        start(rematch.id);
        long inMatch = recordAndGetId(match.id, action(match.firstSetId, match.ivanId, null, "DIG", "SUCCESS", 1_000));
        long inRematch = recordAndGetId(rematch.id, action(rematch.firstSetId, rematch.ivanId, null, "DIG", "SUCCESS", 1_000));

        mockMvc.perform(get(actionsUrl(match.id))).andExpect(jsonPath("$[*].id").value(contains((int) inMatch)));
        mockMvc.perform(get(actionsUrl(rematch.id))).andExpect(jsonPath("$[*].id").value(contains((int) inRematch)));
    }

    @Test
    void keepsVideoTimeZeroAndVideoTimeBeyondIntRange() throws Exception {
        record(match.id, action(match.firstSetId, match.ivanId, null, "SERVE", "IN_PLAY", 0))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.videoTimeMs").value(0));
        record(match.id, action(match.firstSetId, match.ivanId, null, "SERVE", "IN_PLAY", 3_000_000_000L))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.videoTimeMs").value(3_000_000_000L));

        assertThat(jdbcTemplate.queryForList(
                "SELECT a.video_time_ms FROM actions a JOIN match_sets s ON s.id = a.set_id"
                        + " WHERE s.match_id = ? ORDER BY a.id", Long.class, match.id))
                .containsExactly(0L, 3_000_000_000L);
    }

    @Test
    void historyOfAFinalizedMatchCanStillBeRead() throws Exception {
        long id = recordAndGetId(match.id, action(match.firstSetId, match.ivanId, null, "COVER", "SUCCESS", 5_000));
        mockMvc.perform(post("/api/matches/" + match.id + "/finalize")).andExpect(status().isOk());

        mockMvc.perform(get(actionsUrl(match.id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains((int) id)));
    }

    /**
     * Every type with every result, through HTTP into PostgreSQL: the 22 pairs of table 11.2 are saved,
     * the other 113 are rejected. This also proves the database CHECK on the enum columns accepts every value.
     */
    @Test
    void everyAllowedPairIsSavedAndEveryOtherPairIsRejected() throws Exception {
        List<String> savedPairs = new ArrayList<>();
        for (ActionType type : ActionType.values()) {
            for (Outcome outcome : Outcome.values()) {
                String json = type == ActionType.OPPONENT_ERROR
                        ? action(match.firstSetId, null, plovdiv.getId(), type.name(), outcome.name(), 1_000)
                        : action(match.firstSetId, match.ivanId, null, type.name(), outcome.name(), 1_000);
                if (type.allows(outcome)) {
                    record(match.id, json).andExpect(status().isCreated());
                    savedPairs.add(type + "/" + outcome);
                } else {
                    record(match.id, json)
                            .andExpect(status().isBadRequest())
                            .andExpect(jsonPath("$.message")
                                    .value("Резултат %s не е допустим за действие %s.".formatted(outcome, type)));
                }
            }
        }

        assertThat(savedPairs).hasSize(22);
        assertThat(jdbcTemplate.queryForList(
                "SELECT a.type || '/' || a.outcome FROM actions a JOIN match_sets s ON s.id = a.set_id"
                        + " WHERE s.match_id = ? ORDER BY a.id", String.class, match.id))
                .containsExactlyElementsOf(savedPairs);
    }

    // 400: broken rules. Nothing is saved.

    @Test
    void rejectsNegativeVideoTime() throws Exception {
        assertRejected(action(match.firstSetId, match.ivanId, null, "ATTACK", "POINT", -1),
                400, "Времето във видеото не може да е отрицателно.");
    }

    @Test
    void rejectsSetOfAnotherMatch() throws Exception {
        TestMatch other = createMatch(sofia, varna, ivanPetrov, null);

        assertRejected(action(other.firstSetId, match.ivanId, null, "ATTACK", "POINT", 1_000),
                400, "Гейм с ID %d не е от този мач.".formatted(other.firstSetId));
    }

    @Test
    void rejectsPlayerOfAnotherMatch() throws Exception {
        TestMatch other = createMatch(sofia, varna, ivanPetrov, null);

        assertRejected(action(match.firstSetId, other.ivanId, null, "ATTACK", "POINT", 1_000),
                400, "Участник с ID %d не е от състава на този мач.".formatted(other.ivanId));
    }

    @Test
    void rejectsActionWithoutPlayer() throws Exception {
        assertRejected(action(match.firstSetId, null, null, "RECEPTION", "GOOD", 1_000),
                400, "Действие RECEPTION трябва да има играч.");
    }

    @Test
    void rejectsTeamOnActionOfAPlayer() throws Exception {
        assertRejected(action(match.firstSetId, match.ivanId, sofia.getId(), "ATTACK", "POINT", 1_000),
                400, "Отбор се посочва само при грешка на противника.");
    }

    @Test
    void rejectsOpponentErrorWithPlayer() throws Exception {
        assertRejected(action(match.firstSetId, match.ivanId, null, "OPPONENT_ERROR", "POINT", 1_000),
                400, "Грешката на противника се записва без играч.");
    }

    @Test
    void rejectsOpponentErrorWithoutTeam() throws Exception {
        assertRejected(action(match.firstSetId, null, null, "OPPONENT_ERROR", "POINT", 1_000),
                400, "При грешка на противника е нужен отборът, който печели точката.");
    }

    @Test
    void rejectsOpponentErrorForTeamNotInTheMatch() throws Exception {
        assertRejected(action(match.firstSetId, null, varna.getId(), "OPPONENT_ERROR", "POINT", 1_000),
                400, "Отбор Volley Varna не играе в този мач.");
    }

    // 400: wrong format. Nothing is saved.

    @Test
    void rejectsMissingFieldsWithOneDetailEach() throws Exception {
        record(match.id, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details").value(contains(
                        "outcome: Резултатът е задължителен.",
                        "setId: Геймът е задължителен.",
                        "type: Типът на действието е задължителен.",
                        "videoTimeMs: Времето във видеото е задължително.")));
        assertThat(actionCount(match.id)).isZero();
    }

    @Test
    void rejectsUnknownTypeAndOutcome() throws Exception {
        assertRejected(action(match.firstSetId, match.ivanId, null, "JUMP", "POINT", 1_000), 400, UNREADABLE);
        assertRejected(action(match.firstSetId, match.ivanId, null, "ATTACK", "WIN", 1_000), 400, UNREADABLE);
    }

    @Test
    void rejectsFractionalVideoTime() throws Exception {
        String json = action(match.firstSetId, match.ivanId, null, "ATTACK", "POINT", 1_000).replace("1000", "1000.5");

        assertRejected(json, 400, UNREADABLE);
    }

    @Test
    void rejectsBrokenJson() throws Exception {
        assertRejected("{\"setId\": ", 400, UNREADABLE);
    }

    @Test
    void nonNumericMatchIdIs400() throws Exception {
        mockMvc.perform(get("/api/matches/abc/actions")).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/matches/abc/actions").contentType(MediaType.APPLICATION_JSON)
                        .content(action(match.firstSetId, match.ivanId, null, "ATTACK", "POINT", 1_000)))
                .andExpect(status().isBadRequest());
    }

    // 404

    @Test
    void missingMatchIs404ForHistoryAndRecording() throws Exception {
        mockMvc.perform(get(actionsUrl(999_999)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Мач с ID 999999 не съществува."));
        record(999_999, action(match.firstSetId, match.ivanId, null, "ATTACK", "POINT", 1_000))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Мач с ID 999999 не съществува."));
    }

    @Test
    void missingSetPlayerOrTeamIs404() throws Exception {
        assertRejected(action(999_999L, match.ivanId, null, "ATTACK", "POINT", 1_000),
                404, "Гейм с ID 999999 не съществува.");
        assertRejected(action(match.firstSetId, 999_999L, null, "ATTACK", "POINT", 1_000),
                404, "Участник с ID 999999 не съществува.");
        assertRejected(action(match.firstSetId, null, 999_999L, "OPPONENT_ERROR", "POINT", 1_000),
                404, "Отбор с ID 999999 не съществува.");
    }

    // 409

    @Test
    void draftMatchDoesNotAcceptActions() throws Exception {
        TestMatch draft = createMatch(sofia, plovdiv, ivanPetrov, null);

        record(draft.id, action(draft.firstSetId, draft.ivanId, null, "ATTACK", "POINT", 1_000))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Действия се записват само в мач в състояние ACTIVE, а мачът е DRAFT."));
        assertThat(actionCount(draft.id)).isZero();
    }

    @Test
    void finalizedMatchDoesNotAcceptActionsAndKeepsItsHistory() throws Exception {
        recordAndGetId(match.id, action(match.firstSetId, match.ivanId, null, "BLOCK", "TOUCH", 1_000));
        mockMvc.perform(post("/api/matches/" + match.id + "/finalize")).andExpect(status().isOk());

        record(match.id, action(match.firstSetId, match.ivanId, null, "BLOCK", "POINT", 2_000))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Действия се записват само в мач в състояние ACTIVE, а мачът е FINALIZED."));
        assertThat(actionCount(match.id)).isEqualTo(1);
    }

    // Helpers

    /** IDs of a match created through the API: the match, its two sets and the roster entries. */
    private record TestMatch(long id, long firstSetId, long secondSetId, long ivanId, Long georgiId) {
    }

    /** Creates a draft match with 2 sets through the API; {@code away} may be left out of the roster. */
    private TestMatch createMatch(Team home, Team away, Player homePlayer, Player awayPlayer) throws Exception {
        String roster = "{\"playerId\": %d, \"jerseyNumber\": 7}".formatted(homePlayer.getId())
                + (awayPlayer == null ? "" : ", {\"playerId\": %d, \"jerseyNumber\": 4}".formatted(awayPlayer.getId()));
        String created = mockMvc.perform(post("/api/matches").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"homeTeamId": %d, "awayTeamId": %d, "matchDate": "2026-12-17", "setCount": 2,
                                 "players": [%s]}""".formatted(home.getId(), away.getId(), roster)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new TestMatch(idOf(created),
                JsonPath.<Number>read(created, "$.sets[0].id").longValue(),
                JsonPath.<Number>read(created, "$.sets[1].id").longValue(),
                rosterId(created, homePlayer),
                awayPlayer == null ? null : rosterId(created, awayPlayer));
    }

    private static long rosterId(String matchJson, Player player) {
        List<Number> ids = JsonPath.read(matchJson, "$.players[?(@.playerId == %d)].id".formatted(player.getId()));
        return ids.getFirst().longValue();
    }

    private void start(long matchId) throws Exception {
        mockMvc.perform(post("/api/matches/" + matchId + "/start")).andExpect(status().isOk());
    }

    private static String action(Long setId, Long matchPlayerId, Long teamId, String type, String outcome,
                                 long videoTimeMs) {
        return """
                {"setId": %s, "matchPlayerId": %s, "teamId": %s, "type": "%s", "outcome": "%s", "videoTimeMs": %d}"""
                .formatted(setId, matchPlayerId, teamId, type, outcome, videoTimeMs);
    }

    private ResultActions record(long matchId, String json) throws Exception {
        return mockMvc.perform(post(actionsUrl(matchId)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private long recordAndGetId(long matchId, String json) throws Exception {
        return idOf(record(matchId, json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    /** Checks the status and message of a rejected action, and that the match still has no actions. */
    private void assertRejected(String json, int expectedStatus, String message) throws Exception {
        record(match.id, json)
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.message").value(message));
        assertThat(actionCount(match.id)).isZero();
    }

    private long actionCount(long matchId) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM actions a JOIN match_sets s ON s.id = a.set_id WHERE s.match_id = ?",
                Long.class, matchId);
    }

    private static String actionsUrl(long matchId) {
        return "/api/matches/" + matchId + "/actions";
    }

    private static long idOf(String json) {
        return JsonPath.<Number>read(json, "$.id").longValue();
    }
}
