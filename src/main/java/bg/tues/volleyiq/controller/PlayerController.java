package bg.tues.volleyiq.controller;

import bg.tues.volleyiq.dto.PlayerRequest;
import bg.tues.volleyiq.dto.PlayerResponse;
import bg.tues.volleyiq.service.PlayerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/players")
public class PlayerController {

    private final PlayerService playerService;

    public PlayerController(PlayerService playerService) {
        this.playerService = playerService;
    }

    /** {@code GET /api/players} lists everyone; {@code GET /api/players?teamId=3} only one team. */
    @GetMapping
    public List<PlayerResponse> findAll(@RequestParam(required = false) Long teamId) {
        return playerService.findAll(teamId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlayerResponse create(@Valid @RequestBody PlayerRequest request) {
        return playerService.create(request);
    }
}
