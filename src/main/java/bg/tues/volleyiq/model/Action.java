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
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One observed action in a set: who did it, what it was, how it ended and when it happened in the video.
 * <p>
 * Every action belongs to a player of the match roster, except {@link ActionType#OPPONENT_ERROR}, which belongs
 * to the team that won the point. The two factory methods build only these two shapes, and the database rejects
 * any other combination. It also rejects a negative video time.
 * <p>
 * Undo never deletes an action: it sets {@code voidedAt}, so the history stays and survives a restart.
 * The order of entry is the order of the IDs, because the database only hands out growing IDs.
 */
@Entity
@Table(name = "actions",
        indexes = {
                @Index(name = "actions_set_id_idx", columnList = "set_id"),
                @Index(name = "actions_match_player_id_idx", columnList = "match_player_id")},
        check = {
                @CheckConstraint(name = "actions_video_time_not_negative", constraint = "video_time_ms >= 0"),
                @CheckConstraint(name = "actions_player_or_team", constraint =
                        "(type = 'OPPONENT_ERROR' AND team_id IS NOT NULL AND match_player_id IS NULL)"
                                + " OR (type <> 'OPPONENT_ERROR' AND match_player_id IS NOT NULL AND team_id IS NULL)")})
public class Action {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "set_id", nullable = false)
    private MatchSet matchSet;

    /** Who did it. Empty only for an opponent error. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "match_player_id")
    private MatchPlayer matchPlayer;

    /** The team that won the point. Set only for an opponent error. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id")
    private Team team;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ActionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Outcome outcome;

    /** The moment in the video, in milliseconds from the start. Two actions can share the same moment. */
    @Column(nullable = false)
    private long videoTimeMs;

    /** When the analyst entered the action. */
    @Column(nullable = false)
    private Instant recordedAt;

    /** When the action was undone; empty while it counts. */
    private Instant voidedAt;

    /** Required by JPA. */
    protected Action() {
    }

    private Action(MatchSet matchSet, MatchPlayer matchPlayer, Team team, ActionType type, Outcome outcome,
                   long videoTimeMs) {
        this.matchSet = matchSet;
        this.matchPlayer = matchPlayer;
        this.team = team;
        this.type = type;
        this.outcome = outcome;
        this.videoTimeMs = videoTimeMs;
        this.recordedAt = Instant.now();
    }

    /** An action of a player from the roster of the match. */
    public static Action byPlayer(MatchSet matchSet, MatchPlayer matchPlayer, ActionType type, Outcome outcome,
                                  long videoTimeMs) {
        return new Action(matchSet, matchPlayer, null, type, outcome, videoTimeMs);
    }

    /** A point won through an opponent's error: it has no player and belongs to the team that won the point. */
    public static Action opponentError(MatchSet matchSet, Team team, long videoTimeMs) {
        return new Action(matchSet, null, team, ActionType.OPPONENT_ERROR, Outcome.POINT, videoTimeMs);
    }

    /**
     * Undo: the action stops counting, but stays in the database with the moment it was undone.
     * The new value is saved when the transaction commits (JPA dirty checking).
     *
     * @throws InvalidStateException if the action is already undone
     */
    public void markVoided() {
        if (isVoided()) {
            throw new InvalidStateException("Действие с ID %d вече е отменено.".formatted(id));
        }
        voidedAt = Instant.now();
    }

    public boolean isVoided() {
        return voidedAt != null;
    }

    public Long getId() {
        return id;
    }

    public MatchSet getMatchSet() {
        return matchSet;
    }

    public MatchPlayer getMatchPlayer() {
        return matchPlayer;
    }

    public Team getTeam() {
        return team;
    }

    public ActionType getType() {
        return type;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public long getVideoTimeMs() {
        return videoTimeMs;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public Instant getVoidedAt() {
        return voidedAt;
    }
}
