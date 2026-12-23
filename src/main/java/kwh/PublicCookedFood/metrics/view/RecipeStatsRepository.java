package kwh.PublicCookedFood.metrics.view;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface RecipeStatsRepository extends JpaRepository<RecipeStats, Long> {

    @Query("SELECT s.totalViews FROM RecipeStats s WHERE s.recipeId = :recipeId")
    Optional<Long> findTotalViewsByRecipeId(@Param("recipeId") Long recipeId);

    @Modifying
    @Query("UPDATE RecipeStats s SET s.totalViews = s.totalViews + :delta, s.updatedAt = CURRENT_TIMESTAMP WHERE s.recipeId = :recipeId")
    int addViews(@Param("recipeId") Long recipeId, @Param("delta") Long delta);

    @Modifying
    @Query("UPDATE RecipeStats s SET s.totalViews = :totalViews, s.updatedAt = CURRENT_TIMESTAMP WHERE s.recipeId = :recipeId")
    int updateTotalViews(@Param("recipeId") Long recipeId, @Param("totalViews") Long totalViews);

    @Modifying
    @Query("UPDATE RecipeStats s " +
            "SET s.totalBookmarks = CASE WHEN (s.totalBookmarks + :delta) < 0 THEN 0 ELSE (s.totalBookmarks + :delta) END, " +
            "s.updatedAt = CURRENT_TIMESTAMP " +
            "WHERE s.recipeId = :recipeId")
    int addBookmarks(@Param("recipeId") Long recipeId, @Param("delta") Long delta);

    /**
     * 통계 행 생성과 북마크 수 증가를 한 문장으로 처리한다. 최초 생성 경쟁에서도 제약 위반이 발생하지 않는다.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "INSERT INTO recipe_stats (recipe_id, total_views, total_likes, total_bookmarks, score, updated_at) " +
            "VALUES (:recipeId, 0, 0, :delta, 0, CURRENT_TIMESTAMP(6)) " +
            "ON DUPLICATE KEY UPDATE total_bookmarks = total_bookmarks + :delta, updated_at = CURRENT_TIMESTAMP(6)",
            nativeQuery = true)
    int upsertAddBookmarks(@Param("recipeId") Long recipeId, @Param("delta") Long delta);

    /**
     * 점수만 갱신한다. 엔티티를 저장하면 그 사이 커밋된 조회·북마크 수를 옛 값으로 덮어쓴다.
     * updated_at은 ON UPDATE CURRENT_TIMESTAMP 컬럼이고 동점 정렬에 쓰이므로 기존 값을 명시해 유지한다.
     */
    @Modifying
    @Query("UPDATE RecipeStats s SET s.score = :score, s.updatedAt = s.updatedAt WHERE s.recipeId = :recipeId")
    int updateScore(@Param("recipeId") Long recipeId, @Param("score") BigDecimal score);

    @Query("SELECT s.recipeId AS recipeId, s.score AS score FROM RecipeStats s " +
            "ORDER BY s.score DESC, s.totalViews DESC, s.totalBookmarks DESC, s.updatedAt DESC")
    List<RecipeScoreProjection> findTopRecipeScoresForSnapshot(Pageable pageable);

    List<RecipeStats> findByRecipeIdGreaterThanOrderByRecipeIdAsc(Long recipeId, Pageable pageable);

    interface RecipeScoreProjection {
        Long getRecipeId();

        BigDecimal getScore();
    }
}
