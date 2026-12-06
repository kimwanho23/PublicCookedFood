package kwh.PublicCookedFood.config.throttle;

/**
 * 인증 시도 횟수 저장소. 최초 시도 시각부터 시작하는 고정 시간 창을 사용한다.
 * 여러 서버가 같은 제한을 적용하려면 공유 저장소(Redis) 구현을 사용한다.
 */
public interface AuthAttemptStore {

    /** 시도 횟수를 1 늘리고 늘어난 값을 반환한다. 새 창이면 만료 시간을 함께 설정한다. */
    long increment(String key, long windowMillis);

    /** 한도 미만이면 1 늘리고 true, 한도에 도달했으면 늘리지 않고 false. */
    boolean tryConsume(String key, int maxAttempts, long windowMillis);

    /** 현재 창의 시도 횟수. 없거나 만료됐으면 0. */
    long count(String key, long windowMillis);

    /** 현재 창이 끝날 때까지 남은 시간(ms). 없거나 만료됐으면 0. */
    long remainingMillis(String key, long windowMillis);

    void clear(String key);
}
