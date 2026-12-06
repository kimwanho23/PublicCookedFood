package kwh.PublicCookedFood.board.service.viewmigration;

import kwh.PublicCookedFood.board.repository.BoardStatsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Redis에 남은 조회수 증가분을 DB로 한 번만 옮긴다.
 * 이관 기록(migration_id, board_id)과 조회수 가산을 같은 트랜잭션으로 커밋하므로,
 * 커밋 직전·직후 어느 시점에 중단되어도 다시 실행했을 때 같은 증가분이 중복 가산되지 않는다.
 */
@Service
@RequiredArgsConstructor
public class BoardViewDeltaMigrationService {

    private final JdbcTemplate jdbcTemplate;
    private final BoardStatsRepository boardStatsRepository;

    /**
     * @return 이번 호출에서 가산했으면 true, 같은 이관 ID로 이미 반영된 게시글이면 false
     */
    @Transactional
    public boolean applyOnce(String migrationId, long boardId, long delta) {
        if (migrationId == null || migrationId.isBlank()) {
            throw new IllegalArgumentException("migrationId는 필수입니다.");
        }
        if (delta <= 0) {
            return false;
        }
        int recorded = jdbcTemplate.update(
                "INSERT IGNORE INTO board_view_migration (migration_id, board_id, delta, applied_at) " +
                        "VALUES (?, ?, ?, CURRENT_TIMESTAMP(6))",
                migrationId, boardId, delta);
        if (recorded == 0) {
            return false;
        }
        boardStatsRepository.upsertAddViews(boardId, delta);
        return true;
    }
}
