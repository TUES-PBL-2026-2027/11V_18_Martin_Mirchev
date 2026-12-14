package bg.tues.volleyiq.model;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A player and the team they currently play for.
 * The team and number at the time of a specific match are kept separately in {@link MatchPlayer},
 * so a later transfer does not change old matches.
 * The position is optional: amateur players often play more than one.
 */
@Entity
@Table(name = "players",
        check = @CheckConstraint(name = "players_name_not_blank", constraint = "btrim(name) <> ''"))
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    private PlayerPosition position;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    /** Required by JPA. */
    protected Player() {
    }

    public Player(String name, PlayerPosition position, Team team) {
        this.name = name;
        this.position = position;
        this.team = team;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public PlayerPosition getPosition() {
        return position;
    }

    public Team getTeam() {
        return team;
    }
}
