package bg.tues.volleyiq.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A player in the roster of one match. The team and jersey number are copied here at the time of the match,
 * so if the player later changes team or number, this match keeps the old values.
 * Actions are recorded against a {@code MatchPlayer}, not a {@link Player}.
 * The database allows each player at most once per match.
 */
@Entity
@Table(name = "match_players",
        uniqueConstraints = @UniqueConstraint(name = "match_players_match_player_unique",
                columnNames = {"match_id", "player_id"}))
public class MatchPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false)
    private Match match;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false)
    private Player player;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Column(nullable = false)
    private int jerseyNumber;

    /** Required by JPA. */
    protected MatchPlayer() {
    }

    public MatchPlayer(Match match, Player player, Team team, int jerseyNumber) {
        this.match = match;
        this.player = player;
        this.team = team;
        this.jerseyNumber = jerseyNumber;
    }

    public Long getId() {
        return id;
    }

    public Match getMatch() {
        return match;
    }

    public Player getPlayer() {
        return player;
    }

    public Team getTeam() {
        return team;
    }

    public int getJerseyNumber() {
        return jerseyNumber;
    }
}
