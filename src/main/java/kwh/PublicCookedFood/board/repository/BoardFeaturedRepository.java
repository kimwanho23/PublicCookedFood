package kwh.PublicCookedFood.board.repository;

import kwh.PublicCookedFood.board.domain.BoardFeatured;
import kwh.PublicCookedFood.board.domain.BoardFeaturedStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface BoardFeaturedRepository extends JpaRepository<BoardFeatured, Long> {

    boolean existsByBoardIdAndStatus(Long boardId, BoardFeaturedStatus status);

    @Query("""
            select f.boardId
            from BoardFeatured f
            where f.boardId in :boardIds
              and f.status = :status
            """)
    List<Long> findBoardIdsByBoardIdInAndStatus(@Param("boardIds") Collection<Long> boardIds,
                                                @Param("status") BoardFeaturedStatus status);
}
