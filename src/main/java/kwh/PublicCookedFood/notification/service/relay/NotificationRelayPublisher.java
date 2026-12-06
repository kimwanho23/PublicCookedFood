package kwh.PublicCookedFood.notification.service.relay;

/**
 * 커밋된 알림을 모든 서버에 중계한다. 각 서버는 자기에게 연결된 SSE 구독자에게만 전달한다.
 */
@FunctionalInterface
public interface NotificationRelayPublisher {

    void publish(Long receiverId, Long notificationId);
}
