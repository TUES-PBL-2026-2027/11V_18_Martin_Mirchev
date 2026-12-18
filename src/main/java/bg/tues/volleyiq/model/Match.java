package bg.tues.volleyiq.model;

import bg.tues.volleyiq.exception.InvalidStateException;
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

import java.time.LocalDate;

/**
 * A match between two different teams, and the state of its analysis.
 * The status has no setter: it changes only through {@link #startAnalysis()} and {@link #finalizeAnalysis()},
 * which reject a transition that is not allowed. The database rejects a match of a team against itself.
 */
@Entity
@Table(name = "matches",
        check = @CheckConstraint(name = "matches_teams_differ", constraint = "home_team_id <> away_team_id"))
public class Match {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "home_team_id", nullable = false)
    private Team homeTeam;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "away_team_id", nullable = false)
    private Team awayTeam;

    @Column(nullable = false)
    private LocalDate matchDate;

    /** Only the file name, to help pick the same video again. The video itself never reaches the server. */
    private String videoName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MatchStatus status;

    /** Required by JPA. */
    protected Match() {
    }

    public Match(Team homeTeam, Team awayTeam, LocalDate matchDate, String videoName) {
        this.homeTeam = homeTeam;
        this.awayTeam = awayTeam;
        this.matchDate = matchDate;
        this.videoName = videoName;
        this.status = MatchStatus.DRAFT;
    }

    /** {@code DRAFT -> ACTIVE}: from now on actions can be recorded. */
    public void startAnalysis() {
        requireStatus(MatchStatus.DRAFT, "Анализът може да започне само на мач в състояние DRAFT");
        status = MatchStatus.ACTIVE;
    }

    /** {@code ACTIVE -> FINALIZED}: from now on the match is read only. */
    public void finalizeAnalysis() {
        requireStatus(MatchStatus.ACTIVE, "Само мач в състояние ACTIVE може да бъде приключен");
        status = MatchStatus.FINALIZED;
    }

    /**
     * Sets can be added while the match is set up and while it is analysed,
     * because the number of sets is often clear only when watching the video.
     */
    public void ensureSetsCanBeAdded() {
        if (status == MatchStatus.FINALIZED) {
            throw new InvalidStateException("Мачът е приключен и не може да се добавят геймове.");
        }
    }

    /** Actions are recorded only while the match is analysed: not while it is set up and not after it is finalized. */
    public void ensureActionsCanBeRecorded() {
        requireStatus(MatchStatus.ACTIVE, "Действия се записват само в мач в състояние ACTIVE");
    }

    /** Undo is part of the analysis: allowed while the match is active, never after it is finalized. */
    public void ensureActionsCanBeUndone() {
        requireStatus(MatchStatus.ACTIVE, "Отмяна е възможна само в мач в състояние ACTIVE");
    }

    private void requireStatus(MatchStatus required, String message) {
        if (status != required) {
            throw new InvalidStateException("%s, а мачът е %s.".formatted(message, status));
        }
    }

    /** True if the given team plays in this match, as the home or the away team. */
    public boolean involves(Team team) {
        return homeTeam.getId().equals(team.getId()) || awayTeam.getId().equals(team.getId());
    }

    public Long getId() {
        return id;
    }

    public Team getHomeTeam() {
        return homeTeam;
    }

    public Team getAwayTeam() {
        return awayTeam;
    }

    public LocalDate getMatchDate() {
        return matchDate;
    }

    public String getVideoName() {
        return videoName;
    }

    public MatchStatus getStatus() {
        return status;
    }
}
