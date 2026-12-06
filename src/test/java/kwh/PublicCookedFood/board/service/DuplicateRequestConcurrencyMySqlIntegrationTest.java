package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.account.domain.Account;
import kwh.PublicCookedFood.account.domain.Role;
import kwh.PublicCookedFood.account.repository.AccountRepository;
import kwh.PublicCookedFood.account.service.AccountBlockService;
import kwh.PublicCookedFood.account.service.BookmarkCreateCommand;
import kwh.PublicCookedFood.account.service.BookmarkService;
import kwh.PublicCookedFood.board.domain.Board;
import kwh.PublicCookedFood.board.domain.BoardSection;
import kwh.PublicCookedFood.board.repository.BoardRepository;
import kwh.PublicCookedFood.board.service.command.BoardSectionCommandService;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import kwh.PublicCookedFood.support.MySqlIntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 같은 사용자·대상의 중복 요청 두 건이 동시에 들어올 때
 * 유니크 제약 충돌이 커밋 실패(UnexpectedRollbackException 등)로 번지지 않는지 실제 MySQL에서 확인한다.
 */
@SpringBootTest
class DuplicateRequestConcurrencyMySqlIntegrationTest extends MySqlIntegrationTestSupport {

    private static final int ROUNDS = 15;
    private static final AtomicLong RECIPE_SEQ = new AtomicLong(900_000);

    @Autowired
    private AccountBlockService accountBlockService;

    @Autowired
    private LikeService likeService;

    @Autowired
    private BoardScrapService boardScrapService;

    @Autowired
    private BookmarkService bookmarkService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private BoardSectionCommandService boardSectionCommandService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void concurrentDuplicateBlock_neitherFailsAndExactlyOneIsNew() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long blockerId = createAccount().getId();
            long blockedId = createAccount().getId();

            List<Outcome<Boolean>> outcomes = runConcurrently(() -> accountBlockService.block(blockerId, blockedId));

            assertNoFailures(outcomes, "block round " + round);
            assertThat(outcomes.stream().filter(o -> Boolean.TRUE.equals(o.value())).count())
                    .as("신규 차단(true)은 한 건이어야 한다. round=%d", round)
                    .isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM account_block WHERE blocker_id = ? AND blocked_id = ?", blockerId, blockedId))
                    .isEqualTo(1);
        }
    }

    @Test
    void concurrentDuplicateLike_neitherFailsAndOneRowRemains() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Board board = createBoard();
            long likerId = createAccount().getId();

            List<Outcome<LikeSaveResult>> outcomes = runConcurrently(() -> likeService.saveLikes(board.getId(), likerId));

            assertNoFailures(outcomes, "like round " + round);
            assertThat(outcomes.stream().filter(o -> o.value() != null && o.value().created()).count())
                    .as("신규 생성은 한 건이어야 한다. round=%d", round)
                    .isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM likes WHERE post_id = ? AND account_id = ?", board.getId(), likerId))
                    .isEqualTo(1);
        }
    }

    @Test
    void concurrentDuplicateScrap_neitherFailsAndOneRowRemains() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Board board = createBoard();
            long accountId = createAccount().getId();

            List<Outcome<Object>> outcomes = runConcurrently(() -> {
                boardScrapService.addScrap(board.getId(), accountId);
                return null;
            });

            assertNoFailures(outcomes, "scrap round " + round);
            assertThat(count("SELECT COUNT(*) FROM board_scrap WHERE board_id = ? AND account_id = ?", board.getId(), accountId))
                    .isEqualTo(1);
        }
    }

    @Test
    void concurrentDuplicateBookmark_neitherFailsAndStatsCountOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long recipeId = createRecipe();
            long accountId = createAccount().getId();

            List<Outcome<Object>> outcomes = runConcurrently(
                    () -> bookmarkService.save(BookmarkCreateCommand.of(accountId, recipeId)));

            assertNoFailures(outcomes, "bookmark round " + round);
            assertThat(count("SELECT COUNT(*) FROM bookmark WHERE account_id = ? AND recipe_ID = ?", accountId, recipeId))
                    .isEqualTo(1);
            assertThat(count("SELECT total_bookmarks FROM recipe_stats WHERE recipe_id = ?", recipeId))
                    .as("북마크 통계는 신규 생성 한 번만 증가해야 한다. round=%d", round)
                    .isEqualTo(1);
        }
    }

    @Test
    void concurrentFirstBookmarksFromDifferentUsers_createStatsRowOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long recipeId = createRecipe();
            long[] accountIds = {createAccount().getId(), createAccount().getId()};
            AtomicLong next = new AtomicLong();

            List<Outcome<Object>> outcomes = runConcurrently(() -> bookmarkService.save(
                    BookmarkCreateCommand.of(accountIds[(int) next.getAndIncrement()], recipeId)));

            assertNoFailures(outcomes, "first bookmark round " + round);
            assertThat(count("SELECT total_bookmarks FROM recipe_stats WHERE recipe_id = ?", recipeId))
                    .isEqualTo(2);
        }
    }

    private <T> List<Outcome<T>> runConcurrently(Callable<T> task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Outcome<T>>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        return new Outcome<>(task.call(), null);
                    } catch (Throwable t) {
                        return new Outcome<T>(null, t);
                    }
                }));
            }
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();
            List<Outcome<T>> outcomes = new ArrayList<>();
            for (Future<Outcome<T>> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            executor.shutdownNow();
        }
    }

    private static <T> void assertNoFailures(List<Outcome<T>> outcomes, String label) {
        for (Outcome<T> outcome : outcomes) {
            assertThat(outcome.error())
                    .as("%s: 중복 요청이 예외로 끝나면 안 된다", label)
                    .isNull();
        }
    }

    private long count(String sql, Object... args) {
        Long result = jdbcTemplate.queryForObject(sql, Long.class, args);
        return result == null ? 0 : result;
    }

    private Account createAccount() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return accountRepository.saveAndFlush(Account.builder()
                .email("dup-" + suffix + "@test.com")
                .name("dup-" + suffix)
                .authority(Role.USER)
                .loginMethod("Current")
                .build());
    }

    /** row_NUM과 recipe_ID를 같은 값으로 둔 최소 레시피 행을 만든다. */
    private long createRecipe() {
        long id = RECIPE_SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO Recipe_INFO (row_NUM, recipe_ID) VALUES (?, ?)", id, id);
        return id;
    }

    private Board createBoard() {
        BoardSection section = boardSectionCommandService.ensureDefaultSection();
        return boardRepository.saveAndFlush(Board.builder()
                .title("dup")
                .contents("<p>dup</p>")
                .account(createAccount())
                .section(section)
                .state(SoftDeleteState.ACTIVE)
                .hiddenByReport(false)
                .build());
    }

    private record Outcome<T>(T value, Throwable error) {
    }
}
