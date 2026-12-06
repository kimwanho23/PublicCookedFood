package kwh.PublicCookedFood.board.service;

import kwh.PublicCookedFood.account.domain.Account;
import kwh.PublicCookedFood.account.domain.Role;
import kwh.PublicCookedFood.account.repository.AccountRepository;
import kwh.PublicCookedFood.board.domain.Board;
import kwh.PublicCookedFood.board.repository.BoardRepository;
import kwh.PublicCookedFood.board.repository.BoardStatsRepository;
import kwh.PublicCookedFood.board.service.command.BoardSectionCommandService;
import kwh.PublicCookedFood.board.service.viewmigration.BoardViewDeltaMigrationService;
import kwh.PublicCookedFood.common.persistence.SoftDeleteState;
import kwh.PublicCookedFood.support.MySqlIntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 조회수 DB 단일 집계(P3·P4·P6)와 Redis 잔여분 이관(P5)을 실제 MySQL에서 검증한다.
 */
@SpringBootTest
class BoardViewCountMySqlIntegrationTest extends MySqlIntegrationTestSupport {

    @Autowired
    private BoardCounterService boardCounterService;

    @Autowired
    private BoardViewDeltaMigrationService migrationService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private BoardStatsRepository boardStatsRepository;

    @Autowired
    private BoardSectionCommandService boardSectionCommandService;

    @Test
    void concurrentViewsOnBoardWithoutStatsRow_countEveryCommittedIncrease() throws Exception {
        for (int round = 0; round < 5; round++) {
            long boardId = createBoard().getId();
            assertThat(boardStatsRepository.findTotalViewsByBoardId(boardId)).isEmpty();

            int requests = 40;
            ExecutorService executor = Executors.newFixedThreadPool(8);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Long>> futures = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return boardCounterService.increaseViewsAndGet(boardId);
                }));
            }
            start.countDown();
            for (Future<Long> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
            executor.shutdownNow();

            assertThat(boardStatsRepository.findTotalViewsByBoardId(boardId)).contains((long) requests);
            assertThat(boardCounterService.getViews(boardId)).isEqualTo(requests);
        }
    }

    @Test
    void migrationApplyOnce_addsResidualDeltaExactlyOnceAcrossReruns() {
        long boardId = createBoard().getId();
        boardCounterService.increaseViewsAndGet(boardId);
        String migrationId = "test-" + UUID.randomUUID();

        boolean first = migrationService.applyOnce(migrationId, boardId, 5L);
        boolean rerun = migrationService.applyOnce(migrationId, boardId, 5L);

        assertThat(first).isTrue();
        assertThat(rerun).isFalse();
        assertThat(boardStatsRepository.findTotalViewsByBoardId(boardId)).contains(6L);
    }

    private Board createBoard() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Account account = accountRepository.saveAndFlush(Account.builder()
                .email("view-" + suffix + "@test.com")
                .name("view-" + suffix)
                .authority(Role.USER)
                .loginMethod("Current")
                .build());
        return boardRepository.saveAndFlush(Board.builder()
                .title("view")
                .contents("<p>view</p>")
                .account(account)
                .section(boardSectionCommandService.ensureDefaultSection())
                .state(SoftDeleteState.ACTIVE)
                .hiddenByReport(false)
                .build());
    }
}
