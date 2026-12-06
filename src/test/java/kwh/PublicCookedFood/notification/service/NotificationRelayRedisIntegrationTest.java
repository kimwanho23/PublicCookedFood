package kwh.PublicCookedFood.notification.service;

import kwh.PublicCookedFood.config.properties.NotificationSseProperties;
import kwh.PublicCookedFood.notification.service.relay.NotificationRelayPublisher;
import kwh.PublicCookedFood.notification.service.relay.RedisNotificationRelayConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * 서버 A에서 커밋된 알림이 Redis 채널을 거쳐 서버 B의 SSE 구독자에게 전달되는지 확인한다.
 */
@Testcontainers(disabledWithoutDocker = true)
class NotificationRelayRedisIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);

    @Test
    void notificationCreatedOnServerA_reachesSubscriberConnectedToServerB() throws Exception {
        LettuceConnectionFactory connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        StringRedisTemplate redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
        RedisNotificationRelayConfig relayConfig = new RedisNotificationRelayConfig();
        NotificationRelayPublisher publisher = relayConfig.notificationRelayPublisher(redisTemplate);

        NotificationSseService serverA = spy(newService(publisher));
        NotificationSseService serverB = spy(newService(publisher));
        RedisMessageListenerContainer containerA = start(relayConfig.notificationRelayListenerContainer(connectionFactory, serverA));
        RedisMessageListenerContainer containerB = start(relayConfig.notificationRelayListenerContainer(connectionFactory, serverB));
        try {
            serverB.subscribe(42L);

            serverA.publishNotificationAfterCommit(42L, 1001L);

            verify(serverB, timeout(5_000)).deliverLocally(42L, 1001L);
            verify(serverA, timeout(5_000)).deliverLocally(42L, 1001L);
        } finally {
            containerA.stop();
            containerB.stop();
            connectionFactory.destroy();
        }
    }

    @Test
    void relayFailure_fallsBackToLocalConnections() {
        NotificationRelayPublisher failing = (receiverId, notificationId) -> {
            throw new IllegalStateException("redis down");
        };
        NotificationSseService server = spy(newService(failing));

        server.publishNotificationAfterCommit(7L, 70L);

        verify(server).deliverLocally(7L, 70L);
    }

    @Test
    void withoutRelay_deliversLocallyOnly() {
        NotificationSseService server = spy(new NotificationSseService(new NotificationSseProperties(true, 1L, 1L),
                new StaticListableBeanFactory().getBeanProvider(NotificationRelayPublisher.class)));

        server.publishNotificationAfterCommit(8L, 80L);

        verify(server).deliverLocally(8L, 80L);
        verify(server, never()).clearEmitters(8L);
    }

    private static NotificationSseService newService(NotificationRelayPublisher publisher) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("relay", publisher);
        return new NotificationSseService(new NotificationSseProperties(true, 1L, 1L),
                beanFactory.getBeanProvider(NotificationRelayPublisher.class));
    }

    private static RedisMessageListenerContainer start(RedisMessageListenerContainer container) throws Exception {
        container.afterPropertiesSet();
        container.start();
        return container;
    }
}
