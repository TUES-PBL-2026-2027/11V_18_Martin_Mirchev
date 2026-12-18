package bg.tues.volleyiq.repository;

import bg.tues.volleyiq.model.Action;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Actions are found through their set's match. "Active" means not undone ({@code voidedAt} is empty). */
public interface ActionRepository extends JpaRepository<Action, Long> {

    /**
     * The active actions of a match in the order they were entered (by ID, not by video time),
     * with the set, the player and the team loaded in the same query.
     */
    @EntityGraph(attributePaths = {"matchSet", "matchPlayer.player", "team"})
    List<Action> findByMatchSetMatchIdAndVoidedAtIsNullOrderByIdAsc(Long matchId);

    /** The active action of a match that was entered last: the one Undo cancels. Not the latest in the video. */
    @EntityGraph(attributePaths = {"matchSet", "matchPlayer", "team"})
    Optional<Action> findFirstByMatchSetMatchIdAndVoidedAtIsNullOrderByIdDesc(Long matchId);
}
