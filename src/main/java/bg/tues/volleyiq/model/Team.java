package bg.tues.volleyiq.model;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A volleyball team. Players belong to a team, and a match is played between two teams.
 * The database itself rejects a missing or blank name.
 */
@Entity
@Table(name = "teams",
        check = @CheckConstraint(name = "teams_name_not_blank", constraint = "btrim(name) <> ''"))
public class Team {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    /** Required by JPA. */
    protected Team() {
    }

    public Team(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
