package kwh.PublicCookedFood.config;

import jakarta.servlet.http.HttpServletRequest;
import kwh.PublicCookedFood.config.throttle.AuthAttemptStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 로그인·계정 복구 시도 제한. 횟수는 AuthAttemptStore(기본 Redis)에 저장해 모든 서버가 같은 제한을 적용한다.
 * 키, 한도, 시간 창, 로그인 성공 시 초기화 정책은 기존과 같다.
 */
@Service
@RequiredArgsConstructor
public class AuthThrottleService {

    private static final int LOGIN_MAX_ATTEMPTS = 5;
    private static final long LOGIN_WINDOW_MILLIS = TimeUnit.MINUTES.toMillis(5);
    private static final int RECOVERY_MAX_ATTEMPTS = 5;
    private static final long RECOVERY_WINDOW_MILLIS = TimeUnit.MINUTES.toMillis(10);

    private final ClientIpResolver clientIpResolver;
    private final AuthAttemptStore attemptStore;

    public boolean allowLoginAttempt(HttpServletRequest request, String email) {
        return attemptStore.count(loginKey(request, email), LOGIN_WINDOW_MILLIS) < LOGIN_MAX_ATTEMPTS;
    }

    public void recordLoginFailure(HttpServletRequest request, String email) {
        attemptStore.increment(loginKey(request, email), LOGIN_WINDOW_MILLIS);
    }

    public void clearLoginFailures(HttpServletRequest request, String email) {
        attemptStore.clear(loginKey(request, email));
    }

    public long getLoginRetryAfterSeconds(HttpServletRequest request, String email) {
        return retryAfterSeconds(loginKey(request, email), LOGIN_MAX_ATTEMPTS, LOGIN_WINDOW_MILLIS);
    }

    public boolean tryConsumeRecoveryAttempt(HttpServletRequest request, String action, String identity) {
        return attemptStore.tryConsume(recoveryKey(request, action, identity), RECOVERY_MAX_ATTEMPTS, RECOVERY_WINDOW_MILLIS);
    }

    public long getRecoveryRetryAfterSeconds(HttpServletRequest request, String action, String identity) {
        return retryAfterSeconds(recoveryKey(request, action, identity), RECOVERY_MAX_ATTEMPTS, RECOVERY_WINDOW_MILLIS);
    }

    private long retryAfterSeconds(String key, int maxAttempts, long windowMillis) {
        if (attemptStore.count(key, windowMillis) < maxAttempts) {
            return 0L;
        }
        long remainingMillis = attemptStore.remainingMillis(key, windowMillis);
        if (remainingMillis <= 0) {
            return 0L;
        }
        return Math.max(1L, (remainingMillis + 999L) / 1000L);
    }

    private String loginKey(HttpServletRequest request, String email) {
        return "login:" + clientIpResolver.resolve(request) + ":" + normalizeText(email);
    }

    private String recoveryKey(HttpServletRequest request, String action, String identity) {
        return "recovery:" + normalizeText(action) + ":" + clientIpResolver.resolve(request) + ":" + normalizeText(identity);
    }

    private String normalizeText(String value) {
        if (value == null) {
            return "-";
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? "-" : normalized;
    }
}
