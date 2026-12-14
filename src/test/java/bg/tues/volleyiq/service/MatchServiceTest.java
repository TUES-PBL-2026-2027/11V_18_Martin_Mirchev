package bg.tues.volleyiq.service;

import bg.tues.volleyiq.dto.MatchDetailsResponse;
import bg.tues.volleyiq.dto.MatchPlayerRequest;
import bg.tues.volleyiq.dto.MatchPlayerResponse;
import bg.tues.volleyiq.dto.MatchRequest;
import bg.tues.volleyiq.dto.MatchSetResponse;
import bg.tues.volleyiq.exception.BusinessRuleException;
import bg.tues.volleyiq.exception.NotFoundException;
import bg.tues.volleyiq.model.MatchStatus;
import bg.tues.volleyiq.model.Player;
import bg.tues.volleyiq.model.PlayerPosition;
import bg.tues.volleyiq.model.Team;
import bg.tues.volleyiq.repository.MatchPlayerRepository;
import bg.tues.volleyiq.repository.MatchRepository;
import bg.tues.volleyiq.repository.MatchSetRepository;
import bg.tues.volleyiq.repository.PlayerRepository;
import bg.tues.volleyiq.repository.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static bg.tues.volleyiq.TestEntities.withId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The rules of creating a match, with mocked repositories: no Spring and no database. */
@ExtendWith(MockitoExtension.class)
class MatchServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 12);

    @Mock
    private MatchRepository matchRepository;
    @Mock
    private MatchPlayerRepository matchPlayerRepository;
    @Mock
    private MatchSetRepository matchSetRepository;
    @Mock
    private TeamRepository teamRepository;
    @Mock
    private PlayerRepository playerRepository;

    @InjectMocks
    private MatchService matchService;

    private final Team sofia = withId(new Team("Volley Sofia"), 1);
    private final Team plovdiv = withId(new Team("Volley Plovdiv"), 2);
    private final Team varna = withId(new Team("Volley Varna"), 3);
    private final Player ivan = withId(new Player("Ivan Petrov", PlayerPosition.SETTER, sofia), 10);
    private final Player asen = withId(new Player("Asen Dimitrov", PlayerPosition.LIBERO, sofia), 11);
    private final Player georgi = withId(new Player("Georgi Ivanov", PlayerPosition.OPPOSITE, plovdiv), 20);
    private final Player dimitar = withId(new Player("Dimitar Kolev", null, varna), 30);

    @BeforeEach
    void saveReturnsTheSavedEntity() {
        // lenient: a test that fails early never reaches some of the saves.
        lenient().when(matchRepository.save(any())).then(returnsFirstArg());
        lenient().when(matchPlayerRepository.save(any())).then(returnsFirstArg());
        lenient().when(matchSetRepository.save(any())).then(returnsFirstArg());
    }

    @Test
    void createsMatchWithRosterAndSets() {
        givenTeams(sofia, plovdiv);
        givenPlayers(ivan, georgi);

        MatchDetailsResponse match = matchService.createMatch(request(1L, 2L, 3, entry(ivan, 7), entry(georgi, 4)));

        assertThat(match.status()).isEqualTo(MatchStatus.DRAFT);
        assertThat(match.homeTeam().name()).isEqualTo("Volley Sofia");
        assertThat(match.awayTeam().name()).isEqualTo("Volley Plovdiv");
        assertThat(match.players())
                .extracting(MatchPlayerResponse::name, MatchPlayerResponse::teamId, MatchPlayerResponse::jerseyNumber)
                .containsExactly(
                        tuple("Georgi Ivanov", 2L, 4),
                        tuple("Ivan Petrov", 1L, 7));
        assertThat(match.sets()).extracting(MatchSetResponse::setNumber).containsExactly(1, 2, 3);
        verify(matchPlayerRepository, times(2)).save(any());
        verify(matchSetRepository, times(3)).save(any());
    }

    @Test
    void sameJerseyNumberIsAllowedInDifferentTeams() {
        givenTeams(sofia, plovdiv);
        givenPlayers(ivan, georgi);

        MatchDetailsResponse match = matchService.createMatch(request(1L, 2L, 1, entry(ivan, 7), entry(georgi, 7)));

        assertThat(match.players()).hasSize(2);
    }

    @Test
    void blankVideoNameIsStoredAsNoName() {
        givenTeams(sofia, plovdiv);
        givenPlayers(ivan);
        MatchRequest request = new MatchRequest(1L, 2L, DATE, "   ", 1, List.of(entry(ivan, 7)));

        assertThat(matchService.createMatch(request).videoName()).isNull();
    }

    @Test
    void rejectsSameTeams() {
        assertThatThrownBy(() -> matchService.createMatch(request(1L, 1L, 3, entry(ivan, 7))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Домакинът и гостът трябва да са различни отбори.");

        verifyNoInteractions(teamRepository, matchRepository);
    }

    @Test
    void rejectsMissingTeam() {
        when(teamRepository.findById(1L)).thenReturn(Optional.of(sofia));
        when(teamRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchService.createMatch(request(1L, 2L, 3, entry(ivan, 7))))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Отбор с ID 2 не съществува.");

        verify(matchRepository, never()).save(any());
    }

    @Test
    void rejectsMissingPlayer() {
        givenTeams(sofia, plovdiv);
        when(playerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchService.createMatch(request(1L, 2L, 3, new MatchPlayerRequest(99L, 7))))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Играч с ID 99 не съществува.");
    }

    @Test
    void rejectsPlayerFromAnotherTeam() {
        givenTeams(sofia, plovdiv);
        givenPlayers(ivan, dimitar);

        assertThatThrownBy(() -> matchService.createMatch(request(1L, 2L, 3, entry(ivan, 7), entry(dimitar, 9))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Играчът Dimitar Kolev не е от отборите в мача.");

        verify(matchSetRepository, never()).save(any());
    }

    @Test
    void rejectsSamePlayerTwice() {
        givenTeams(sofia, plovdiv);
        givenPlayers(ivan);

        assertThatThrownBy(() -> matchService.createMatch(request(1L, 2L, 3, entry(ivan, 7), entry(ivan, 8))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Играчът Ivan Petrov е в състава повече от веднъж.");
    }

    @Test
    void rejectsSameJerseyNumberTwiceInOneTeam() {
        givenTeams(sofia, plovdiv);
        givenPlayers(ivan, asen);

        assertThatThrownBy(() -> matchService.createMatch(request(1L, 2L, 3, entry(ivan, 7), entry(asen, 7))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Номер 7 се повтаря в отбор Volley Sofia.");
    }

    private void givenTeams(Team... teams) {
        for (Team team : teams) {
            when(teamRepository.findById(team.getId())).thenReturn(Optional.of(team));
        }
    }

    private void givenPlayers(Player... players) {
        for (Player player : players) {
            when(playerRepository.findById(player.getId())).thenReturn(Optional.of(player));
        }
    }

    private static MatchPlayerRequest entry(Player player, int jerseyNumber) {
        return new MatchPlayerRequest(player.getId(), jerseyNumber);
    }

    private static MatchRequest request(Long homeTeamId, Long awayTeamId, int setCount, MatchPlayerRequest... roster) {
        return new MatchRequest(homeTeamId, awayTeamId, DATE, "final.mp4", setCount, List.of(roster));
    }
}
