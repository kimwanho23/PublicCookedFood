package kwh.PublicCookedFood.config.throttle;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 단일 서버용 메모리 저장소. 서버가 여러 대면 서버마다 횟수가 따로 쌓이므로 테스트·로컬 전용이다.
 */
public class InMemoryAuthAttemptStore implements AuthAttemptStore {

    private static final int CLEANUP_THRESHOLD = 2_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Override
    public long increment(String key, long windowMillis) {
        cleanupIfNeeded(windowMillis);
        long now = System.currentTimeMillis();
        return windows.compute(key, (k, w) -> w == null || w.isExpired(now, windowMillis)
                ? new Window(now, 1)
                : new Window(w.startMillis, w.attempts + 1)).attempts;
    }

    @Override
    public boolean tryConsume(String key, int maxAttempts, long windowMillis) {
        cleanupIfNeeded(windowMillis);
        long now = System.currentTimeMillis();
        boolean[] consumed = new boolean[1];
        windows.compute(key, (k, w) -> {
            if (w == null || w.isExpired(now, windowMillis)) {
                consumed[0] = true;
                return new Window(now, 1);
            }
            if (w.attempts >= maxAttempts) {
                return w;
            }
            consumed[0] = true;
            return new Window(w.startMillis, w.attempts + 1);
        });
        return consumed[0];
    }

    @Override
    public long count(String key, long windowMillis) {
        Window w = windows.get(key);
        long now = System.currentTimeMillis();
        if (w == null || w.isExpired(now, windowMillis)) {
            return 0L;
        }
        return w.attempts;
    }

    @Override
    public long remainingMillis(String key, long windowMillis) {
        Window w = windows.get(key);
        long now = System.currentTimeMillis();
        if (w == null || w.isExpired(now, windowMillis)) {
            return 0L;
        }
        return windowMillis - (now - w.startMillis);
    }

    @Override
    public void clear(String key) {
        windows.remove(key);
    }

    private void cleanupIfNeeded(long windowMillis) {
        if (windows.size() < CLEANUP_THRESHOLD) {
            return;
        }
        long now = System.currentTimeMillis();
        windows.entrySet().removeIf(entry -> entry.getValue().isExpired(now, windowMillis));
    }

    private record Window(long startMillis, int attempts) {
        boolean isExpired(long now, long windowMillis) {
            return now - startMillis >= windowMillis;
        }
    }
}
