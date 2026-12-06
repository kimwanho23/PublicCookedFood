package kwh.PublicCookedFood.config.throttle;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.beans.factory.ObjectProvider;

@Configuration
public class AuthAttemptStoreConfig {

    /**
     * app.auth-throttle.store=redis(기본)이면 서버 간 공유 저장소, memory이면 단일 서버 저장소를 쓴다.
     */
    @Bean
    public AuthAttemptStore authAttemptStore(@Value("${app.auth-throttle.store:redis}") String store,
                                             ObjectProvider<StringRedisTemplate> redisTemplate) {
        if ("memory".equalsIgnoreCase(store)) {
            return new InMemoryAuthAttemptStore();
        }
        return new RedisAuthAttemptStore(redisTemplate.getObject());
    }
}
