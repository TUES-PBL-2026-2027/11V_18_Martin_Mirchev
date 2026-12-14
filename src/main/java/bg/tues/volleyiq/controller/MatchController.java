package bg.tues.volleyiq.controller;

import bg.tues.volleyiq.dto.MatchDetailsResponse;
import bg.tues.volleyiq.dto.MatchRequest;
import bg.tues.volleyiq.dto.MatchSetResponse;
import bg.tues.volleyiq.dto.MatchSummaryResponse;
import bg.tues.volleyiq.service.MatchService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final MatchService matchService;

    public MatchController(MatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping
    public List<MatchSummaryResponse> findAll() {
        return matchService.findAll();
    }

    @GetMapping("/{id}")
    public MatchDetailsResponse getMatch(@PathVariable Long id) {
        return matchService.getMatch(id);
    }

    /** Creates the match with its roster and sets; nothing is saved if any part is invalid. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MatchDetailsResponse create(@Valid @RequestBody MatchRequest request) {
        return matchService.createMatch(request);
    }

    /** Adds the next set; the server picks its number. */
    @PostMapping("/{id}/sets")
    @ResponseStatus(HttpStatus.CREATED)
    public MatchSetResponse addSet(@PathVariable Long id) {
        return matchService.addSet(id);
    }

    /** {@code DRAFT -> ACTIVE}; any other status gives 409. */
    @PostMapping("/{id}/start")
    public MatchDetailsResponse start(@PathVariable Long id) {
        return matchService.startAnalysis(id);
    }

    /** {@code ACTIVE -> FINALIZED}; any other status gives 409. */
    @PostMapping("/{id}/finalize")
    public MatchDetailsResponse finalizeAnalysis(@PathVariable Long id) {
        return matchService.finalizeAnalysis(id);
    }
}
