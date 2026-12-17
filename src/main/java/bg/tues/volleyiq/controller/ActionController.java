package bg.tues.volleyiq.controller;

import bg.tues.volleyiq.dto.ActionRequest;
import bg.tues.volleyiq.dto.ActionResponse;
import bg.tues.volleyiq.service.ActionService;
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

/** The actions of one match: the history and recording a new action. */
@RestController
@RequestMapping("/api/matches/{matchId}/actions")
public class ActionController {

    private final ActionService actionService;

    public ActionController(ActionService actionService) {
        this.actionService = actionService;
    }

    /** The active actions in the order they were entered. */
    @GetMapping
    public List<ActionResponse> findActive(@PathVariable Long matchId) {
        return actionService.findActive(matchId);
    }

    /** Records one action. Only an ACTIVE match accepts actions; any other status gives 409. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ActionResponse record(@PathVariable Long matchId, @Valid @RequestBody ActionRequest request) {
        return actionService.record(matchId, request);
    }
}
