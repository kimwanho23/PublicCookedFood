package kwh.PublicCookedFood.config.throttle;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;

/**
 * Redis 공유 저장소. 증가와 최초 만료 설정을 Lua 스크립트 하나로 원자적으로 처리한다.
 */
public class RedisAuthAttemptStore implements AuthAttemptStore {

    static final String KEY_PREFIX = "auth-throttle:";

    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) " +
                    "if c == 1 or redis.call('PTTL', KEYS[1]) < 0 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end " +
                    "return c",
            Long.class);

    private static final DefaultRedisScript<Long> TRY_CONSUME = new DefaultRedisScript<>(
            "local c = tonumber(redis.call('GET', KEYS[1]) or '0') " +
                    "if c >= tonumber(ARGV[2]) then return 0 end " +
                    "c = redis.call('INCR', KEYS[1]) " +
                    "if c == 1 or redis.call('PTTL', KEYS[1]) < 0 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end " +
                    "return 1",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    public RedisAuthAttemptStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public long increment(String key, long windowMillis) {
        Long result = redisTemplate.execute(INCREMENT, List.of(KEY_PREFIX + key), Long.toString(windowMillis));
        return result == null ? 0L : result;
    }

    @Override
    public boolean tryConsume(String key, int maxAttempts, long windowMillis) {
        Long result = redisTemplate.execute(TRY_CONSUME, List.of(KEY_PREFIX + key),
                Long.toString(windowMillis), Integer.toString(maxAttempts));
        return result != null && result == 1L;
    }

    @Override
    public long count(String key, long windowMillis) {
        String value = redisTemplate.opsForValue().get(KEY_PREFIX + key);
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    @Override
    public long remainingMillis(String key, long windowMillis) {
        Long ttl = redisTemplate.getExpire(KEY_PREFIX + key, java.util.concurrent.TimeUnit.MILLISECONDS);
        return ttl == null || ttl < 0 ? 0L : ttl;
    }

    @Override
    public void clear(String key) {
        redisTemplate.delete(KEY_PREFIX + key);
    }
}
