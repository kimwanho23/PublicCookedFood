package kwh.PublicCookedFood.metrics.reco;

import kwh.PublicCookedFood.metrics.view.RecipeStats;
import kwh.PublicCookedFood.metrics.view.RecipeStatsMutationService;
import kwh.PublicCookedFood.metrics.view.RecipeStatsRepository;
import kwh.PublicCookedFood.support.MySqlIntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 점수 재계산이 통계를 읽은 뒤 저장하기 전에 다른 트랜잭션이 커밋한 북마크 수를
 * 옛 값으로 되돌리지 않는지 실제 MySQL에서 확인한다.
 */
@SpringBootTest
class RecipeStatsScoreMySqlIntegrationTest extends MySqlIntegrationTestSupport {

    private static final AtomicLong RECIPE_SEQ = new AtomicLong(800_000);
    private static final String OLD_UPDATED_AT = "2020-01-02 03:04:05.000000";

    @Autowired
    private RecipeStatsScoreService recipeStatsScoreService;

    @Autowired
    private RecipeStatsScoreScheduler recipeStatsScoreScheduler;

    @Autowired
    private RecipeStatsMutationService recipeStatsMutationService;

    @Autowired
    private RecipeStatsRepository recipeStatsRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void recalculateScore_keepsBookmarkCommittedAfterStatsWereRead() {
        long recipeId = createStats();

        transactionTemplate.executeWithoutResult(status -> {
            assertThat(loadStats(recipeId).getTotalBookmarks()).isEqualTo(1L);
            addBookmarkInOtherTransaction(recipeId);
            recipeStatsScoreService.recalculateScore(recipeId);
        });

        assertThat(totalBookmarks(recipeId)).isEqualTo(2L);
        assertThat(score(recipeId)).isPositive();
    }

    @Test
    void recalculateRecipeScores_keepsBookmarkCommittedAfterStatsWereRead() {
        long recipeId = createStats();
        RecipeStatsScoreScheduler target = AopTestUtils.getTargetObject(recipeStatsScoreScheduler);
        ReflectionTestUtils.setField(target, "enabled", true);

        try {
            transactionTemplate.executeWithoutResult(status -> {
                assertThat(loadStats(recipeId).getTotalBookmarks()).isEqualTo(1L);
                addBookmarkInOtherTransaction(recipeId);
                recipeStatsScoreScheduler.recalculateRecipeScores();
            });
        } finally {
            ReflectionTestUtils.setField(target, "enabled", false);
        }

        assertThat(totalBookmarks(recipeId)).isEqualTo(2L);
        assertThat(score(recipeId)).isPositive();
    }

    @Test
    void recalculateScore_keepsUpdatedAtUsedForTieBreak() {
        long recipeId = createStats();

        recipeStatsScoreService.recalculateScore(recipeId);

        assertThat(score(recipeId)).isPositive();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM recipe_stats WHERE recipe_id = ? AND updated_at = ?",
                Long.class, recipeId, OLD_UPDATED_AT)).isEqualTo(1L);
    }

    private long createStats() {
        long recipeId = RECIPE_SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO recipe_stats (recipe_id, total_views, total_bookmarks, score, updated_at) " +
                "VALUES (?, 3, 1, 0, ?)", recipeId, OLD_UPDATED_AT);
        return recipeId;
    }

    private RecipeStats loadStats(long recipeId) {
        return recipeStatsRepository.findById(recipeId).orElseThrow();
    }

    private void addBookmarkInOtherTransaction(long recipeId) {
        CompletableFuture.runAsync(() -> recipeStatsMutationService.adjustBookmarkCount(recipeId, 1L))
                .orTimeout(10, TimeUnit.SECONDS)
                .join();
    }

    private Long totalBookmarks(long recipeId) {
        return jdbcTemplate.queryForObject("SELECT total_bookmarks FROM recipe_stats WHERE recipe_id = ?", Long.class, recipeId);
    }

    private BigDecimal score(long recipeId) {
        return jdbcTemplate.queryForObject("SELECT score FROM recipe_stats WHERE recipe_id = ?", BigDecimal.class, recipeId);
    }
}
