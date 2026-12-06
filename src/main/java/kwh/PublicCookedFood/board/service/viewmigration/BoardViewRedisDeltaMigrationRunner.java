package kwh.PublicCookedFood.board.service.viewmigration;

import kwh.PublicCookedFood.metrics.view.ViewCounterRedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Redis 조회수 집계를 DB 단일 집계로 전환할 때 한 번 실행하는 이관 작업.
 *
 * <p>전제: 모든 인스턴스가 DB 집계 버전으로 교체되어 Redis 증가분에 더 이상 쓰지 않는다.
 * 증가분 키를 SCAN으로 모두 찾으므로 이전 flush 중 dirty 집합에서만 빠진 증가분도 포함된다.
 * DB 커밋 후 Redis 키를 지우기 전에 중단되면 다시 실행해도 이관 기록 때문에 중복 가산되지 않는다.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.view-counter.redis-migration.enabled", havingValue = "true")
public class BoardViewRedisDeltaMigrationRunner {

    private final StringRedisTemplate redisTemplate;
    private final BoardViewDeltaMigrationService migrationService;

    @Value("${app.view-counter.redis-migration.id}")
    private String migrationId;

    @EventListener(ApplicationReadyEvent.class)
    public void migrateOnStartup() {
        MigrationSummary summary = migrate();
        log.info("Board view Redis delta migration finished. migrationId={}, scanned={}, applied={}, alreadyApplied={}, totalApplied={}, invalid={}",
                migrationId, summary.scanned(), summary.applied(), summary.alreadyApplied(), summary.totalApplied(), summary.invalid());
    }

    public MigrationSummary migrate() {
        int applied = 0;
        int alreadyApplied = 0;
        int invalid = 0;
        long totalApplied = 0;
        List<String> deltaKeys = scanDeltaKeys();
        for (String deltaKey : deltaKeys) {
            Long boardId = parseBoardId(deltaKey);
            Long delta = parseLong(redisTemplate.opsForValue().get(deltaKey));
            if (boardId == null || delta == null) {
                invalid++;
                log.warn("Skip invalid board view delta. key={}", deltaKey);
                continue;
            }
            if (migrationService.applyOnce(migrationId, boardId, delta)) {
                applied++;
                totalApplied += delta;
            } else {
                alreadyApplied++;
            }
            redisTemplate.delete(deltaKey);
            redisTemplate.opsForSet().remove(ViewCounterRedisKeys.BOARD_DIRTY_SET_KEY, boardId.toString());
        }
        return new MigrationSummary(deltaKeys.size(), applied, alreadyApplied, totalApplied, invalid);
    }

    private List<String> scanDeltaKeys() {
        ScanOptions options = ScanOptions.scanOptions()
                .match(ViewCounterRedisKeys.BOARD_DELTA_KEY_PREFIX + "*")
                .count(500)
                .build();
        List<String> keys = new ArrayList<>();
        try (Cursor<byte[]> cursor = redisTemplate.executeWithStickyConnection(
                connection -> connection.keyCommands().scan(options))) {
            while (cursor != null && cursor.hasNext()) {
                keys.add(new String(cursor.next(), StandardCharsets.UTF_8));
            }
        }
        return keys;
    }

    private static Long parseBoardId(String deltaKey) {
        return parseLong(deltaKey.substring(ViewCounterRedisKeys.BOARD_DELTA_KEY_PREFIX.length()));
    }

    private static Long parseLong(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public record MigrationSummary(int scanned, int applied, int alreadyApplied, long totalApplied, int invalid) {
    }
}
