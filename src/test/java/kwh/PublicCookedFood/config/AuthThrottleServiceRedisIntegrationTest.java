package kwh.PublicCookedFood.config;

import kwh.PublicCookedFood.config.throttle.InMemoryAuthAttemptStore;
import kwh.PublicCookedFood.config.throttle.RedisAuthAttemptStore;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 두 서버(AuthThrottleService 두 개)가 같은 Redis를 공유할 때 시도 횟수가 합산되는지 확인한다.
 */
@Testcontainers(disabledWithoutDocker = true)
class AuthThrottleServiceRedisIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redisTemplate;

    @BeforeAll
    static void setUpRedis() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
    }

    @AfterAll
    static void tearDownRedis() {
        connectionFactory.destroy();
    }

    @Test
    void loginFailuresOnTwoServers_areCombined_andSuccessResetsBoth() {
        AuthThrottleService serverA = newService(new RedisAuthAttemptStore(redisTemplate));
        AuthThrottleService serverB = newService(new RedisAuthAttemptStore(redisTemplate));
        MockHttpServletRequest request = new MockHttpServletRequest();
        String email = "shared-" + System.nanoTime() + "@test.com";

        for (int i = 0; i < 5; i++) {
            (i % 2 == 0 ? serverA : serverB).recordLoginFailure(request, email);
        }

        assertThat(serverA.allowLoginAttempt(request, email)).isFalse();
        assertThat(serverB.allowLoginAttempt(request, email)).isFalse();
        assertThat(serverB.getLoginRetryAfterSeconds(request, email)).isBetween(1L, 300L);

        serverA.clearLoginFailures(request, email);

        assertThat(serverB.allowLoginAttempt(request, email)).isTrue();
        assertThat(serverB.getLoginRetryAfterSeconds(request, email)).isZero();
    }

    @Test
    void recoveryAttemptsOnTwoServers_shareOneLimit() {
        AuthThrottleService serverA = newService(new RedisAuthAttemptStore(redisTemplate));
        AuthThrottleService serverB = newService(new RedisAuthAttemptStore(redisTemplate));
        MockHttpServletRequest request = new MockHttpServletRequest();
        String identity = "recover-" + System.nanoTime();

        int allowed = 0;
        for (int i = 0; i < 8; i++) {
            if ((i % 2 == 0 ? serverA : serverB).tryConsumeRecoveryAttempt(request, "password", identity)) {
                allowed++;
            }
        }

        assertThat(allowed).isEqualTo(5);
        assertThat(redisTemplate.getExpire("auth-throttle:recovery:password:127.0.0.1:" + identity)).isPositive();
    }

    @Test
    void inMemoryStore_keepsSamePolicyOnSingleServer() {
        AuthThrottleService server = newService(new InMemoryAuthAttemptStore());
        MockHttpServletRequest request = new MockHttpServletRequest();

        for (int i = 0; i < 4; i++) {
            server.recordLoginFailure(request, "solo@test.com");
        }
        assertThat(server.allowLoginAttempt(request, "solo@test.com")).isTrue();
        server.recordLoginFailure(request, "solo@test.com");
        assertThat(server.allowLoginAttempt(request, "solo@test.com")).isFalse();
    }

    private static AuthThrottleService newService(kwh.PublicCookedFood.config.throttle.AuthAttemptStore store) {
        ClientIpResolver ipResolver = mock(ClientIpResolver.class);
        when(ipResolver.resolve(any())).thenReturn("127.0.0.1");
        return new AuthThrottleService(ipResolver, store);
    }
}
