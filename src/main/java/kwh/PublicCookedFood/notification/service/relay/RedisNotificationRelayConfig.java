package kwh.PublicCookedFood.notification.service.relay;

import kwh.PublicCookedFood.notification.service.NotificationSseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.nio.charset.StandardCharsets;

/**
 * app.notification.sse.relay=redis(기본)일 때 Redis Pub/Sub으로 서버 간 알림을 중계한다.
 * local이면 이 설정이 빠지고 알림은 발생한 서버의 연결에만 전달된다(단일 서버·테스트).
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "app.notification.sse.relay", havingValue = "redis", matchIfMissing = true)
public class RedisNotificationRelayConfig {

    public static final String CHANNEL = "public-cooked-food:notification:sse";

    @Bean
    public NotificationRelayPublisher notificationRelayPublisher(StringRedisTemplate redisTemplate) {
        return (receiverId, notificationId) ->
                redisTemplate.convertAndSend(CHANNEL, new NotificationRelayMessage(receiverId, notificationId).encode());
    }

    @Bean
    public RedisMessageListenerContainer notificationRelayListenerContainer(RedisConnectionFactory connectionFactory,
                                                                            NotificationSseService notificationSseService) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener((message, pattern) -> {
            NotificationRelayMessage decoded =
                    NotificationRelayMessage.decode(new String(message.getBody(), StandardCharsets.UTF_8));
            if (decoded == null) {
                log.warn("Ignore malformed notification relay message.");
                return;
            }
            notificationSseService.deliverLocally(decoded.receiverId(), decoded.notificationId());
        }, new ChannelTopic(CHANNEL));
        return container;
    }
}
