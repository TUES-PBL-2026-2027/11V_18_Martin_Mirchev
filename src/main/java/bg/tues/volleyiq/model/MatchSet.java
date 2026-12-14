package bg.tues.volleyiq.model;

import jakarta.persistence.CheckConstraint;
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
 * One set of a match, numbered from 1. The database rejects a number below 1
 * and the same number twice in one match.
 */
@Entity
@Table(name = "match_sets",
        uniqueConstraints = @UniqueConstraint(name = "match_sets_match_set_number_unique",
                columnNames = {"match_id", "set_number"}),
        check = @CheckConstraint(name = "match_sets_set_number_positive", constraint = "set_number > 0"))
public class MatchSet {

    /** A volleyball match has at most five sets. */
    public static final int MAX_SETS_PER_MATCH = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false)
    private Match match;

    @Column(nullable = false)
    private int setNumber;

    /** Required by JPA. */
    protected MatchSet() {
    }

    public MatchSet(Match match, int setNumber) {
        this.match = match;
        this.setNumber = setNumber;
    }

    public Long getId() {
        return id;
    }

    public Match getMatch() {
        return match;
    }

    public int getSetNumber() {
        return setNumber;
    }
}
