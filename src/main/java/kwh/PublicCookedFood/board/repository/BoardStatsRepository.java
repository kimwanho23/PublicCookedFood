package kwh.PublicCookedFood.board.repository;

import kwh.PublicCookedFood.board.domain.BoardStats;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BoardStatsRepository extends JpaRepository<BoardStats, Long> {

    @Query("SELECT s.totalViews FROM BoardStats s WHERE s.boardId = :boardId")
    Optional<Long> findTotalViewsByBoardId(@Param("boardId") Long boardId);

    @Query("SELECT s.totalLikes FROM BoardStats s WHERE s.boardId = :boardId")
    Optional<Long> findTotalLikesByBoardId(@Param("boardId") Long boardId);

    @Query("SELECT s.boardId AS boardId, s.totalViews AS totalViews FROM BoardStats s WHERE s.boardId IN :boardIds")
    List<BoardViewCountProjection> findViewCountsByBoardIdIn(@Param("boardIds") Collection<Long> boardIds);

    @Query("""
            SELECT s.boardId AS boardId,
                   s.totalViews AS totalViews,
                   s.totalLikes AS totalLikes,
                   s.totalComments AS totalComments
            FROM BoardStats s
            WHERE s.boardId IN :boardIds
            """)
    List<BoardStatsSummaryProjection> findCounterSummariesByBoardIdIn(@Param("boardIds") Collection<Long> boardIds);

    @Modifying
    @Query("UPDATE BoardStats s SET s.totalViews = s.totalViews + :delta, s.updatedAt = CURRENT_TIMESTAMP WHERE s.boardId = :boardId")
    int addViews(@Param("boardId") Long boardId, @Param("delta") Long delta);

    /**
     * 최초 행 생성과 조회수 증가를 한 문장으로 처리한다. 새 행의 total_views는 delta로 시작한다.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "INSERT INTO board_stats (board_id, total_views, total_likes, total_comments, score, updated_at) " +
            "VALUES (:boardId, :delta, 0, 0, 0, CURRENT_TIMESTAMP(6)) " +
            "ON DUPLICATE KEY UPDATE total_views = total_views + :delta, updated_at = CURRENT_TIMESTAMP(6)",
            nativeQuery = true)
    int upsertAddViews(@Param("boardId") Long boardId, @Param("delta") Long delta);

    @Modifying
    @Query("UPDATE BoardStats s SET s.totalViews = :totalViews, s.updatedAt = CURRENT_TIMESTAMP WHERE s.boardId = :boardId")
    int updateTotalViews(@Param("boardId") Long boardId, @Param("totalViews") Long totalViews);

    @Modifying
    @Query("UPDATE BoardStats s SET s.totalLikes = :totalLikes, s.updatedAt = CURRENT_TIMESTAMP WHERE s.boardId = :boardId")
    int updateTotalLikes(@Param("boardId") Long boardId, @Param("totalLikes") Long totalLikes);

    @Modifying
    @Query("UPDATE BoardStats s SET s.totalComments = :totalComments, s.updatedAt = CURRENT_TIMESTAMP WHERE s.boardId = :boardId")
    int updateTotalComments(@Param("boardId") Long boardId, @Param("totalComments") Long totalComments);

    interface BoardViewCountProjection {
        Long getBoardId();

        Long getTotalViews();
    }

    interface BoardStatsSummaryProjection {
        Long getBoardId();

        Long getTotalViews();

        Long getTotalLikes();

        Long getTotalComments();
    }
}
